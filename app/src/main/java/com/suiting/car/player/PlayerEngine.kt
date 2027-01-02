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

/** EQ 应用结果：提示按真实结果报，不乐观报已开。 */
enum class EqApplyResult { Applied, PendingSession, Failed }

/**
 * 队列来源（批D 低3 最小状态）：播放页头「播放自歌单/来源名」
 * 用；kindLabel 如「播放自歌单/播放自专辑/播放自排行榜」，
 * name 为来源名。未知来源（恢复快照/未接线入口）为 null，
 * 页头诚实回「正在播放/专辑名」，不编造来源。
 */
data class QueueSource(
    val kindLabel: String,
    val name: String,
)

data class PlayerUiState(
    val queue: List<SongInfo> = emptyList(),
    /** 与 queue 平行的队列实例唯一标识（同曲重复入队也各异，列表 key 稳定不含 index）。 */
    val queueEntryIds: List<Long> = emptyList(),
    val currentIndex: Int = -1,
    /** 引擎真实邻位（随机预抽/列表循环绕回/单曲手动移动），-1=无。 */
    val previousIndex: Int = -1,
    val nextIndex: Int = -1,
    /** 播放意向（playWhenReady 且未播完）：buffering 不当暂停。 */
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
    /** 队列来源（批D 低3），null=未知。 */
    val queueSource: QueueSource? = null,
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

    /** 取流失败回报带 hash 身份，预加载串歌不污染当前曲文案。 */
    @Volatile
    private var lastResolveError: Pair<String, String>? = null

    /** hash -> 实际命中音质（预加载先于切歌 resolve 时切歌后恢复标签）。 */
    private val resolvedQualityByHash =
        ConcurrentHashMap<String, AudioQuality>()

    private val libraryStore = LibraryStore(appContext)
    private var equalizer: android.media.audiofx.Equalizer? = null
    private var snapshotTick = 0
    private var nextQueueEntryId = 1L

    private fun newQueueEntryIds(count: Int): List<Long> =
        List(count) { nextQueueEntryId++ }
    private var consecutiveErrors = 0
    private var playingSinceMs = 0L
    /** A4：累计真播放时长，buffering 只暂停计时不清零。 */
    private var accumulatedPlayingMs = 0L
    private var lastHandledEntryId: Long? = null
    private var lastMetadataKey: String? = null
    private var lyricJobHash: String? = null
    private var lyricJob: kotlinx.coroutines.Job? = null
    private var equalizerSessionId: Int = 0
    /** 模式历史（C-M15）：退出随机回进入前模式，不丢列表循环。 */
    private var modeBeforeShuffle: PlayMode = PlayMode.Sequence
    /** 同 hash 取流互斥（C-M11）：预加载与播放并发不重复逐档请求。 */
    private val resolveLocks = ConcurrentHashMap<String, Any>()

    val player: ExoPlayer
    val session: MediaSession

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // buffering 时 isPlaying=false 但意向仍在：只在真开播/真暂停
            // （playWhenReady=false）通知 EAS，buffering 不闪暂停。
            // 熔断不清零：短暂起播再报错不得无限跳（持续播放由 ticker 清）。
            if (isPlaying) {
                if (playingSinceMs == 0L) {
                    playingSinceMs = System.currentTimeMillis()
                }
                CarBridge.notifyPlayStarted()
            } else {
                if (playingSinceMs > 0L) {
                    accumulatedPlayingMs +=
                        System.currentTimeMillis() - playingSinceMs
                    playingSinceMs = 0L
                }
                if (!player.playWhenReady) CarBridge.notifyPaused()
            }
            refreshPlayIntent()
            syncMetadata(force = true)
            pushEasState()
        }

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            reason: Int,
        ) {
            refreshPlayIntent()
            if (!playWhenReady) CarBridge.notifyPaused()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
            }
            refreshPlayIntent()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // A6：切歌同帧重置进度/时长，不显旧值帧
            _state.update {
                it.copy(
                    currentIndex = player.currentMediaItemIndex,
                    positionMs = 0L,
                    durationMs = (_state.value.queue
                        .getOrNull(player.currentMediaItemIndex)
                        ?.duration ?: 0) * 1000L,
                )
            }
            refreshNeighborIndices()
            // 与 loadQueue 手动一路去双份：同 entryId 只处理一次
            onTrackChanged()
        }

        override fun onPlayerError(error: PlaybackException) {
            val failedHash = player.currentMediaItem?.mediaId
            val message = lastResolveError
                ?.takeIf { it.first == failedHash }?.second
                ?: "播放失败：${error.errorCodeName}"
            if (lastResolveError?.first == failedHash) lastResolveError = null
            // 报错失效该曲取流缓存，跳回/重试不拿死链
            if (failedHash != null) evictUrlCache(failedHash)
            playingSinceMs = 0L
            // A4：暂停态报错不计熔断
            if (player.playWhenReady) consecutiveErrors++
            val skip = errorSkipDecision(
                playWhenReady = player.playWhenReady,
                consecutiveErrors = consecutiveErrors,
                queueSize = player.mediaItemCount,
                hasNext = player.hasNextMediaItem(),
            )
            if (skip) {
                _state.update { it.copy(error = "$message，已跳下一首") }
                player.seekToNextMediaItem()
                player.prepare()
                // 保留 playWhenReady 意向，不无条件抢播
                if (player.playWhenReady) {
                    player.play()
                    ensureServiceStarted()
                }
            } else {
                player.pause()
                _state.update { it.copy(error = message, isPlaying = false) }
                CarBridge.notifyPaused()
            }
        }
    }

    /** isPlaying=播放意向：playWhenReady 且未播完（buffering 仍为播放态）。 */
    private fun refreshPlayIntent() {
        val intent = player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED &&
            player.mediaItemCount > 0
        if (_state.value.isPlaying != intent) {
            _state.update { it.copy(isPlaying = intent) }
        }
    }

    private fun refreshNeighborIndices() {
        val state = _state.value
        val (prev, next) = neighborIndices(
            mode = state.mode,
            currentIndex = player.currentMediaItemIndex,
            queueSize = state.queue.size,
            playerPrevious = player.previousMediaItemIndex,
            playerNext = player.nextMediaItemIndex,
        )
        if (state.previousIndex != prev || state.nextIndex != next) {
            _state.update { it.copy(previousIndex = prev, nextIndex = next) }
        }
    }

    private fun evictUrlCache(hash: String) {
        urlCache.keys.removeAll { it.startsWith("$hash|") }
        resolvedQualityByHash.remove(hash)
    }

    /** 注册表/取流缓存上限（C-M10）：超限清非当前队列条目。 */
    private fun pruneRegistry() {
        if (registry.size <= 2000 && urlCache.size <= 500) return
        val keep = _state.value.queue.map { it.hash }.toSet()
        registry.keys.removeAll { it !in keep }
        urlCache.keys.removeAll { key ->
            key.substringBefore('|') !in keep
        }
        resolvedQualityByHash.keys.removeAll { it !in keep }
    }

    /** 登录态变化清取流缓存（C-M12）：旧账号 VIP 链不串新账号。 */
    fun clearResolveCaches() {
        urlCache.clear()
        resolvedQualityByHash.clear()
        lastResolveError = null
        _state.update { it.copy(actualQuality = null) }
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

    fun playQueue(
        songs: List<SongInfo>,
        startIndex: Int,
        source: QueueSource? = null,
    ) = loadQueue(
        songs, startIndex, 0L,
        startPlaying = true, source = source,
    )

    /**
     * 装载队列（启动恢复用）：startPlaying=false 只预载不播
     * （home_page.dart 安全确认取消/未确认时队列已装载、等用户显式播放）。
     */
    fun loadQueue(
        songs: List<SongInfo>,
        startIndex: Int,
        positionMs: Long,
        startPlaying: Boolean,
        source: QueueSource? = null,
    ) {
        // C-M10：空 hash 曲目不可取流，装队即滤（同 playNext 口径），
        // 起始下标按过滤后位置重映射，不指向错曲
        val playable = songs.filter { it.hash.isNotEmpty() }
        if (playable.isEmpty()) return
        val startSong = songs.getOrNull(startIndex)
        val remappedStart = playable.indexOfFirst {
            it === startSong || (startSong != null &&
                it.hash == startSong.hash && it.id == startSong.id)
        }.takeIf { it >= 0 } ?: 0
        playable.forEach { registry[it.hash] = it }
        pruneRegistry()
        val items = playable.map { mediaItemOf(it) }
        consecutiveErrors = 0
        playingSinceMs = 0L
        lastMetadataKey = null
        val index = remappedStart.coerceIn(0, playable.lastIndex)
        val entryIds = newQueueEntryIds(playable.size)
        // 状态先行+进度/时长重置：transition 回调读到新队列，
        // 不显旧曲进度（ticker 纠正前 ≤250ms 错位消除）
        _state.update {
            it.copy(
                queue = playable,
                queueEntryIds = entryIds,
                currentIndex = index, error = null,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = playable[index].duration * 1000,
                actualQuality = resolvedQualityByHash[playable[index].hash],
                isPlaying = startPlaying,
                isBuffering = false,
                lyricLines = emptyList(), lyricStatus = LyricStatus.Idle,
                lyricError = null,
                queueSource = source,
            )
        }
        player.setMediaItems(items, index, positionMs.coerceAtLeast(0L))
        player.prepare()
        if (startPlaying) {
            player.play()
            ensureServiceStarted()
        } else {
            player.pause()
        }
        refreshNeighborIndices()
        // 手动一路处理；随后 PLAYLIST_CHANGED 回调同 entryId 去重跳过
        onTrackChanged(snapshotPositionMs = positionMs.coerceAtLeast(0L))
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
    /** 返回实际加入数（过滤空 hash 后），提示按此报，不按选中数假报。 */
    fun playNext(songs: List<SongInfo>): Int {
        val playable = songs.filter { it.hash.isNotEmpty() }
        if (playable.isEmpty()) return 0
        if (player.mediaItemCount == 0) {
            playQueue(playable, 0)
            return playable.size
        }
        playable.forEach { registry[it.hash] = it }
        pruneRegistry()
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
        refreshNeighborIndices()
        saveQueueSnapshot()
        return playable.size
    }

    /**
     * 队列多选批量「下一首」：所选（当前曲不可选）整体移到当前曲之后，
     * 保持所选相对顺序（car_song_list_actions.dart 队列语义 replaceQueue）。
     */
    /** 返回实际移动数（当前曲/越界已剔除），提示按此报。 */
    fun moveQueueToNext(indices: Set<Int>): Int {
        val state = _state.value
        val current = state.currentIndex
        val selected = indices.filter { it in state.queue.indices && it != current }
            .sorted()
        if (selected.isEmpty() || current !in state.queue.indices) return 0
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
        refreshNeighborIndices()
        saveQueueSnapshot()
        return selected.size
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
        // 状态过滤用 removable（已剔当前曲）而非原始 indices，
        // 否则当前曲被状态删、player 还在播，队列脱节
        val removableSet = removable.toSet()
        _state.update {
            it.copy(
                queue = QueueOrder.removeIndices(it.queue, removableSet),
                queueEntryIds = QueueOrder.removeIndices(
                    it.queueEntryIds, removableSet,
                ),
                currentIndex = it.currentIndex - removedBeforeCurrent,
            )
        }
        refreshNeighborIndices()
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
        refreshNeighborIndices()
        saveQueueSnapshot()
    }

    /**
     * 清空队列与恢复态（手机继续播放弹窗「不用了」，
     * 批5）：停播、清 MediaItem、状态回无队列、删队列快照
     * （下次冷启不再恢复/弹窗）。车机无此入口，行为不变。
     */
    fun clearQueue() {
        player.stop()
        player.clearMediaItems()
        consecutiveErrors = 0
        playingSinceMs = 0L
        lastMetadataKey = null
        _state.update {
            it.copy(
                queue = emptyList(),
                queueEntryIds = emptyList(),
                currentIndex = -1,
                previousIndex = -1,
                nextIndex = -1,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                actualQuality = null,
                lyricLines = emptyList(),
                lyricStatus = LyricStatus.Idle,
                lyricError = null,
                error = null,
                queueSource = null,
            )
        }
        libraryStore.saveQueue(emptyList(), -1, 0L)
        // 批E 中10：清 MediaSession 残留——停前台服务撤通知/媒体卡
        // （session 对象保留复用，下次开播 ensureServiceStarted 重挂），
        // EAS 快照清旧曲标题/歌词。批D QueueSource 已清来源不回退。
        runCatching {
            appContext.stopService(
                Intent(appContext, PlaybackService::class.java),
            )
        }
        CarBridge.clearNowPlaying()
    }

    fun togglePlay() {
        if (player.mediaItemCount == 0) return
        // 以 playWhenReady 判意向：buffering 中按暂停真能停
        if (player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED
        ) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0)
            }
            consecutiveErrors = 0
            player.play()
            ensureServiceStarted()
        }
        refreshPlayIntent()
    }

    fun play() {
        if (player.mediaItemCount == 0) return
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
        ensureServiceStarted()
        refreshPlayIntent()
    }

    fun pause() {
        player.pause()
        refreshPlayIntent()
        // C-M13：暂停即存快照，冷启恢复到暂停点
        saveQueueSnapshot()
    }

    fun next(): Boolean {
        if (!player.hasNextMediaItem()) return false
        consecutiveErrors = 0 // A4 手动干预清熔断
        // C-M06：切歌保留播放意向，暂停态切歌不强制开播
        val wasPlaying = player.playWhenReady
        player.seekToNextMediaItem()
        if (wasPlaying) {
            player.play()
            ensureServiceStarted()
        }
        refreshPlayIntent()
        return true
    }

    fun previous(): Boolean {
        if (player.currentPosition > 3000L) {
            player.seekTo(0)
            _state.update { it.copy(positionMs = 0L) }
            return true
        }
        return previousTrack()
    }

    /** 封面滑动上一首专用：强制真换曲，不走 >3s 回开头（封面已轮转）。 */
    fun previousTrack(): Boolean {
        if (!player.hasPreviousMediaItem()) return false
        consecutiveErrors = 0 // A4 手动干预清熔断
        val wasPlaying = player.playWhenReady
        player.seekToPreviousMediaItem()
        if (wasPlaying) {
            player.play()
            ensureServiceStarted()
        }
        refreshPlayIntent()
        return true
    }

    fun seekTo(positionMs: Long) {
        if (player.mediaItemCount == 0) return
        // C-M07：钳到时长前 500ms，拖末端不触发自动下一首
        val duration = player.duration
            .takeIf { it != C.TIME_UNSET && it > 0 }
            ?: _state.value.durationMs
        val target = seekTargetClamp(positionMs, duration)
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
        saveQueueSnapshot(target)
        syncMetadata(force = true)
        pushEasState()
    }

    fun playAt(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        consecutiveErrors = 0 // A4 手动干预清熔断
        player.seekTo(index, 0L)
        player.play()
        ensureServiceStarted()
        refreshPlayIntent() // A6
    }

    fun cycleMode() = setMode(_state.value.mode.next())

    /** 随机钮（C-M15）：进入记前模式，退出恢复不回顺序丢循环。 */
    fun toggleShuffle() {
        val current = _state.value.mode
        if (current == PlayMode.Shuffle) {
            setMode(modeBeforeShuffle)
        } else {
            modeBeforeShuffle = current
            setMode(PlayMode.Shuffle)
        }
    }

    /** 循环钮（C-M15）：顺序→列表→单曲→顺序；随机态进列表循环
     * 并记随机为前模式，单曲后恢复随机不丢。 */
    fun toggleRepeat() {
        when (_state.value.mode) {
            PlayMode.Sequence -> setMode(PlayMode.RepeatAll)
            PlayMode.RepeatAll -> setMode(PlayMode.RepeatOne)
            PlayMode.RepeatOne -> setMode(
                if (modeBeforeShuffle == PlayMode.Shuffle) {
                    PlayMode.Shuffle
                } else {
                    PlayMode.Sequence
                },
            )
            PlayMode.Shuffle -> {
                modeBeforeShuffle = PlayMode.Shuffle
                setMode(PlayMode.RepeatAll)
            }
        }
    }

    fun setMode(mode: PlayMode) {
        prefs.playMode = mode
        applyMode(mode)
        _state.update { it.copy(mode = mode) }
        refreshNeighborIndices()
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
            val wasPlaying = player.playWhenReady
            player.setMediaItems(
                _state.value.queue.map { mediaItemOf(it) },
                index,
                position,
            )
            player.prepare()
            if (wasPlaying) player.play()
            lastMetadataKey = null
            // 整队重装 transition 同 entryId 去重，不双记/双拉歌词；
            // 元数据/EAS 在此显式刷新
            refreshNeighborIndices()
            syncMetadata(force = true)
            pushEasState()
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

    /**
     * 均衡器开关/曲线（设置页竖滑杆与预设共用，持久化 + 立即应用）。
     * 返回应用结果供提示如实报：Applied 已生效 / PendingSession
     * 尚无音频会话、播放开始后生效 / Failed 设备不支持。
     */
    fun setEqualizer(
        enabled: Boolean,
        presetName: String,
        levels10: List<Int>,
    ): EqApplyResult {
        prefs.eqEnabled = enabled
        prefs.eqPresetName = presetName
        prefs.eqLevels = levels10
        return applyEqualizer()
    }

    /**
     * Android Equalizer 挂 ExoPlayer audioSession：10 段曲线按设备段中心
     * 频率对数插值重采样（PlayerEqualizerLogic 口径），±1200 毫贝尔钳制
     * 且不超设备 bandLevelRange。设备不支持时静默（设置仍持久化）。
     */
    private fun applyEqualizer(): EqApplyResult {
        return runCatching {
            val sessionId = player.audioSessionId
            if (sessionId == 0) {
                return@runCatching if (prefs.eqEnabled) {
                    EqApplyResult.PendingSession
                } else {
                    EqApplyResult.Applied
                }
            }
            // C-M16：session 变化旧 Equalizer 绑死旧会话，释放重建
            if (equalizer != null && equalizerSessionId != sessionId) {
                runCatching { equalizer?.release() }
                equalizer = null
            }
            val eq = equalizer ?: android.media.audiofx.Equalizer(0, sessionId)
                .also {
                    equalizer = it
                    equalizerSessionId = sessionId
                }
            eq.enabled = prefs.eqEnabled
            if (!prefs.eqEnabled) return@runCatching EqApplyResult.Applied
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
            EqApplyResult.Applied
        }.getOrElse { EqApplyResult.Failed }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // ---------------------------------------------------------------- 取流

    /** 加载线程同步取流：逐档降级，成功缓存 5 分钟。 */
    private fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        // C-M11：同 hash 并发 resolve 串行，后到者命中 5 分钟缓存
        val hash = dataSpec.uri.lastPathSegment
        if (dataSpec.uri.scheme != "suiting" || hash == null) {
            return resolveDataSpecLocked(dataSpec)
        }
        val lock = resolveLocks.computeIfAbsent(hash) { Any() }
        return synchronized(lock) { resolveDataSpecLocked(dataSpec) }
    }

    private fun resolveDataSpecLocked(dataSpec: DataSpec): DataSpec {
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
                onResolvedQuality(hash, null)
                return dataSpec.buildUpon().setUri(Uri.parse(url)).setKey(null).build()
            }
            val failure = describeResolveFailure(result.getOrNull(), playUrl)
            lastResolveError = hash to failure
            throw IOException(failure)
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
                onResolvedQuality(hash, quality)
                return dataSpec.buildUpon().setUri(Uri.parse(cached.first)).setKey(null).build()
            }
            val result = runBlocking {
                runCatching { SongApi.getPlayUrl(kgClientRef, song, quality) }
            }
            val playUrl = (result.getOrNull() as? KgApiResult.Success)?.value
            if (playUrl != null && playUrl.urls.isNotEmpty()) {
                val url = playUrl.urls.first()
                urlCache[cacheKey] = url to System.currentTimeMillis()
                onResolvedQuality(hash, quality)
                return dataSpec.buildUpon().setUri(Uri.parse(url)).setKey(null).build()
            }
            lastFailure = describeResolveFailure(result.getOrNull(), playUrl)
            quality = quality.nextLower()
        }
        val failure = lastFailure ?: "取流失败"
        lastResolveError = hash to failure
        throw IOException(failure)
    }

    private fun describeResolveFailure(
        result: KgApiResult<com.suiting.car.kugou.PlayUrlData>?,
        playUrl: com.suiting.car.kugou.PlayUrlData?,
    ): String = when {
        playUrl?.requiresVip == true -> "该歌曲需要 VIP"
        playUrl?.requiresAlbumPurchase == true -> "该歌曲需要购买专辑"
        result is KgApiResult.Failure && result.errorCode != null ->
            "取流失败 错误码 ${result.errorCode}"
        // 批E 离线感知：无错误码时区分无网络/服务端
        else -> com.suiting.car.data.loadFailureText("取流")
    }

    /**
     * 取流回报带 hash：预加载邻位 resolve 不写当前曲标签；
     * 成功清同 hash 旧失败文案。quality=null（云盘无档位口径）
     * 只清当前曲标签不串档。
     */
    private fun onResolvedQuality(hash: String, quality: AudioQuality?) {
        if (lastResolveError?.first == hash) lastResolveError = null
        if (quality != null) {
            resolvedQualityByHash[hash] = quality
        } else {
            resolvedQualityByHash.remove(hash)
        }
        if (_state.value.current?.hash == hash &&
            _state.value.actualQuality != quality
        ) {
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

    /**
     * 切歌副作用单路：loadQueue 手动与 transition 回调同 entryId
     * 只跑一次（双份 recordPlayed/歌词拉取/EAS 推送消除）；
     * 单曲循环同 entry 回转不重拉歌词。snapshotPositionMs 供
     * loadQueue 恢复进度不被 prepare 前 currentPosition 覆盖。
     */
    private fun onTrackChanged(snapshotPositionMs: Long? = null) {
        val state = _state.value
        val song = state.current ?: run {
            val index = player.currentMediaItemIndex
            _state.update { it.copy(currentIndex = index) }
            refreshNeighborIndices()
            _state.value.current
        } ?: return
        val entryId = _state.value.queueEntryIds
            .getOrNull(_state.value.currentIndex)
        if (entryId != null && entryId == lastHandledEntryId) return
        lastHandledEntryId = entryId
        _state.update {
            it.copy(
                lyricLines = emptyList(),
                actualQuality = resolvedQualityByHash[song.hash],
                lyricStatus = LyricStatus.Loading, lyricError = null,
            )
        }
        // C-M13：预载/暂停装队不记最近播放，真开播才记
        if (player.playWhenReady) libraryStore.recordPlayed(song)
        if (snapshotPositionMs != null) {
            saveQueueSnapshot(snapshotPositionMs)
        } else {
            saveQueueSnapshot()
        }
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
        // C-M08：新拉取取消旧 Job，不堆积不重复拉
        lyricJob?.cancel()
        lyricJob = scope.launch(Dispatchers.IO) {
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
        val index = player.currentMediaItemIndex
        if (index !in 0 until player.mediaItemCount) return
        // C-M09：曲与索引同源（都取 player 索引），暂停脱节不串元数据
        val song = _state.value.queue.getOrNull(index)
            ?: _state.value.current ?: return
        val composed = LyricMetadataMatrix.compose(
            songTitle = song.name,
            singer = song.singer,
            lines = _state.value.lyricLines,
            positionMs = player.currentPosition + _state.value.lyricOffsetMs,
            // A3：蓝牙标题用播放意向，buffering 不翻回歌名
            playing = _state.value.isPlaying,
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
            trackKey = song.hash,
            title = song.name,
            artist = song.singer,
            album = song.albumName,
            artwork = song.cover().takeIf { it.isNotEmpty() },
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                ?: song.duration * 1000,
            positionMs = player.currentPosition,
            playing = _state.value.isPlaying,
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
                val intent = player.playWhenReady &&
                    player.playbackState != Player.STATE_ENDED
                // 持续真播放满 10s 才清熔断：短暂起播再报错不重置
                val playedMs = accumulatedPlayingMs +
                    if (playingSinceMs > 0L) {
                        System.currentTimeMillis() - playingSinceMs
                    } else {
                        0L
                    }
                if (player.isPlaying && playedMs >= 10_000L) {
                    consecutiveErrors = 0
                    accumulatedPlayingMs = 0L
                    playingSinceMs = System.currentTimeMillis()
                }
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition,
                        durationMs = duration,
                        isPlaying = intent,
                        isBuffering = player.playbackState ==
                            Player.STATE_BUFFERING,
                        currentIndex = player.currentMediaItemIndex,
                    )
                }
                refreshNeighborIndices()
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

/** seek 目标钳制（单测覆盖）：不超时长前 500ms，拖末端不跳歌。 */
internal fun seekTargetClamp(positionMs: Long, durationMs: Long): Long {
    val target = positionMs.coerceAtLeast(0L)
    if (durationMs <= 0L) return target
    return target.coerceAtMost((durationMs - 500L).coerceAtLeast(0L))
}

/** 音质取流起始档：自动档从无损逐档降，手动档从所选档降（单测覆盖）。 */
internal fun qualityStartFor(auto: Boolean, manual: AudioQuality): AudioQuality =
    if (auto) AudioQuality.Lossless else manual

/**
 * 真实邻位（单测覆盖）：随机用 player 预抽序（与落位一致）；
 * 列表循环首尾绕回（单曲绕回自身）；顺序/单曲循环手动
 * Previous/Next 按 Media3 语义移动到相邻曲、首尾无邻位。
 */
internal fun neighborIndices(
    mode: PlayMode,
    currentIndex: Int,
    queueSize: Int,
    playerPrevious: Int,
    playerNext: Int,
): Pair<Int, Int> {
    // A5：单曲队列无邻位（RepeatAll 绕回自身会让封面守卫轮转
    // 出空白槽位）；自动循环播放不依赖邻位预览
    if (queueSize <= 1 || currentIndex !in 0 until queueSize) {
        return -1 to -1
    }
    return when (mode) {
        PlayMode.Shuffle -> playerPrevious to playerNext
        PlayMode.RepeatAll ->
            ((currentIndex - 1 + queueSize) % queueSize) to
                ((currentIndex + 1) % queueSize)
        PlayMode.Sequence, PlayMode.RepeatOne -> {
            val prev = if (currentIndex > 0) currentIndex - 1 else -1
            val next = if (currentIndex < queueSize - 1) {
                currentIndex + 1
            } else {
                -1
            }
            prev to next
        }
    }
}

/**
 * 错误跳歌决策（单测覆盖）：暂停/预载报错不抢播不跳；
 * 连续失败达队列规模熔断（随机/列表循环 hasNext 恒真也不无限跳）。
 */
internal fun errorSkipDecision(
    playWhenReady: Boolean,
    consecutiveErrors: Int,
    queueSize: Int,
    hasNext: Boolean,
): Boolean = playWhenReady && hasNext && queueSize > 1 &&
    consecutiveErrors < queueSize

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

    fun <T> removeIndices(list: List<T>, indices: Set<Int>): List<T> =
        list.filterIndexed { index, _ -> index !in indices }

    fun currentIndexAfterMove(current: Int, from: Int, to: Int): Int = when {
        current == from -> to
        from < current && to >= current -> current - 1
        from > current && to <= current -> current + 1
        else -> current
    }
}
