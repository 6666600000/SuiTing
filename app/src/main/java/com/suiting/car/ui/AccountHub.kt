// 批4 账号状态中枢：资料库/设置/收藏/加入歌单共用同一份账号数据。
// 游客降级（shiyin-car 口径）：无登录门，账号功能 toast 引导登录；
// 收藏同步账号（批2 本地态转真）：我喜欢歌单增删曲目走 LibraryApi，
// 本地只缓存我喜欢曲目 hash 集做心形状态判定，服务端为真值。
package com.suiting.car.ui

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
val LocalNotice = compositionLocalOf<(String) -> Unit> { {} }
val LocalOpenLogin = compositionLocalOf<() -> Unit> { {} }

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
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var lastSyncMs by mutableStateOf<Long?>(null)
        private set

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
    suspend fun refreshAll(manual: Boolean = false) {
        if (!shouldSync(prefs.syncPlaylists, manual)) return
        if (!isLoggedIn) {
            playlists = emptyList()
            profile = null
            vip = null
            cloudInfo = null
            follows = emptyList()
            likedSongs = emptyList()
            likedLoadedForListId = null
            return
        }
        loading = true
        error = null
        coroutineScope {
            val playlistsDeferred = async {
                runCatching { LibraryApi.userPlaylistsAll(client) }.getOrNull()
            }
            val profileDeferred = async {
                runCatching { LibraryApi.userDetail(client) }.getOrNull()
            }
            val vipDeferred = async {
                runCatching { LibraryApi.userVipDetail(client) }.getOrNull()
            }
            val cloudDeferred = async {
                runCatching { LibraryApi.userCloud(client, 1, 1) }.getOrNull()
            }
            val followDeferred = async {
                runCatching { LibraryApi.userFollow(client) }.getOrNull()
            }
            when (val r = playlistsDeferred.await()) {
                is KgApiResult.Success -> playlists = r.value
                is KgApiResult.Failure ->
                    error = "歌单同步失败 错误码 ${r.errorCode ?: r.status}"
                null -> error = "歌单同步失败，检查网络后重试"
            }
            (profileDeferred.await() as? KgApiResult.Success)?.let {
                profile = it.value
                prefs.accountNickname = it.value.nickname
                // 空头像不覆盖已存值（登录时存的 pic 别被刷没）
                it.value.avatarUrl?.let { url ->
                    prefs.accountAvatarUrl = url
                }
            }
            (vipDeferred.await() as? KgApiResult.Success)?.let { vip = it.value }
            (cloudDeferred.await() as? KgApiResult.Success)?.let {
                cloudInfo = it.value.info
                cloudCount = it.value.info.totalCount
            }
            (followDeferred.await() as? KgApiResult.Success)?.let {
                follows = it.value
            }
        }
        lastSyncMs = System.currentTimeMillis()
        loading = false
    }

    suspend fun refreshPlaylists(manual: Boolean = false): Boolean {
        if (!shouldSync(prefs.syncPlaylists, manual)) return false
        if (!isLoggedIn) return false
        return when (val r = runCatching {
            LibraryApi.userPlaylistsAll(client)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                playlists = r.value
                lastSyncMs = System.currentTimeMillis()
                true
            }
            else -> false
        }
    }

    /**
     * 确保我喜欢曲目已加载（心形状态/取消收藏用）。
     * 同步关掉且尚未加载时不自动拉取（心形按未收藏显示，
     * 点收藏走手动路径回读）；已加载缓存照常返回。
     */
    suspend fun ensureLikedSongs(force: Boolean = false): List<SongInfo> {
        if (!force && !prefs.syncPlaylists && likedLoadedForListId == null) {
            return likedSongs
        }
        val liked = likedPlaylist ?: run {
            if (playlists.isEmpty()) refreshPlaylists(manual = force)
            likedPlaylist
        } ?: return emptyList()
        if (!force && likedLoadedForListId == liked.id) return likedSongs
        val r = runCatching {
            ContentApi.playlistTracksAll(client, liked.id)
        }.getOrNull()
        if (r is KgApiResult.Success) {
            likedSongs = r.value.allSongs
            likedLoadedForListId = liked.id
        }
        return likedSongs
    }

    suspend fun isFavorite(song: SongInfo): Boolean {
        if (!isLoggedIn || song.hash.isEmpty()) return false
        return ensureLikedSongs().any { it.hash == song.hash }
    }

    /**
     * 收藏开关同步账号：已收藏→从我喜欢移除（fileid），未收藏→加入我喜欢。
     * 返回提示文案；游客返回引导登录文案（调用方 toast）。
     */
    suspend fun toggleFavorite(song: SongInfo): String {
        if (!isLoggedIn) return "登录后才能收藏，点右上账号扫码登录"
        if (song.hash.isEmpty()) return "这首歌暂不可收藏"
        val liked = likedPlaylist ?: run {
            refreshPlaylists(manual = true)
            likedPlaylist
        } ?: return "未找到「我喜欢」歌单，同步后重试"
        val listId = liked.listId ?: return "「我喜欢」缺少 listid，同步后重试"
        val current = ensureLikedSongs()
        val existing = current.firstOrNull { it.hash == song.hash }
        return if (existing != null) {
            when (val r = runCatching {
                LibraryApi.removeTracks(client, listId, listOf(existing))
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    likedSongs = likedSongs.filter { it.hash != song.hash }
                    "已取消收藏"
                }
                is KgApiResult.Failure ->
                    "取消收藏失败 错误码 ${r.errorCode ?: r.status}"
                null -> "取消收藏失败，检查网络后重试"
            }
        } else {
            when (val r = runCatching {
                LibraryApi.addTracks(client, listId, listOf(song))
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    likedSongs = listOf(song) + likedSongs
                    "已收藏到「我喜欢」"
                }
                is KgApiResult.Failure ->
                    "收藏失败 错误码 ${r.errorCode ?: r.status}"
                null -> "收藏失败，检查网络后重试"
            }
        }
    }

    /** 批量收藏（多选栏）：逐首加入我喜欢，已在其中的跳过。 */
    suspend fun favoriteSongs(songs: List<SongInfo>): String {
        if (!isLoggedIn) return "登录后才能收藏，点右上账号扫码登录"
        val liked = likedPlaylist ?: run {
            refreshPlaylists(manual = true)
            likedPlaylist
        } ?: return "未找到「我喜欢」歌单，同步后重试"
        val listId = liked.listId ?: return "「我喜欢」缺少 listid，同步后重试"
        val existingHashes = ensureLikedSongs().map { it.hash }.toSet()
        val toAdd = songs.filter { it.hash.isNotEmpty() && it.hash !in existingHashes }
        if (toAdd.isEmpty()) return "所选歌曲已在「我喜欢」中"
        return when (val r = runCatching {
            LibraryApi.addTracks(client, listId, toAdd)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                likedSongs = toAdd + likedSongs
                "已收藏 ${toAdd.size} 首到「我喜欢」"
            }
            is KgApiResult.Failure -> "收藏失败 错误码 ${r.errorCode ?: r.status}"
            null -> "收藏失败，检查网络后重试"
        }
    }

    /** 加入歌单（单曲/多选共用，批3 登记项）。 */
    suspend fun addToPlaylist(
        playlist: PlaylistSummary,
        songs: List<SongInfo>,
    ): String {
        if (!isLoggedIn) return "登录后才能加入歌单，点右上账号扫码登录"
        val listId = playlist.listId ?: return "该歌单缺少 listid，同步后重试"
        val playable = songs.filter { it.hash.isNotEmpty() }
        if (playable.isEmpty()) return "没有可加入的歌曲"
        return when (val r = runCatching {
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
            null -> "加入失败，检查网络后重试"
        }
    }

    suspend fun createPlaylist(name: String): String {
        if (!isLoggedIn) return "登录后才能新建歌单"
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "歌单名不能为空"
        return when (val r = runCatching {
            LibraryApi.createPlaylist(client, trimmed)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                refreshPlaylists(manual = true)
                "已新建歌单「$trimmed」"
            }
            is KgApiResult.Failure -> "新建失败 错误码 ${r.errorCode ?: r.status}"
            null -> "新建失败，检查网络后重试"
        }
    }

    suspend fun collectPlaylist(name: String, gid: String): String {
        if (!isLoggedIn) return "登录后才能收藏歌单，点右上账号扫码登录"
        if (gid.isEmpty()) return "该歌单缺少全局 id，无法收藏"
        return when (val r = runCatching {
            LibraryApi.collectPlaylist(client, name, gid)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                refreshPlaylists(manual = true)
                "已收藏歌单「$name」"
            }
            is KgApiResult.Failure -> "收藏失败 错误码 ${r.errorCode ?: r.status}"
            null -> "收藏失败，检查网络后重试"
        }
    }

    suspend fun collectAlbum(name: String, albumId: String, singerId: String): String {
        if (!isLoggedIn) return "登录后才能收藏专辑，点右上账号扫码登录"
        return when (val r = runCatching {
            LibraryApi.collectAlbum(client, name, albumId, singerId)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                refreshPlaylists(manual = true)
                "已收藏专辑「$name」"
            }
            is KgApiResult.Failure -> "收藏失败 错误码 ${r.errorCode ?: r.status}"
            null -> "收藏失败，检查网络后重试"
        }
    }

    /** 删除自建/取消收藏（delete_playlist 同一端点）。 */
    suspend fun deletePlaylist(playlist: PlaylistSummary): String {
        if (!isLoggedIn) return "登录后才能管理歌单"
        val listId = playlist.listId ?: return "该歌单缺少 listid，同步后重试"
        return when (val r = runCatching {
            LibraryApi.deletePlaylist(client, listId)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                playlists = playlists.filter { it.id != playlist.id }
                "已删除「${playlist.title}」"
            }
            is KgApiResult.Failure -> "删除失败 错误码 ${r.errorCode ?: r.status}"
            null -> "删除失败，检查网络后重试"
        }
    }

    /** 登出回游客（session.logout + 落盘 + 清账号缓存，队列不动）。 */
    fun logout() {
        session.logout()
        sessionStore.save(session)
        prefs.accountNickname = null
        prefs.accountAvatarUrl = null
        playlists = emptyList()
        profile = null
        vip = null
        cloudInfo = null
        cloudCount = null
        follows = emptyList()
        likedSongs = emptyList()
        likedLoadedForListId = null
        error = null
    }
}
