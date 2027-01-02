// 批4 账号状态中枢：资料库/设置/收藏/加入歌单共用同一份账号数据。
// 游客降级（shiyin-car 口径）：无登录门，账号功能 toast 引导登录；
// 收藏同步账号（批2 本地态转真）：我喜欢歌单增删曲目走 LibraryApi，
// 本地只缓存我喜欢曲目 hash 集做心形状态判定，服务端为真值。
package com.suiting.car.ui

import com.suiting.car.data.loadFailureText

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.data.SessionStore
import com.suiting.car.data.shouldSync
import com.suiting.car.kugou.CloudDriveInfo
import com.suiting.car.kugou.FollowArtist
import com.suiting.car.kugou.LibraryGroups
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.UserProfileInfo
import com.suiting.car.kugou.UserVipInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.api.LibraryApi
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

val LocalAccount = compositionLocalOf<AccountController?> { null }
// 漏挂 Provider 必须当场炸，不静默变死控件（D-M8）
val LocalNotice = compositionLocalOf<(String) -> Unit> {
    error("LocalNotice provider missing")
}
val LocalOpenLogin = compositionLocalOf<() -> Unit> {
    error("LocalOpenLogin provider missing")
}

/** 同步状态四态：未同步/同步中/全成功/部分失败/全失败分开报。 */
enum class SyncState { Never, Syncing, Ok, Partial, Failed }

/**
 * 五路结果汇总（纯函数单测）：全成功 Ok、全失败 Failed、
 * 其余 Partial 并列出失败路名。lastSync 只在 Ok 时记。
 */
internal fun syncOutcome(
    results: List<Pair<String, Boolean>>,
): Pair<SyncState, List<String>> {
    val failed = results.filter { !it.second }.map { it.first }
    val state = when {
        failed.isEmpty() -> SyncState.Ok
        failed.size == results.size -> SyncState.Failed
        else -> SyncState.Partial
    }
    return state to failed
}

/**
 * 关注同步错误文案（批B 中8，纯函数单测）：成功 null 清错，
 * 失败/异常明示错误码/网络——关注页据此呈错误可重试，
 * 不把部分失败伪装成「暂无关注歌手」。
 */
internal fun followsSyncError(
    success: Boolean,
    errorCode: Long?,
    status: Long?,
    online: Boolean = com.suiting.car.data.NetworkStatus.isOnline(),
): String? = when {
    success -> null
    errorCode != null || status != null ->
        "关注歌手同步失败 错误码 ${errorCode ?: status}"
    else -> com.suiting.car.data.networkErrorText("关注歌手同步", online)
}

/** runCatching 不吞取消：CancellationException 必须上抛。 */
internal suspend fun <T> runCatchingCancellable(
    block: suspend () -> T,
): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

