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
 * 才报错误。部分失败不静默（自查批B 首页部分失败）：失败路名
 * 进 [HomeLoadResult.failedSections]，页面明示并经
 * [mergeHomeRefresh] 保留旧分区数据，不把失败伪装成空分区。
 * 缓存/刷新守卫仍归各端页面（车机 HomePageCache、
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
    /** 本次加载明确失败的分区名（Failure/异常；成功空不算）。 */
    val failedSections: List<String> = emptyList(),
) {
    val hasContent: Boolean
        get() = daily != null || playlists.isNotEmpty() ||
            topSongs.isNotEmpty() || cards.isNotEmpty()
}

/**
 * 推荐歌曲全池：推荐卡曲目展平去重，空则新歌速递兜底。
 * 手机换一批轮换窗口从全池取（自查批B 中2），车机仍取前 6。
 */
internal fun recommendedPoolOf(
    cards: List<RecommendedSongCard>,
    topSongs: List<SongInfo>,
): List<SongInfo> = cards
    .flatMap { it.songs }
    .distinctBy { it.hash.ifEmpty { it.name } }
    .ifEmpty { topSongs }

/** 推荐歌曲合并：全池取 6 首（车机双列/手机单列同数，D-P11）。 */
internal fun recommendedSongsOf(
    cards: List<RecommendedSongCard>,
    topSongs: List<SongInfo>,
): List<SongInfo> = recommendedPoolOf(cards, topSongs).take(6)

/**
 * 刷新合并（自查批B 首页部分失败，纯函数单测）：失败分区保留
 * 旧数据（不被空覆盖成假空），成功分区（含成功空）用新数据；
 * 全失败且旧有内容时整表保留旧数据。failedSections 透传新结果
 * 供页面明示；error 按合并后内容重算（有内容不进错误态）。
 */
internal fun mergeHomeRefresh(
    old: HomeLoadResult,
    loaded: HomeLoadResult,
): HomeLoadResult {
    if (!old.hasContent) return loaded
    val failed = loaded.failedSections.toSet()
    val merged = HomeLoadResult(
        daily = if ("每日推荐" in failed) old.daily else loaded.daily,
        playlists = if ("推荐歌单" in failed) {
            old.playlists
        } else {
            loaded.playlists
        },
        topSongs = if ("新歌速递" in failed) {
            old.topSongs
        } else {
            loaded.topSongs
        },
        cards = if ("推荐歌曲" in failed) old.cards else loaded.cards,
        failedSections = loaded.failedSections,
    )
    return merged.copy(
        error = homeLoadError(
            merged.daily,
            merged.playlists,
            merged.topSongs,
            merged.cards,
        ),
    )
}

/** 部分失败明示文案（纯函数单测）：无失败 null，页面不弹。 */
internal fun homePartialFailureNotice(
    failedSections: List<String>,
    retainedOld: Boolean,
): String? = if (failedSections.isEmpty()) {
    null
} else if (retainedOld) {
    "部分刷新失败（${failedSections.joinToString("、")}），已保留当前内容"
} else {
    "部分内容加载失败（${failedSections.joinToString("、")}），稍后重试"
}

/** 四路全空才算首页加载失败（纯函数单测覆盖）。 */
internal fun homeLoadError(
    daily: DailyRecommend?,
    playlists: List<PlaylistSummary>,
    topSongs: List<SongInfo>,
    cards: List<RecommendedSongCard>,
    online: Boolean = com.suiting.car.data.NetworkStatus.isOnline(),
): String? = if (
    daily == null && playlists.isEmpty() &&
    topSongs.isEmpty() && cards.isEmpty()
) {
    com.suiting.car.data.networkErrorText("首页加载", online)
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
            // 异常才算推荐卡失败；8 组全空与全失败在该接口不可分，
            // 空列表按成功空处理不误报（登记合同批B）
            runCatching { ContentApi.recommendedSongCards(client) }
                .getOrNull()
        }
        val dailyResult = dailyDeferred.await()
        val playlistsResult = playlistsDeferred.await()
        val topSongsResult = topSongsDeferred.await()
        val cardsResult = cardsDeferred.await()
        val daily = (dailyResult as? KgApiResult.Success)?.value
        val playlists = (playlistsResult as? KgApiResult.Success)
            ?.value ?: emptyList()
        val topSongs = (topSongsResult as? KgApiResult.Success)
            ?.value ?: emptyList()
        val cards = cardsResult ?: emptyList()
        val failedSections = buildList {
            if (dailyResult !is KgApiResult.Success) add("每日推荐")
            if (playlistsResult !is KgApiResult.Success) add("推荐歌单")
            if (topSongsResult !is KgApiResult.Success) add("新歌速递")
            if (cardsResult == null) add("推荐歌曲")
        }
        HomeLoadResult(
            daily = daily,
            playlists = playlists,
            topSongs = topSongs,
            cards = cards,
            error = homeLoadError(daily, playlists, topSongs, cards),
            failedSections = failedSections,
        )
    }
