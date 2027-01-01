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
import com.suiting.car.data.LibraryStore
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.eas.CarBridge
import com.suiting.car.eas.EasControlHandler
import com.suiting.car.kugou.KgClient
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.api.LibraryApi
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

/** 播放模式：顺序/随机/单曲循环/列表循环（末位追加保 EAS code）。 */
enum class PlayMode(val label: String) {
    Sequence("顺序播放"),
    Shuffle("随机播放"),
    RepeatOne("单曲循环"),
    RepeatAll("列表循环"),
    ;

    fun next(): PlayMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromName(name: String?): PlayMode = entries.firstOrNull { it.name == name } ?: Sequence
    }
}

/** 歌词加载状态（批5 半屏歌词页空/加载/错误同构，状态屏口径）。 */
enum class LyricStatus { Idle, Loading, Ready, None, Error }

data class PlayerUiState(
    val queue: List<SongInfo> = emptyList(),
    /** 与 queue 平行的队列实例唯一标识（同曲重复入队也各异，列表 key 稳定不含 index）。 */
    val queueEntryIds: List<Long> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val mode: PlayMode = PlayMode.Sequence,
    val quality: AudioQuality = AudioQuality.Standard,
    val qualityAuto: Boolean = false,
    val actualQuality: AudioQuality? = null,
    val bluetoothLyrics: Boolean = true,
    val notificationLyrics: Boolean = false,
    val hudLyrics: Boolean = true,
    val lyricOffsetMs: Long = 0L,
    val easEnabled: Boolean = true,
    val lyricLines: List<LyricLine> = emptyList(),
    val lyricStatus: LyricStatus = LyricStatus.Idle,
    val lyricError: String? = null,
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
            qualityAuto = prefs.qualityAuto,
            bluetoothLyrics = prefs.bluetoothLyrics,
            notificationLyrics = prefs.notificationLyrics,
            hudLyrics = prefs.hudLyrics,
            lyricOffsetMs = prefs.lyricOffsetMs,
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

    private val libraryStore = LibraryStore(appContext)
    private var equalizer: android.media.audiofx.Equalizer? = null
    private var snapshotTick = 0
    private var nextQueueEntryId = 1L

    private fun newQueueEntryIds(count: Int): List<Long> =
        List(count) { nextQueueEntryId++ }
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
            .setUserAgent("SuiTing/0.7.0 (Android)")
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
        applyEqualizer()
        CarBridge.handler = this
        CarBridge.init(appContext, prefs.easEnabled)
        startTicker()
    }

    // ---------------------------------------------------------------- 队列/控制

    fun playQueue(songs: List<SongInfo>, startIndex: Int) =
        loadQueue(songs, startIndex, 0L, startPlaying = true)

    /**
     * 装载队列（启动恢复用）：startPlaying=false 只预载不播
     * （home_page.dart 安全确认取消/未确认时队列已装载、等用户显式播放）。
     */
    fun loadQueue(
        songs: List<SongInfo>,
        startIndex: Int,
        positionMs: Long,
        startPlaying: Boolean,
    ) {
        if (songs.isEmpty()) return
        songs.forEach { registry[it.hash] = it }
        val items = songs.map { mediaItemOf(it) }
        consecutiveErrors = 0
        lastMetadataKey = null
        val index = startIndex.coerceIn(0, songs.lastIndex)
        player.setMediaItems(items, index, positionMs.coerceAtLeast(0L))
        player.prepare()
        if (startPlaying) {
            player.play()
            ensureServiceStarted()
        }
        _state.update {
            it.copy(
                queue = songs,
                queueEntryIds = newQueueEntryIds(songs.size),
                currentIndex = index, error = null,
                lyricLines = emptyList(), lyricStatus = LyricStatus.Idle,
                lyricError = null,
            )
        }
        saveQueueSnapshot(positionMs)
        onTrackChanged()
    }

    private fun saveQueueSnapshot(positionMs: Long = player.currentPosition) {
        val state = _state.value
        if (state.queue.isNotEmpty()) {
            libraryStore.saveQueue(state.queue, state.currentIndex, positionMs)
        }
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
            val entryIds = state.queueEntryIds.toMutableList()
            val at = insertAt.coerceIn(0, queue.size)
            queue.addAll(at, playable)
            entryIds.addAll(at, newQueueEntryIds(playable.size))
            state.copy(queue = queue, queueEntryIds = entryIds)
        }
        saveQueueSnapshot()
    }

    /**
     * 队列多选批量「下一首」：所选（当前曲不可选）整体移到当前曲之后，
     * 保持所选相对顺序（car_song_list_actions.dart 队列语义 replaceQueue）。
     */
    fun moveQueueToNext(indices: Set<Int>) {
        val state = _state.value
        val current = state.currentIndex
        val selected = indices.filter { it in state.queue.indices && it != current }
            .sorted()
        if (selected.isEmpty() || current !in state.queue.indices) return
        val order = state.queue.indices.toMutableList()
        val moved = selected.map { order[it] }
        order.removeAll(moved.toSet())
        val insertAt = order.indexOf(current) + 1
        order.addAll(insertAt, moved)
        // 用 moveMediaItem 变换 ExoPlayer 队列，不打断当前播放
        val working = state.queue.indices.toMutableList()
        for (pos in order.indices) {
            if (working[pos] != order[pos]) {
                val from = working.indexOf(order[pos])
                player.moveMediaItem(from, pos)
                working.removeAt(from)
                working.add(pos, order[pos])
            }
        }
        _state.update {
            it.copy(
                queue = order.map { idx -> state.queue[idx] },
                queueEntryIds = order.map { idx -> state.queueEntryIds[idx] },
                currentIndex = order.indexOf(current),
            )
        }
        saveQueueSnapshot()
    }

    /** 队列多选批量「移除」：当前曲不可移除（引擎侧再守卫一次）。 */
    fun removeQueueIndices(indices: Set<Int>): Int {
        val state = _state.value
        val removable = indices.filter {
            it in state.queue.indices && it != state.currentIndex
        }.sortedDescending()
        if (removable.isEmpty()) return 0
        removable.forEach { player.removeMediaItem(it) }
        val removedBeforeCurrent = removable.count { it < state.currentIndex }
        _state.update {
            it.copy(
                queue = it.queue.filterIndexed { index, _ -> index !in indices },
                queueEntryIds = it.queueEntryIds.filterIndexed { index, _ ->
                    index !in indices
                },
                currentIndex = it.currentIndex - removedBeforeCurrent,
            )
        }
        saveQueueSnapshot()
        return removable.size
    }

    /**
     * 队列单曲拖拽重排（自查 C 段）：moveMediaItem 同步 ExoPlayer，
     * 不打断当前播放，currentIndex 随移动更新并存快照。
     */
    fun moveQueueItem(from: Int, to: Int) {
        val state = _state.value
        if (from !in state.queue.indices || to !in state.queue.indices) return
        if (from == to) return
        player.moveMediaItem(from, to)
        _state.update {
            it.copy(
                queue = QueueOrder.move(it.queue, from, to),
                queueEntryIds = QueueOrder.move(it.queueEntryIds, from, to),
                currentIndex = QueueOrder.currentIndexAfterMove(
                    it.currentIndex, from, to,
                ),
            )
        }
        saveQueueSnapshot()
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
        player.repeatMode = when (mode) {
            PlayMode.RepeatOne -> Player.REPEAT_MODE_ONE
            // 列表循环/随机：播完列表从头
            PlayMode.RepeatAll, PlayMode.Shuffle ->
                Player.REPEAT_MODE_ALL
            // 顺序播放：播完列表停止
            PlayMode.Sequence -> Player.REPEAT_MODE_OFF
        }
    }

    /**
     * 切音质（手动档）：关闭自动档，清取流缓存，
     * 当前曲按新档位重新取流并保持进度。
     */
    fun setQuality(quality: AudioQuality) {
        if (quality == _state.value.quality && !_state.value.qualityAuto) return
        prefs.quality = quality
        prefs.qualityAuto = false
        urlCache.clear()
        _state.update {
            it.copy(quality = quality, qualityAuto = false, actualQuality = null)
        }
        reloadCurrentForQuality()
    }

    /**
     * 音质自动档（自查 C 段）：开=取流从无损开始逐档降
     * （actualQuality 显示实际命中档）；关=回到手动档。
     */
    fun setQualityAuto(auto: Boolean) {
        if (auto == _state.value.qualityAuto) return
        prefs.qualityAuto = auto
        urlCache.clear()
        _state.update { it.copy(qualityAuto = auto, actualQuality = null) }
        reloadCurrentForQuality()
    }

    private fun reloadCurrentForQuality() {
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

    fun setHudLyrics(enabled: Boolean) {
        prefs.hudLyrics = enabled
        _state.update { it.copy(hudLyrics = enabled) }
        pushEasState()
    }

    fun setLyricOffsetMs(offsetMs: Long) {
        prefs.lyricOffsetMs = offsetMs
        _state.update { it.copy(lyricOffsetMs = prefs.lyricOffsetMs) }
        syncMetadata(force = true)
        pushEasState()
    }

    /** 均衡器开关/曲线（设置页竖滑杆与预设共用，持久化 + 立即应用）。 */
    fun setEqualizer(enabled: Boolean, presetName: String, levels10: List<Int>) {
        prefs.eqEnabled = enabled
        prefs.eqPresetName = presetName
        prefs.eqLevels = levels10
        applyEqualizer()
    }

    /**
     * Android Equalizer 挂 ExoPlayer audioSession：10 段曲线按设备段中心
     * 频率对数插值重采样（PlayerEqualizerLogic 口径），±1200 毫贝尔钳制
     * 且不超设备 bandLevelRange。设备不支持时静默（设置仍持久化）。
     */
    private fun applyEqualizer() {
        runCatching {
            val sessionId = player.audioSessionId
            if (sessionId == 0) return
            val eq = equalizer ?: android.media.audiofx.Equalizer(0, sessionId)
                .also { equalizer = it }
            eq.enabled = prefs.eqEnabled
            if (!prefs.eqEnabled) return
            val range = eq.bandLevelRange
            val centersHz = (0 until eq.numberOfBands.toInt()).map {
                eq.getCenterFreq(it.toShort()) / 1000
            }
            val levels = EqPresets.resample(prefs.eqLevels, centersHz)
            levels.forEachIndexed { band, level ->
                eq.setBandLevel(
                    band.toShort(),
                    level.coerceIn(range[0].toInt(), range[1].toInt()).toShort(),
                )
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // ---------------------------------------------------------------- 取流

    /** 加载线程同步取流：逐档降级，成功缓存 5 分钟。 */
    private fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme != "suiting") return dataSpec
        val hash = uri.lastPathSegment ?: throw IOException("无效曲目地址")
        val song = registry[hash] ?: throw IOException("曲目信息缺失")
        // 云盘曲目走专属取流（player_controller.playback.dart isCloudDrive 分支）
        if (song.isCloudDrive) {
            val cacheKey = "$hash|cloud"
            val cached = urlCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.second < 5 * 60_000L) {
                return dataSpec.buildUpon().setUri(Uri.parse(cached.first)).setKey(null).build()
            }
            val result = runBlocking {
                runCatching { LibraryApi.cloudSongUrl(kgClientRef, song) }
            }
            val playUrl = (result.getOrNull() as? KgApiResult.Success)?.value
            if (playUrl != null && playUrl.urls.isNotEmpty()) {
                val url = playUrl.urls.first()
                urlCache[cacheKey] = url to System.currentTimeMillis()
                return dataSpec.buildUpon().setUri(Uri.parse(url)).setKey(null).build()
            }
            lastResolveError = describeResolveFailure(result.getOrNull(), playUrl)
            throw IOException(lastResolveError)
        }
        var quality: AudioQuality? = qualityStartFor(
            auto = _state.value.qualityAuto,
            manual = _state.value.quality,
        )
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
            "取流失败 错误码 ${result.errorCode}"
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
        _state.update {
            it.copy(
                lyricLines = emptyList(), actualQuality = null,
                lyricStatus = LyricStatus.Loading, lyricError = null,
            )
        }
        libraryStore.recordPlayed(song)
        saveQueueSnapshot()
        applyEqualizer()
        lastMetadataKey = null
        syncMetadata(force = true)
        pushEasState()
        fetchLyric(song)
    }

    /** 歌词页错误态重试：当前曲重新拉取（批5）。 */
    fun retryLyric() {
        val song = _state.value.current ?: return
        _state.update {
            it.copy(lyricStatus = LyricStatus.Loading, lyricError = null)
        }
        fetchLyric(song)
    }

    private fun fetchLyric(song: SongInfo) {
        lyricJobHash = song.hash
        scope.launch(Dispatchers.IO) {
            val result = runCatching { SongApi.fetchLyricText(kgClientRef, song) }
            val lines = result.getOrNull()?.let { LyricParser.parse(it) } ?: emptyList()
            val failure = result.exceptionOrNull()
            launch(Dispatchers.Main) {
                if (lyricJobHash == song.hash && _state.value.current?.hash == song.hash) {
                    _state.update {
                        it.copy(
                            lyricLines = lines,
                            lyricStatus = when {
                                lines.isNotEmpty() -> LyricStatus.Ready
                                failure != null -> LyricStatus.Error
                                else -> LyricStatus.None
                            },
                            lyricError = failure?.message?.takeIf { msg ->
                                msg.isNotBlank()
                            },
                        )
                    }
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
            positionMs = player.currentPosition + _state.value.lyricOffsetMs,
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
            lyricLine = if (_state.value.hudLyrics) {
                LyricParser.lineAt(
                    lines,
                    player.currentPosition + _state.value.lyricOffsetMs,
                )?.takeIf { it.isNotEmpty() }
            } else {
                null
            },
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
                    if (++snapshotTick % 20 == 0) saveQueueSnapshot()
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

/** 音质取流起始档：自动档从无损逐档降，手动档从所选档降（单测覆盖）。 */
internal fun qualityStartFor(auto: Boolean, manual: AudioQuality): AudioQuality =
    if (auto) AudioQuality.Lossless else manual

/** 队列拖拽重排纯逻辑（单测覆盖）。 */
internal object QueueOrder {
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) {
            return list
        }
        val out = list.toMutableList()
        out.add(to, out.removeAt(from))
        return out
    }

    fun currentIndexAfterMove(current: Int, from: Int, to: Int): Int = when {
        current == from -> to
        from < current && to >= current -> current - 1
        from > current && to <= current -> current + 1
        else -> current
    }
}
