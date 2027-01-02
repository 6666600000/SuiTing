package com.suiting.car.ui.phone

import com.suiting.car.kugou.ArtistAlbum
import com.suiting.car.kugou.ArtistDetail
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import com.suiting.car.ui.ContentRoute

/**
 * 手机详情数据缓存（自查批C 中15）：进程内按 route kind+id
 * 缓存歌单/专辑/艺人/榜单详情，深栈返回/重进同详情不重拉
 * 不闪 loading，离线返回用缓存内容（不再整页错误）。
 *
 * 失效口径（合同登记 batchC）：
 * - 刷新动作：详情页错误重试（reloadKey 递增）强制重拉，
 *   成功覆盖缓存，失败保留旧缓存内容并提示；
 * - 登录态变化：条目记登录身份，身份不一致不可用，
 *   PhoneShell 监听身份变化整清（游客↔登录/换号不串数据）；
 * - 容量：LRU 上限 [PHONE_DETAIL_CACHE_CAPACITY] 条，
 *   超限淘汰最久未用；进程死亡即清（不落盘）。
 * 不缓存：每日推荐/新歌/卡片/电台/私人FM/排行榜列表/
 * 更多榜单/资料库二级页（时效或账号数据，每次进页重拉）。
 */
internal const val PHONE_DETAIL_CACHE_CAPACITY = 24

/** 详情缓存载荷（四类详情各一型，类型错配视为未命中）。 */
internal sealed interface PhoneDetailPayload

internal data class PhonePlaylistDetailPayload(
    val info: PlaylistSummary?,
    val songs: List<SongInfo>,
) : PhoneDetailPayload

internal data class PhoneAlbumDetailPayload(
    val detail: ArtistAlbum?,
    val songs: List<SongInfo>,
) : PhoneDetailPayload

internal data class PhoneArtistDetailPayload(
    val detail: ArtistDetail?,
    val hotSongs: List<SongInfo>,
    val albums: List<ArtistAlbum>,
) : PhoneDetailPayload

internal data class PhoneRankDetailPayload(
    val songs: List<SongInfo>,
) : PhoneDetailPayload

/**
 * 缓存键（纯函数单测）：只取 kind+id，同一详情从不同入口
 * 打开（标题/封面串不同）命中同一条目。
 */
internal fun phoneDetailCacheKey(route: ContentRoute): String =
    "${route.kind.name}:${route.id}"

/**
 * 登录身份键（纯函数单测）：游客恒 "guest"，登录用 userid，
 * 换号/登出身份必变，旧条目不可用。
 */
internal fun phoneDetailCacheIdentity(
    isLoggedIn: Boolean,
    userid: String,
): String = if (isLoggedIn && userid.isNotEmpty() && userid != "0") {
    "user:$userid"
} else {
    "guest"
}

/**
 * 缓存可用判定（纯函数单测）：身份一致且非强制刷新才可用；
 * 强制刷新（重试）绕过缓存重拉。
 */
internal fun phoneDetailCacheUsable(
    entryIdentity: String,
    currentIdentity: String,
    forceRefresh: Boolean,
): Boolean = !forceRefresh && entryIdentity == currentIdentity

/**
 * LRU 缓存本体（单测覆盖淘汰/身份/强制刷新）：accessOrder
 * 链表，get 命中刷新最近使用序，put 超限淘汰最久未用。
 */
internal class PhoneDetailCacheStore(
    private val capacity: Int = PHONE_DETAIL_CACHE_CAPACITY,
) {
    private data class Entry(
        val identity: String,
        val payload: PhoneDetailPayload,
    )

    private val entries =
        object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Entry>?,
            ): Boolean = size > capacity
        }

    @Synchronized
    fun get(
        key: String,
        currentIdentity: String,
        forceRefresh: Boolean,
    ): PhoneDetailPayload? {
        val entry = entries[key] ?: return null
        if (!phoneDetailCacheUsable(
                entry.identity,
                currentIdentity,
                forceRefresh,
            )
        ) {
            // 身份不一致的旧条目直接清掉，不留给下个身份误命中
            if (entry.identity != currentIdentity) entries.remove(key)
            return null
        }
        return entry.payload
    }

    @Synchronized
    fun put(key: String, identity: String, payload: PhoneDetailPayload) {
        entries[key] = Entry(identity, payload)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size
}

/** 进程内单例（同 PhoneDiscoverCache 先例，手机壳独占）。 */
internal object PhoneDetailCache {
    val store = PhoneDetailCacheStore()

    fun clear() = store.clear()
}
