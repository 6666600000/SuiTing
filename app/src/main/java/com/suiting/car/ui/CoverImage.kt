// 内容页封面图：无图库依赖（批2 左播放器同路），IO 线程解码 + 内存 LRU 缓存。
// 失败/无图回退纯色品牌面（surfaceContainerHigh），不留空白假图；
// 图片就绪 Crossfade 入场（批3 H10，defaultEffects 轨），占位去星形
// 字形避免滚动加载时星形闪烁后硬弹成图。
package com.suiting.car.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 封面请求 URL 归一（纯函数单测）：解析层 normalizeImageUrl 把
 * {size} 升到 800，播放器封面框 320dp 用 800 图下载慢四倍；
 * 酷狗域尺寸段 800→400（上游 models.rs SongInfo::cover 即 400）。
 * 非酷狗域/无尺寸段原样。
 */
internal fun coverRequestUrl(url: String): String =
    Regex("""^(https?://[^/]*kugou\.com/(?:[^/]+/)?)800(/)""")
        .replace(url) { m -> "${m.groupValues[1]}400${m.groupValues[2]}" }

/**
 * 全站唯一封面加载器（2027-01-01 深查：旧版内容页与播放器各一份
 * 缓存，列表已加载的图播放器看不见、切歌冷下载空白；同 URL 无
 * 在途去重，预加载+三槽位并发重复下载互相抢带宽；openStream 无
 * 超时无重试，失败即空白到切歌）。
 * 统一：单缓存（归一 URL 为键）+ 在途 Deferred 去重 + 连接/读
 * 超时 5s + 失败重试 1 次 + 降采样 640px。
 */
object CoverLoader {
    private const val MAX_ENTRIES = 96
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ImageBitmap>?,
        ): Boolean = size > MAX_ENTRIES
    }
    private val inFlight = mutableMapOf<String, Deferred<ImageBitmap?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Synchronized
    fun peek(url: String): ImageBitmap? =
        if (url.isEmpty()) null else cache[coverRequestUrl(url)]

    @Synchronized
    fun clear() {
        cache.clear()
    }

    suspend fun load(url: String): ImageBitmap? {
        if (url.isEmpty()) return null
        val key = coverRequestUrl(url)
        peek(url)?.let { return it }
        val deferred = synchronized(this) {
            inFlight[key] ?: scope.async { fetch(key) }.also {
                inFlight[key] = it
            }
        }
        return try {
            deferred.await()
        } finally {
            synchronized(this) {
                if (inFlight[key] === deferred) inFlight.remove(key)
            }
        }
    }

    private suspend fun fetch(key: String): ImageBitmap? {
        repeat(2) { attempt ->
            val loaded = runCatching {
                val connection =
                    URL(key).openConnection() as HttpURLConnection
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.setRequestProperty(
                    "User-Agent", "Mozilla/5.0 (Linux; Android)",
                )
                val bytes = connection.inputStream.use { it.readBytes() }
                val bounds = BitmapFactory.Options()
                    .apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 640) sample *= 2
                BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )?.asImageBitmap()
            }.getOrNull()
            if (loaded != null) {
                synchronized(this) { cache[key] = loaded }
                return loaded
            }
            if (attempt == 0) delay(400)
        }
        return null
    }
}

/** 设置「清理缓存」同步清封面内存缓存。 */
fun clearCoverBitmapCache() = CoverLoader.clear()

@Composable
fun rememberCoverBitmapCached(url: String?): ImageBitmap? {
    var bitmap by remember(url) {
        mutableStateOf(url?.takeIf { it.isNotEmpty() }?.let { CoverLoader.peek(it) })
    }
    LaunchedEffect(url) {
        if (url.isNullOrEmpty() || bitmap != null) return@LaunchedEffect
        bitmap = CoverLoader.load(url)
    }
    return bitmap
}

/**
 * 封面填充图；无图时纯面占位（surfaceContainerHigh）。
 * bitmap 就绪 Crossfade（defaultEffects，alpha 不过冲）；缓存命中
 * 首帧即图不播动画，未缓存滚动加载不再硬弹（批3 H10）。
 */
@Composable
fun CoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap = rememberCoverBitmapCached(url)
    Crossfade(
        targetState = bitmap,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        modifier = modifier,
        label = "coverImage",
    ) { bmp ->
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    .semantics {
                        if (contentDescription != null) {
                            this.contentDescription = contentDescription
                        }
                    },
            )
        }
    }
}

/** 全幅封面背景（Hero/宽卡），无图时 primaryContainer 纯面，入场同上。 */
@Composable
fun CoverBackdrop(url: String?, modifier: Modifier = Modifier) {
    val bitmap = rememberCoverBitmapCached(url)
    Crossfade(
        targetState = bitmap,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        modifier = modifier.fillMaxSize(),
        label = "coverBackdrop",
    ) { bmp ->
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primaryContainer),
            )
        }
    }
}
