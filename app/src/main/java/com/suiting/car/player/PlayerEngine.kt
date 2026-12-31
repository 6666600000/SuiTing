// 批2 播放内核：Media3 ExoPlayer + MediaSession + 队列/模式/音质取流。
// - 队列整队进 ExoPlayer，MediaItem 用 suiting://track/<hash> 虚拟 URI，
//   ResolvingDataSource 在加载线程按需取流（机制同 OneMusic melora://），
//   顺序/随机/单曲走 player 原生 shuffleMode/repeatMode，蓝牙/通知/方控
//   next/previous 全部走同一队列。
// - 音质取流失败逐档降（player_logic.dart nextLowerQuality）；
//   VIP/专辑购买错误露出文案并跳下一首（连续失败封顶防死循环）。
// - 蓝牙/通知歌词标题矩阵见 Lyric.kt；元数据经 replaceMediaItem 更新
//   （同 mediaId 不打断播放，OneMusic 同款）。
// - EAS：开播抢焦点、暂停补焦、状态/歌词上行（CarBridge）。
package com.suiting.car.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.suiting.car.MainActivity
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.eas.CarBridge
import com.suiting.car.eas.EasControlHandler
import com.suiting.car.kugou.KgClient
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.api.SongApi
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** 播放模式：顺序/随机/单曲循环。 */
enum class PlayMode(val label: String) {
    Sequence("顺序播放"),
    Shuffle("随机播放"),
    RepeatOne("单曲循环"),
    ;

    fun next(): PlayMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromName(name: String?): PlayMode = entries.firstOrNull { it.name == name } ?: Sequence
    }
}

data class PlayerUiState(
    val queue: List<SongInfo> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val mode: PlayMode = PlayMode.Sequence,
    val quality: AudioQuality = AudioQuality.Standard,
    val actualQuality: AudioQuality? = null,
    val bluetoothLyrics: Boolean = true,
    val notificationLyrics: Boolean = false,
    val easEnabled: Boolean = true,
    val lyricLines: List<LyricLine> = emptyList(),
    val error: String? = null,
) {
    val current: SongInfo? get() = queue.getOrNull(currentIndex)
}

