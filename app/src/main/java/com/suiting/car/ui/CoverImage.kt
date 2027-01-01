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
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object CoverBitmapCache {
    private const val MAX_ENTRIES = 96
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ImageBitmap>?,
        ): Boolean = size > MAX_ENTRIES
    }

    @Synchronized
    fun get(url: String): ImageBitmap? = cache[url]

    @Synchronized
    fun put(url: String, bitmap: ImageBitmap) {
        cache[url] = bitmap
    }

    @Synchronized
    fun clear() {
        cache.clear()
    }
}

/** 设置「清理缓存」同步清封面内存缓存。 */
fun clearCoverBitmapCache() = CoverBitmapCache.clear()

@Composable
fun rememberCoverBitmapCached(url: String?): ImageBitmap? {
    var bitmap by remember(url) {
        mutableStateOf(url?.takeIf { it.isNotEmpty() }?.let { CoverBitmapCache.get(it) })
    }
    LaunchedEffect(url) {
        if (url.isNullOrEmpty() || bitmap != null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val decoded: Bitmap? = URL(url).openStream().use { input ->
                    BitmapFactory.decodeStream(input)
                }
                decoded?.asImageBitmap()?.also { CoverBitmapCache.put(url, it) }
            }.getOrNull()
        }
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