class AccountController(
    context: Context,
    val engine: PlayerEngine,
    val prefs: PlayerPrefs,
) {
    private val sessionStore = SessionStore(context.applicationContext)
    private val client get() = engine.kgClientRef
    val session get() = client.session
    val isLoggedIn: Boolean get() = session.isLoggedIn

    var playlists by mutableStateOf<List<PlaylistSummary>>(emptyList())
        private set
    var profile by mutableStateOf<UserProfileInfo?>(null)
        private set
    var vip by mutableStateOf<UserVipInfo?>(null)
        private set
    var cloudInfo by mutableStateOf<CloudDriveInfo?>(null)
        private set
    var cloudCount by mutableStateOf<Long?>(null)
        private set
    var follows by mutableStateOf<List<FollowArtist>>(emptyList())
        private set
    /** 关注路单独错误（批B 中8）：error 只记歌单路，关注失败另记。 */
    var followsError by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var lastSyncMs by mutableStateOf<Long?>(null)
        private set
    var syncState by mutableStateOf(SyncState.Never)
        private set
    var syncFailedParts by mutableStateOf<List<String>>(emptyList())
        private set
    private var refreshGeneration = 0

    /** 我喜欢曲目缓存（hash 集 + 原始条目，移除收藏需要 fileid）。 */
    var likedSongs by mutableStateOf<List<SongInfo>>(emptyList())
        private set
    private var likedLoadedForListId: String? = null

    val groups: LibraryGroups get() = LibraryGroups.from(playlists)
    val likedPlaylist: PlaylistSummary? get() = groups.liked

    /** 真实头像统一出口：profile 优先，持久化兜底。 */
    val avatarUrl: String?
        get() = if (!isLoggedIn) null
        else profile?.avatarUrl ?: prefs.accountAvatarUrl

    val displayName: String
        get() = when {
            !isLoggedIn -> "游客模式"
            else -> profile?.nickname ?: prefs.accountNickname ?: "酷狗账号已登录"
        }

    /**
     * 全量刷新账号数据（歌单/资料/VIP/云盘容量/关注并行；单项失败不拖垮整页）。
     * 同步开关门控（自查 B 段）：自动入口（manual=false，默认）读
     * prefs.syncPlaylists，关掉直接返回不发请求；手动入口
     * （同步键/错误重试/打开开关）传 manual=true 放行。
     */
    suspend fun refreshAll(manual: Boolean = false): SyncState {
        if (!shouldSync(prefs.syncPlaylists, manual)) return syncState
        if (!isLoggedIn) {
            playlists = emptyList()
            profile = null
            vip = null
            cloudInfo = null
            follows = emptyList()
            followsError = null
            likedSongs = emptyList()
            likedLoadedForListId = null
            syncState = SyncState.Never
            syncFailedParts = emptyList()
            lastSyncMs = null
            return syncState
        }
        // 并发世代：旧请求后完成不许覆盖新数据/更新 lastSync（N10）
        val generation = ++refreshGeneration
        loading = true
        syncState = SyncState.Syncing
        error = null
        try {
            var playlistsResult: KgApiResult<List<PlaylistSummary>>? = null
            var profileResult: KgApiResult<UserProfileInfo>? = null
            var vipResult: KgApiResult<UserVipInfo>? = null
            var cloudResult: KgApiResult<com.suiting.car.kugou.CloudDriveResult>? = null
            var followResult: KgApiResult<List<FollowArtist>>? = null
            coroutineScope {
                val playlistsDeferred = async {
                    runCatchingCancellable {
                        LibraryApi.userPlaylistsAll(client)
                    }.getOrNull()
                }
                val profileDeferred = async {
                    runCatchingCancellable {
                        LibraryApi.userDetail(client)
                    }.getOrNull()
                }
                val vipDeferred = async {
                    runCatchingCancellable {
                        LibraryApi.userVipDetail(client)
                    }.getOrNull()
                }
                val cloudDeferred = async {
                    runCatchingCancellable {
                        LibraryApi.userCloud(client, 1, 1)
                    }.getOrNull()
                }
                val followDeferred = async {
                    runCatchingCancellable {
                        LibraryApi.userFollow(client)
                    }.getOrNull()
                }
                playlistsResult = playlistsDeferred.await()
                profileResult = profileDeferred.await()
                vipResult = vipDeferred.await()
                cloudResult = cloudDeferred.await()
                followResult = followDeferred.await()
            }
            if (generation != refreshGeneration) return syncState
            val playlistsOutcome = playlistsResult
            when (playlistsOutcome) {
                is KgApiResult.Success -> playlists = playlistsOutcome.value
                is KgApiResult.Failure ->
                    error = "歌单同步失败 错误码 " +
                        "${playlistsOutcome.errorCode ?: playlistsOutcome.status}"
                else -> error = loadFailureText("歌单同步")
            }
            (profileResult as? KgApiResult.Success)?.let {
                profile = it.value
                prefs.accountNickname = it.value.nickname
                // 空头像不覆盖已存值（登录时存的 pic 别被刷没）
                it.value.avatarUrl?.let { url ->
                    prefs.accountAvatarUrl = url
                }
            }
            (vipResult as? KgApiResult.Success)?.let { vip = it.value }
            (cloudResult as? KgApiResult.Success)?.let {
                cloudInfo = it.value.info
                cloudCount = it.value.info.totalCount
            }
            (followResult as? KgApiResult.Success)?.let {
                follows = it.value
            }
            // 批B 中8：关注失败单独记错（旧静默，关注页假空）
            followsError = followsSyncError(
                success = followResult is KgApiResult.Success,
                errorCode = (followResult as? KgApiResult.Failure)
                    ?.errorCode,
                status = (followResult as? KgApiResult.Failure)
                    ?.status,
            )
            val (state, failedParts) = syncOutcome(
                listOf(
                    "歌单" to (playlistsOutcome is KgApiResult.Success),
                    "资料" to (profileResult is KgApiResult.Success),
                    "VIP" to (vipResult is KgApiResult.Success),
                    "云盘" to (cloudResult is KgApiResult.Success),
                    "关注" to (followResult is KgApiResult.Success),
                ),
            )
            syncState = state
            syncFailedParts = failedParts
            // 全成功才记上次同步时间，部分/全失败不假报已同步
            if (state == SyncState.Ok) {
                lastSyncMs = System.currentTimeMillis()
            }
            return state
        } finally {
            if (generation == refreshGeneration) loading = false
        }
    }

    suspend fun refreshPlaylists(manual: Boolean = false): Boolean {
        if (!shouldSync(prefs.syncPlaylists, manual)) return false
        if (!isLoggedIn) return false
        return when (val r = runCatchingCancellable {
            LibraryApi.userPlaylistsAll(client)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                playlists = r.value
                // 单路刷新不记 lastSync（那是全量同步成功的时间）
                true
            }
            else -> false
        }
    }

    /**
     * null=加载失败/状态未知（与「确实没收藏」分开，N10）：
     * 收藏开关据此明说同步失败，不误走加入分支假报已收藏。
     */
    suspend fun ensureLikedSongs(force: Boolean = false): List<SongInfo>? {
        if (!force && !prefs.syncPlaylists && likedLoadedForListId == null) {
            return null
        }
        val liked = likedPlaylist ?: run {
            if (playlists.isEmpty()) refreshPlaylists(manual = force)
            likedPlaylist
        } ?: return null
        if (!force && likedLoadedForListId == liked.id) return likedSongs
        val r = runCatchingCancellable {
            ContentApi.playlistTracksAll(client, liked.id)
        }.getOrNull()
        if (r is KgApiResult.Success) {
            likedSongs = r.value.allSongs
            likedLoadedForListId = liked.id
            return likedSongs
        }
        return null
    }

    suspend fun isFavorite(song: SongInfo): Boolean {
        if (!isLoggedIn || song.hash.isEmpty()) return false
        return ensureLikedSongs()?.any { it.hash == song.hash } == true
    }

    /**
     * 收藏开关同步账号：已收藏→从我喜欢移除（fileid），未收藏→加入我喜欢。
     * 返回提示文案；游客返回引导登录文案（调用方 toast）。
     */
    suspend fun toggleFavorite(song: SongInfo): String {
        if (!isLoggedIn) return "登录后才能收藏"
        if (song.hash.isEmpty()) return "这首歌暂不可收藏"
        val liked = likedPlaylist ?: run {
            refreshPlaylists(manual = true)
            likedPlaylist
        } ?: return "未找到「我喜欢」歌单，同步后重试"
        val listId = liked.listId ?: return "「我喜欢」缺少 listid，同步后重试"
        // A2：手动收藏强制加载，关同步不恒失败
        val current = ensureLikedSongs(force = true)
            ?: return "收藏状态同步失败，稍后重试"
        val existing = current.firstOrNull { it.hash == song.hash }
        return if (existing != null) {
            when (val r = runCatchingCancellable {
                LibraryApi.removeTracks(client, listId, listOf(existing))
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    likedSongs = likedSongs.filter { it.hash != song.hash }
                    "已取消收藏"
                }
                is KgApiResult.Failure ->
                    "取消收藏失败 错误码 ${r.errorCode ?: r.status}"
                null -> loadFailureText("取消收藏")
            }
        } else {
            when (val r = runCatchingCancellable {
                LibraryApi.addTracks(client, listId, listOf(song))
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    likedSongs = listOf(song) + likedSongs
                    "已收藏到「我喜欢」"
                }
                is KgApiResult.Failure ->
                    "收藏失败 错误码 ${r.errorCode ?: r.status}"
                null -> loadFailureText("收藏")
            }
        }
    }

    /** 批量收藏（多选栏）：逐首加入我喜欢，已在其中的跳过。 */
    suspend fun favoriteSongs(songs: List<SongInfo>): String {
        if (!isLoggedIn) return "登录后才能收藏"
        val liked = likedPlaylist ?: run {
            refreshPlaylists(manual = true)
            likedPlaylist
        } ?: return "未找到「我喜欢」歌单，同步后重试"
        val listId = liked.listId ?: return "「我喜欢」缺少 listid，同步后重试"
        val existingHashes = (ensureLikedSongs(force = true)
            ?: return "收藏状态同步失败，稍后重试")
            .map { it.hash }.toSet()
        val toAdd = songs.filter { it.hash.isNotEmpty() && it.hash !in existingHashes }
        if (toAdd.isEmpty()) return "所选歌曲已在「我喜欢」中"
        return when (val r = runCatchingCancellable {
            LibraryApi.addTracks(client, listId, toAdd)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                likedSongs = toAdd + likedSongs
                "已收藏 ${toAdd.size} 首到「我喜欢」"
            }
            is KgApiResult.Failure -> "收藏失败 错误码 ${r.errorCode ?: r.status}"
            null -> loadFailureText("收藏")
        }
    }

    /** 加入歌单（单曲/多选共用，批3 登记项）。 */
    suspend fun addToPlaylist(
        playlist: PlaylistSummary,
        songs: List<SongInfo>,
    ): String {
        if (!isLoggedIn) return "登录后才能加入歌单"
        val listId = playlist.listId ?: return "该歌单缺少 listid，同步后重试"
        val playable = songs.filter { it.hash.isNotEmpty() }
        if (playable.isEmpty()) return "没有可加入的歌曲"
        return when (val r = runCatchingCancellable {
            LibraryApi.addTracks(client, listId, playable)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                if (playlist.isLikedPlaylist) {
                    val existing = likedSongs.map { it.hash }.toSet()
                    likedSongs = playable.filter { it.hash !in existing } + likedSongs
                }
                "已加入「${playlist.title}」${playable.size} 首"
            }
            is KgApiResult.Failure -> "加入失败 错误码 ${r.errorCode ?: r.status}"
            null -> loadFailureText("加入")
        }
    }

    suspend fun createPlaylist(name: String): String {
        if (!isLoggedIn) return "登录后才能新建歌单"
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "歌单名不能为空"
        return when (val r = runCatchingCancellable {
            LibraryApi.createPlaylist(client, trimmed)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                refreshPlaylists(manual = true)
                "已新建歌单「$trimmed」"
            }
            is KgApiResult.Failure -> "新建失败 错误码 ${r.errorCode ?: r.status}"
            null -> loadFailureText("新建")
        }
    }

    suspend fun collectPlaylist(name: String, gid: String): String {
        if (!isLoggedIn) return "登录后才能收藏歌单"
        if (gid.isEmpty()) return "该歌单缺少全局 id，无法收藏"
        return when (val r = runCatchingCancellable {
            LibraryApi.collectPlaylist(client, name, gid)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                refreshPlaylists(manual = true)
                "已收藏歌单「$name」"
            }
            is KgApiResult.Failure -> "收藏失败 错误码 ${r.errorCode ?: r.status}"
            null -> loadFailureText("收藏")
        }
    }

    suspend fun collectAlbum(name: String, albumId: String, singerId: String): String {
        if (!isLoggedIn) return "登录后才能收藏专辑"
        return when (val r = runCatchingCancellable {
            LibraryApi.collectAlbum(client, name, albumId, singerId)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                refreshPlaylists(manual = true)
                "已收藏专辑「$name」"
            }
            is KgApiResult.Failure -> "收藏失败 错误码 ${r.errorCode ?: r.status}"
            null -> loadFailureText("收藏")
        }
    }

    /** 删除自建/取消收藏（delete_playlist 同一端点）。 */
    suspend fun deletePlaylist(playlist: PlaylistSummary): String {
        if (!isLoggedIn) return "登录后才能管理歌单"
        val listId = playlist.listId ?: return "该歌单缺少 listid，同步后重试"
        return when (val r = runCatchingCancellable {
            LibraryApi.deletePlaylist(client, listId)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                playlists = playlists.filter { it.id != playlist.id }
                "已删除「${playlist.title}」"
            }
            is KgApiResult.Failure -> "删除失败 错误码 ${r.errorCode ?: r.status}"
            null -> loadFailureText("删除")
        }
    }

    /** 登出回游客（session.logout + 落盘 + 清账号缓存，队列不动）。 */
    fun logout() {
        session.logout()
        // C-M12：登出清取流缓存，旧账号链不串游客/新账号
        engine.clearResolveCaches()
        sessionStore.save(session)
        prefs.accountNickname = null
        prefs.accountAvatarUrl = null
        playlists = emptyList()
        profile = null
        vip = null
        cloudInfo = null
        cloudCount = null
        follows = emptyList()
        followsError = null
        likedSongs = emptyList()
        likedLoadedForListId = null
        error = null
        lastSyncMs = null
        syncState = SyncState.Never
        syncFailedParts = emptyList()
        refreshGeneration++
        loading = false
    }
}