@androidx.annotation.OptIn(UnstableApi::class)
class PlayerEngine(
    context: Context,
    val kgClientRef: KgClient,
    private val prefs: PlayerPrefs,
) : EasControlHandler {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(
        PlayerUiState(
            mode = prefs.playMode,
            quality = prefs.quality,
            bluetoothLyrics = prefs.bluetoothLyrics,
            notificationLyrics = prefs.notificationLyrics,
            easEnabled = prefs.easEnabled,
        ),
    )
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** hash -> SongInfo（DataSource 解析与歌词用）。 */
    private val registry = ConcurrentHashMap<String, SongInfo>()

    /** hash+quality -> (url, 时间戳)，取流地址短缓存防重复请求。 */
    private val urlCache = ConcurrentHashMap<String, Pair<String, Long>>()

    @Volatile
    private var lastResolveError: String? = null

    private var consecutiveErrors = 0
    private var lastMetadataKey: String? = null
    private var lyricJobHash: String? = null

    val player: ExoPlayer
    val session: MediaSession

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                consecutiveErrors = 0
                CarBridge.notifyPlayStarted()
            } else {
                CarBridge.notifyPaused()
            }
            syncMetadata(force = true)
            pushEasState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _state.update { it.copy(currentIndex = player.currentMediaItemIndex) }
            onTrackChanged()
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = lastResolveError ?: "播放失败：${error.errorCodeName}"
            lastResolveError = null
            consecutiveErrors++
            val queueSize = player.mediaItemCount
            if (queueSize > 1 && consecutiveErrors < queueSize && player.hasNextMediaItem()) {
                _state.update { it.copy(error = "$message，已跳下一首") }
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            } else {
                _state.update { it.copy(error = message, isPlaying = false) }
            }
        }
    }


    init {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("SuiTing/0.3.0 (Android)")
            .setAllowCrossProtocolRedirects(true)
        val resolvingFactory = DataSource.Factory {
            ResolvingDataSource(
                DefaultDataSource(appContext, httpFactory.createDataSource()),
            ) { dataSpec -> resolveDataSpec(dataSpec) }
        }
        player = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        applyMode(_state.value.mode)
        val sessionActivity = android.app.PendingIntent.getActivity(
            appContext, 0,
            Intent(appContext, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE or
                android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(appContext, player)
            .setSessionActivity(sessionActivity)
            .build()
        player.addListener(playerListener)
        CarBridge.handler = this
        CarBridge.init(appContext, prefs.easEnabled)
        startTicker()
    }

    // ---------------------------------------------------------------- 队列/控制

    fun playQueue(songs: List<SongInfo>, startIndex: Int) {
        if (songs.isEmpty()) return
        songs.forEach { registry[it.hash] = it }
        val items = songs.map { mediaItemOf(it) }
        consecutiveErrors = 0
        lastMetadataKey = null
        player.setMediaItems(items, startIndex.coerceIn(0, songs.lastIndex), 0L)
        player.prepare()
        player.play()
        ensureServiceStarted()
        _state.update {
            it.copy(queue = songs, currentIndex = startIndex, error = null, lyricLines = emptyList())
        }
        onTrackChanged()
    }

    /**
     * 多选批量「下一首」（car_song_list_actions.dart CarSelectionBottomBar）：
     * 插入当前曲之后；队列为空时等价整队播放。
     */
    fun playNext(songs: List<SongInfo>) {
        val playable = songs.filter { it.hash.isNotEmpty() }
        if (playable.isEmpty()) return
        if (player.mediaItemCount == 0) {
            playQueue(playable, 0)
            return
        }
        playable.forEach { registry[it.hash] = it }
        val insertAt = (player.currentMediaItemIndex + 1)
            .coerceIn(0, player.mediaItemCount)
        player.addMediaItems(insertAt, playable.map { mediaItemOf(it) })
        _state.update { state ->
            val queue = state.queue.toMutableList()
            val at = insertAt.coerceIn(0, queue.size)
            queue.addAll(at, playable)
            state.copy(queue = queue)
        }
    }

    fun togglePlay() {
        if (player.mediaItemCount == 0) return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0)
            }
            player.play()
            ensureServiceStarted()
        }
    }

    fun play() {
        if (player.mediaItemCount == 0) return
        player.play()
        ensureServiceStarted()
    }

    fun pause() = player.pause()

    fun next(): Boolean {
        if (!player.hasNextMediaItem()) return false
        player.seekToNextMediaItem()
        player.play()
        return true
    }

    fun previous(): Boolean {
        if (player.currentPosition > 3000L) {
            player.seekTo(0)
            return true
        }
        if (!player.hasPreviousMediaItem()) return false
        player.seekToPreviousMediaItem()
        player.play()
        return true
    }

    fun seekTo(positionMs: Long) {
        if (player.mediaItemCount == 0) return
        player.seekTo(positionMs.coerceAtLeast(0))
        syncMetadata(force = true)
        pushEasState()
    }

    fun playAt(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        player.seekTo(index, 0L)
        player.play()
        ensureServiceStarted()
    }

    fun cycleMode() = setMode(_state.value.mode.next())

    fun setMode(mode: PlayMode) {
        prefs.playMode = mode
        applyMode(mode)
        _state.update { it.copy(mode = mode) }
        pushEasState()
    }

    private fun applyMode(mode: PlayMode) {
        player.shuffleModeEnabled = mode == PlayMode.Shuffle
        player.repeatMode = if (mode == PlayMode.RepeatOne) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_ALL
        }
    }

    /** 切音质：清取流缓存，当前曲按新档位重新取流并保持进度。 */
    fun setQuality(quality: AudioQuality) {
        if (quality == _state.value.quality) return
        prefs.quality = quality
        urlCache.clear()
        _state.update { it.copy(quality = quality, actualQuality = null) }
        if (player.mediaItemCount > 0) {
            val index = player.currentMediaItemIndex
            val position = player.currentPosition
            val wasPlaying = player.isPlaying
            player.setMediaItems(
                _state.value.queue.map { mediaItemOf(it) },
                index,
                position,
            )
            player.prepare()
            if (wasPlaying) player.play()
            lastMetadataKey = null
        }
    }

    fun setBluetoothLyrics(enabled: Boolean) {
        prefs.bluetoothLyrics = enabled
        _state.update { it.copy(bluetoothLyrics = enabled) }
        syncMetadata(force = true)
    }

    fun setNotificationLyrics(enabled: Boolean) {
        prefs.notificationLyrics = enabled
        _state.update { it.copy(notificationLyrics = enabled) }
        syncMetadata(force = true)
    }

    fun setEasEnabled(enabled: Boolean) {
        prefs.easEnabled = enabled
        _state.update { it.copy(easEnabled = enabled) }
        CarBridge.setEnabled(enabled)
        if (enabled) pushEasState()
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // ---------------------------------------------------------------- 取流

    /** 加载线程同步取流：逐档降级，成功缓存 5 分钟。 */
    private fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme != "suiting") return dataSpec
        val hash = uri.lastPathSegment ?: throw IOException("无效曲目地址")
        val song = registry[hash] ?: throw IOException("曲目信息缺失")
        var quality: AudioQuality? = _state.value.quality
        var lastFailure: String? = null
        while (quality != null) {
            val cacheKey = "$hash|${quality.apiValue}"
            val cached = urlCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.second < 5 * 60_000L) {
                onResolvedQuality(quality)
                return dataSpec.buildUpon().setUri(Uri.parse(cached.first)).setKey(null).build()
            }
            val result = runBlocking {
                runCatching { SongApi.getPlayUrl(kgClientRef, song, quality) }
            }
            val playUrl = (result.getOrNull() as? KgApiResult.Success)?.value
            if (playUrl != null && playUrl.urls.isNotEmpty()) {
                val url = playUrl.urls.first()
                urlCache[cacheKey] = url to System.currentTimeMillis()
                onResolvedQuality(quality)
                return dataSpec.buildUpon().setUri(Uri.parse(url)).setKey(null).build()
            }
            lastFailure = describeResolveFailure(result.getOrNull(), playUrl)
            quality = quality.nextLower()
        }
        lastResolveError = lastFailure ?: "取流失败"
        throw IOException(lastResolveError)
    }

    private fun describeResolveFailure(
        result: KgApiResult<com.suiting.car.kugou.PlayUrlData>?,
        playUrl: com.suiting.car.kugou.PlayUrlData?,
    ): String = when {
        playUrl?.requiresVip == true -> "该歌曲需要 VIP"
        playUrl?.requiresAlbumPurchase == true -> "该歌曲需要购买专辑"
        result is KgApiResult.Failure && result.errorCode != null ->
            "取流失败 error_code=${result.errorCode}"
        else -> "取流失败，请稍后重试"
    }

    private fun onResolvedQuality(quality: AudioQuality) {
        if (_state.value.actualQuality != quality) {
            _state.update { it.copy(actualQuality = quality) }
        }
    }

    private fun mediaItemOf(song: SongInfo): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(song.name)
            .setArtist(song.singer)
            .setAlbumTitle(song.albumName)
            .setArtworkUri(song.cover().takeIf { it.isNotEmpty() }?.let { Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setMediaId(song.hash)
            .setUri(Uri.Builder().scheme("suiting").authority("track")
                .appendPath(song.hash).build())
            .setMediaMetadata(metadata)
            .build()
    }

    // ---------------------------------------------------------------- 监听/同步

    private fun onTrackChanged() {
        val song = _state.value.current ?: run {
            val index = player.currentMediaItemIndex
            _state.update { it.copy(currentIndex = index) }
            _state.value.current
        } ?: return
        _state.update { it.copy(lyricLines = emptyList(), actualQuality = null) }
        lastMetadataKey = null
        syncMetadata(force = true)
        pushEasState()
        fetchLyric(song)
    }

    private fun fetchLyric(song: SongInfo) {
        lyricJobHash = song.hash
        scope.launch(Dispatchers.IO) {
            val text = runCatching { SongApi.fetchLyricText(kgClientRef, song) }.getOrNull()
            val lines = text?.let { LyricParser.parse(it) } ?: emptyList()
            launch(Dispatchers.Main) {
                if (lyricJobHash == song.hash && _state.value.current?.hash == song.hash) {
                    _state.update { it.copy(lyricLines = lines) }
                    syncMetadata(force = true)
                    pushEasState()
                }
            }
        }
    }

    /** 蓝牙/通知歌词标题同步到 MediaSession 元数据（行变化才 replace）。 */
    private fun syncMetadata(force: Boolean = false) {
        val song = _state.value.current ?: return
        val index = player.currentMediaItemIndex
        if (index !in 0 until player.mediaItemCount) return
        val composed = LyricMetadataMatrix.compose(
            songTitle = song.name,
            singer = song.singer,
            lines = _state.value.lyricLines,
            positionMs = player.currentPosition,
            playing = player.isPlaying,
            bluetoothEnabled = _state.value.bluetoothLyrics,
            notificationEnabled = _state.value.notificationLyrics,
        )
        val key = "${song.hash}|${composed.title}|${composed.artist}|${composed.displayTitle}"
        if (!force && key == lastMetadataKey) return
        lastMetadataKey = key
        val item = player.getMediaItemAt(index)
        val metadata = item.mediaMetadata.buildUpon()
            .setTitle(composed.title)
            .setArtist(composed.artist)
            .setDisplayTitle(composed.displayTitle)
            .setAlbumTitle(song.albumName)
            .setArtworkUri(song.cover().takeIf { it.isNotEmpty() }?.let { Uri.parse(it) })
            .build()
        player.replaceMediaItem(index, item.buildUpon().setMediaMetadata(metadata).build())
    }

    private fun pushEasState() {
        val song = _state.value.current ?: return
        val lines = _state.value.lyricLines
        CarBridge.updateNowPlaying(
            title = song.name,
            artist = song.singer,
            album = song.albumName,
            artwork = song.cover().takeIf { it.isNotEmpty() },
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                ?: song.duration * 1000,
            positionMs = player.currentPosition,
            playing = player.isPlaying,
            lyric = lines.takeIf { it.isNotEmpty() }?.let { LyricParser.toLrc(it) },
            lyricLine = LyricParser.lineAt(lines, player.currentPosition)
                ?.takeIf { it.isNotEmpty() },
        )
    }

    private fun startTicker() {
        scope.launch {
            var easTick = 0
            while (isActive) {
                delay(250)
                if (player.mediaItemCount == 0) continue
                val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                    ?: (_state.value.current?.duration ?: 0) * 1000
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition,
                        durationMs = duration,
                        isPlaying = player.isPlaying,
                        currentIndex = player.currentMediaItemIndex,
                    )
                }
                if (player.isPlaying) {
                    syncMetadata()
                    if (++easTick % 4 == 0) pushEasState()
                }
            }
        }
    }

    private fun ensureServiceStarted() {
        runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, PlaybackService::class.java),
            )
        }
    }

    // ---------------------------------------------------------------- EAS 回调

    override fun onEasPlay() = play()
    override fun onEasPause() = pause()
    override fun onEasNext(): Boolean = next()
    override fun onEasPrevious(): Boolean = previous()

    override fun onEasLoopModeChange(code: Int) {
        // 媒体中心 loop code 映射未实车确认：暂按 PlayMode 序号对齐，待实机校准。
        PlayMode.entries.getOrNull(code)?.let { setMode(it) }
    }

    override fun easLoopModeCode(): Int = _state.value.mode.ordinal
}
