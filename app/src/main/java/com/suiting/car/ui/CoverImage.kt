// 内容页封面图：无图库依赖（批2 左播放器同路），IO 线程解码 + 内存 LRU 缓存。
// 失败/无图回退品牌面（surfaceContainer + 音符字形），不留空白假图。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Star
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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

/** 封面填充图；无图时品牌面 + 星形字形（与导航发现图标同源）。 */
@Composable
fun CoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap = rememberCoverBitmapCached(url)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Symbols.Material.Rounded.Filled.Star,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** 全幅封面背景（Hero/宽卡），无图时 primaryContainer 面。 */
@Composable
fun CoverBackdrop(url: String?, modifier: Modifier = Modifier) {
    val bitmap = rememberCoverBitmapCached(url)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
    }
}
