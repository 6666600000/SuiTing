// 内容页封面图：无图库依赖（批2 左播放器同路），IO 线程解码 + 内存 LRU 缓存。
// 失败/无图回退纯色品牌面（surfaceContainerHigh），不留空白假图；
// 图片就绪同帧直显（切歌禁淡入淡出，用户：重影闪烁），占位去星形
// 字形避免滚动加载时星形闪烁后硬弹成图。
package com.suiting.car.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
internal fun coverRequestUrl(url: String): String {
    // C-M04：占位先归一、尺寸段多段路径也降档
    val resolved = url.replace("{size}", "400").replace("{SIZE}", "400")
    return Regex("""^(https?://[^/]*kugou\.com/(?:[^/]+/)*?)800(/)""")
        .replace(resolved) { m ->
            "${m.groupValues[1]}400${m.groupValues[2]}"
        }
}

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

    /** 字节上限 32MB：96 条不限字节时大图可达数百 MB（C-H10）。 */
    internal const val MAX_CACHE_BYTES = 32 * 1024 * 1024
    private const val MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024
    private val cache = LinkedHashMap<String, ImageBitmap>(64, 0.75f, true)
    private var cacheBytes = 0L
    /** 清缓存代次（C-M03）：在途下载完成后不回填已清缓存。 */
    @Volatile
    private var generation = 0

    @Synchronized
    private fun putCache(key: String, bitmap: ImageBitmap) {
        val bytes = coverBitmapBytes(bitmap.width, bitmap.height)
        cache.remove(key)?.let {
            cacheBytes -= coverBitmapBytes(it.width, it.height)
        }
        if (bytes > MAX_CACHE_BYTES) return
        cache[key] = bitmap
        cacheBytes += bytes
        // LRU 淘汰至条数与字节双上限内
        val iterator = cache.entries.iterator()
        while ((cache.size > MAX_ENTRIES ||
                cacheBytes > MAX_CACHE_BYTES) && iterator.hasNext()
        ) {
            val eldest = iterator.next()
            if (eldest.key == key && cache.size == 1) break
            cacheBytes -= coverBitmapBytes(
                eldest.value.width, eldest.value.height,
            )
            iterator.remove()
        }
    }
    private val inFlight = mutableMapOf<String, Deferred<ImageBitmap?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Synchronized
    fun peek(url: String): ImageBitmap? =
        if (url.isEmpty()) null else cache[coverRequestUrl(url)]

    /** 真实占用（字节, 张数），缓存页按此报，不估算。 */
    @Synchronized
    fun stats(): Pair<Long, Int> = cacheBytes to cache.size

    /** 清空并返回释放字节数，清理提示按真实结果报。 */
    @Synchronized
    fun clear(): Long {
        val freed = cacheBytes
        cache.clear()
        cacheBytes = 0L
        generation++
        return freed
    }

    suspend fun load(url: String): ImageBitmap? {
        if (url.isEmpty()) return null
        val key = coverRequestUrl(url)
        peek(url)?.let { return it }
        val gen = generation
        val deferred = synchronized(this) {
            inFlight[key] ?: scope.async { fetch(key, gen) }.also {
                inFlight[key] = it
            }
        }
        return try {
            deferred.await()
        } finally {
            // C-M03：等待者取消不拆去重，fetch 完成才移除
            synchronized(this) {
                if (deferred.isCompleted &&
                    inFlight[key] === deferred
                ) {
                    inFlight.remove(key)
                }
            }
        }
    }

    private suspend fun fetch(key: String, gen: Int): ImageBitmap? {
        repeat(2) { attempt ->
            val loaded = runCatching {
                val connection =
                    URL(key).openConnection() as HttpURLConnection
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.setRequestProperty(
                    "User-Agent", "Mozilla/5.0 (Linux; Android)",
                )
                check(connection.responseCode in 200..299) {
                    "cover http ${connection.responseCode}"
                }
                if (connection.contentLengthLong > MAX_DOWNLOAD_BYTES) {
                    error("cover too large")
                }
                val bytes = connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    val out = java.io.ByteArrayOutputStream()
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        check(out.size() <= MAX_DOWNLOAD_BYTES) {
                            "cover too large"
                        }
                    }
                    out.toByteArray()
                }
                val bounds = BitmapFactory.Options()
                    .apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val sample = coverSampleSize(bounds.outWidth, bounds.outHeight)
                BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )?.asImageBitmap()
            }.getOrNull()
            if (loaded != null) {
                if (gen == generation) putCache(key, loaded)
                return loaded
            }
            if (attempt == 0) delay(400)
        }
        return null
    }
}

/** 位图字节估算 ARGB_8888（纯函数单测）。 */
internal fun coverBitmapBytes(width: Int, height: Int): Long =
    width.coerceAtLeast(0).toLong() * height.coerceAtLeast(0) * 4L

/**
 * 降采样：宽高双维都压到 ≤1279（旧版只看宽，窄而高图
 * 高度不限、1279 宽图 sample=1 单张约 6.5MB）。
 */
internal fun coverSampleSize(width: Int, height: Int): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    while (width / (sample * 2) >= 640 ||
        height / (sample * 2) >= 640
    ) {
        sample *= 2
    }
    return sample
}

/** 字节 LRU 淘汰数：从最旧起淘汰至上限内（纯函数单测）。 */
internal fun coverCacheEvictions(
    entryBytesOldestFirst: List<Long>,
    maxBytes: Long,
): Int {
    var total = entryBytesOldestFirst.sum()
    var evict = 0
    while (total > maxBytes && evict < entryBytesOldestFirst.size) {
        total -= entryBytesOldestFirst[evict]
        evict++
    }
    return evict
}

/** 设置「清理缓存」同步清封面内存缓存，返回释放字节。 */
fun clearCoverBitmapCache(): Long = CoverLoader.clear()

/** 封面内存缓存真实占用（字节, 张数）与上限，缓存页展示。 */
fun coverCacheStats(): Pair<Long, Int> = CoverLoader.stats()

const val COVER_CACHE_LIMIT_BYTES: Long =
    CoverLoader.MAX_CACHE_BYTES.toLong()

@Composable
fun rememberCoverBitmapCached(url: String?): ImageBitmap? {
    var bitmap by remember(url) {
        mutableStateOf(url?.takeIf { it.isNotEmpty() }?.let { CoverLoader.peek(it) })
    }
    LaunchedEffect(url) {
        if (url.isNullOrEmpty() || bitmap != null) return@LaunchedEffect
        bitmap = CoverLoader.load(url)
        // C-M03：失败不永久占位，3s 后重试一次
        if (bitmap == null) {
            delay(3000)
            bitmap = CoverLoader.load(url)
        }
    }
    return bitmap
}

/**
 * 封面填充图；无图时纯面占位（surfaceContainerHigh）。
 * bitmap 就绪同帧直显，无淡入淡出（切歌重影闪烁根治）。
 */
@Composable
fun CoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap = rememberCoverBitmapCached(url)
    Box(modifier) {
        val bmp = bitmap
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
    Box(modifier.fillMaxSize()) {
        val bmp = bitmap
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
