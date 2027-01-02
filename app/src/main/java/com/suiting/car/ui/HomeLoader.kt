package com.suiting.car.ui

import com.suiting.car.kugou.DailyRecommend
import com.suiting.car.kugou.KgClient
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.RecommendedSongCard
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 首页四路数据共享 loader（手机版批2 抽取，车机/手机共用一份）。
 * 口径对 KuPlay home_page.dart 数据装配：每日推荐/推荐歌单/
 * 新歌速递/推荐歌曲卡并发拉取，单组失败不拖垮首屏；四路全空
 * 才报错误。缓存/刷新守卫仍归各端页面（车机 HomePageCache、
 * 手机 remember 状态），loader 只负责取数与合并判定。
 * 双端回归面：车机首页轮播/推荐双列/新歌/推荐卡、手机首页
 * 轮播/推荐单列，改合并口径须双端同查。
 */
internal data class HomeLoadResult(
    val daily: DailyRecommend? = null,
    val playlists: List<PlaylistSummary> = emptyList(),
    val topSongs: List<SongInfo> = emptyList(),
    val cards: List<RecommendedSongCard> = emptyList(),
    val error: String? = null,
) {
    val hasContent: Boolean
        get() = daily != null || playlists.isNotEmpty() ||
            topSongs.isNotEmpty() || cards.isNotEmpty()
}

/** 推荐歌曲合并：推荐卡曲目展平去重，空则新歌速递兜底，取 6 首。 */
internal fun recommendedSongsOf(
    cards: List<RecommendedSongCard>,
    topSongs: List<SongInfo>,
): List<SongInfo> = cards
    .flatMap { it.songs }
    .distinctBy { it.hash.ifEmpty { it.name } }
    .ifEmpty { topSongs }
    .take(6)

/** 四路全空才算首页加载失败（纯函数单测覆盖）。 */
internal fun homeLoadError(
    daily: DailyRecommend?,
    playlists: List<PlaylistSummary>,
    topSongs: List<SongInfo>,
    cards: List<RecommendedSongCard>,
): String? = if (
    daily == null && playlists.isEmpty() &&
    topSongs.isEmpty() && cards.isEmpty()
) {
    "首页加载失败，检查网络后重试"
} else {
    null
}

internal suspend fun loadHomeContent(client: KgClient): HomeLoadResult =
    coroutineScope {
        val dailyDeferred = async {
            runCatching { ContentApi.dailyRecommend(client) }.getOrNull()
        }
        val playlistsDeferred = async {
            runCatching {
                ContentApi.recommendedPlaylists(client)
            }.getOrNull()
        }
        val topSongsDeferred = async {
            runCatching { ContentApi.topSongs(client) }.getOrNull()
        }
        val cardsDeferred = async {
            runCatching { ContentApi.recommendedSongCards(client) }
                .getOrDefault(emptyList())
        }
        val daily = (dailyDeferred.await() as? KgApiResult.Success)?.value
        val playlists = (playlistsDeferred.await() as? KgApiResult.Success)
            ?.value ?: emptyList()
        val topSongs = (topSongsDeferred.await() as? KgApiResult.Success)
            ?.value ?: emptyList()
        val cards = cardsDeferred.await()
        HomeLoadResult(
            daily = daily,
            playlists = playlists,
            topSongs = topSongs,
            cards = cards,
            error = homeLoadError(daily, playlists, topSongs, cards),
        )
    }
