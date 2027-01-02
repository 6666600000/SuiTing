// EAS 媒体中心编排（S-28）。机制学 KuPlay CarMediaCenterBridge（用户自有
// 实车验证实现），按随听直连播放引擎独立编写：
// - 后台连 EAS → registerInMusic + updateZoneId(0) + registerEx + 音源类型
//   + 恢复回调；失败 5/15/45s 退避三轮，非 ECARX 休眠。
// - requestPlay 只在真实开播时抢焦点（打开 App 不抢 QQ/蓝牙方控）；
//   暂停后补焦（暂停后车机停派键），带外源焦点守卫。
// - next/previous 外源焦点 8s 窗口内拒绝（切走后媒体中心仍误派）。
// - 状态/进度 1s ticker 上行；整篇歌词 hash 门控 + 10s 兜底。
package com.suiting.car.eas

import android.app.PendingIntent
import android.content.Context
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import java.util.concurrent.Executors

/** 播放引擎回调（主线程执行）。 */
interface EasControlHandler {
    fun onEasPlay()
    fun onEasPause()
    fun onEasNext(): Boolean
    fun onEasPrevious(): Boolean
    fun onEasLoopModeChange(code: Int)
    fun easLoopModeCode(): Int
}

object CarBridge {
    /** AbstractMusicPlaybackInfo.SOURCE_TYPE_ONLINE。 */
    const val SOURCE_ONLINE = 6
    const val APP_NAME = "随听"

    @Volatile
    private var appCtx: Context? = null

    @Volatile
    var handler: EasControlHandler? = null

    @Volatile
    private var token: IBinder? = null

    @Volatile
    private var svc: MediaCenterSvc? = null

    @Volatile
    private var clientBinder: MusicClientBinder? = null

    @Volatile
    private var ready = false

    @Volatile
    var enabled: Boolean = true
        private set

    private var initStarted = false
    private val main = Handler(Looper.getMainLooper())

    /**
     * EAS 同步 transact/connectAndWait 全部走单线程后台：
     * register/pushState/ticker 不冻主线程（svc 活、transport
     * 断竞态下 connectAndWait 最长等 3s×2）。
     */
    private val io = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "suiting-eas-io").apply { isDaemon = true }
    }
    @Volatile private var pendingRequestPlayAt = 0L
    /** A8：pending 带 10s 过期，迟到不抢焦点。 */
    private fun markPendingRequestPlay() {
        pendingRequestPlayAt = SystemClock.elapsedRealtime()
    }
    private fun consumePendingRequestPlay(): Boolean {
        val at = pendingRequestPlayAt
        pendingRequestPlayAt = 0L
        return at > 0L &&
            SystemClock.elapsedRealtime() - at <= 10_000L
    }
    private fun clearPendingRequestPlay() {
        pendingRequestPlayAt = 0L
    }

    private fun registerAsync() {
        io.execute { register() }
    }

    @Volatile private var tickerRunning = false
    @Volatile private var registerRetryAttempt = 0
    @Volatile private var registerRetryRunnable: Runnable? = null
    @Volatile private var refreshingSvc = false
    @Volatile private var lastReRegisterAt = 0L
    @Volatile private var lastForeignFocusAt = 0L
    @Volatile private var expectFocusCallback = false
    @Volatile private var lastFocusWho: String? = null

    @Volatile private var posAnchorMs = 0L
    @Volatile private var posAnchorTs = 0L
    @Volatile private var currentLyricHash: Long? = null
    @Volatile private var lastPushedLyricHash: Long? = null
    @Volatile private var lastLyricPushAt = 0L
    @Volatile private var forceLyricNextPush = false

    fun appPkg(): String = appCtx?.packageName ?: "com.suiting.car"
    fun isReady(): Boolean = ready
    fun loopModeCode(): Int = handler?.easLoopModeCode() ?: 0

    fun init(context: Context, enabled: Boolean) {
        if (appCtx == null) {
            appCtx = context.applicationContext
            prepareLauncher()
        }
        this.enabled = enabled
        if (initStarted) {
            if (enabled && !ready) refreshSvcAsync("init", force = true)
            return
        }
        initStarted = true
        if (!enabled) return
        EasLog.log("初始化：连接媒体中心服务")
        Thread({
            val binder = EasTransport.mediaCenterBinder(appCtx)
            if (binder == null) {
                EasLog.log("[nfull] 拿不到 IMediaCenterSvc，退避重试")
                main.post { scheduleRegisterRetry("init") }
                return@Thread
            }
            svc = MediaCenterSvc(binder)
            registerAsync()
        }, "suiting-mediacenter-init").start()
    }

    fun setEnabled(value: Boolean) {
        if (enabled == value && (value == ready || !value)) {
            enabled = value
            return
        }
        enabled = value
        if (!value) {
            shutdown()
        } else if (!ready && usable()) {
            registerRetryAttempt = 0
            registerAsync()
        } else if (!usable()) {
            registerRetryAttempt = 0
            refreshSvcAsync("setEnabled", force = true)
        }
    }

    private fun shutdown() {
        clearPendingRequestPlay() // A8
        cancelRegisterRetry()
        stopTicker()
        val tok = token
        ready = false
        token = null
        if (tok != null && usable()) {
            val service = svc
            io.execute { runCatching { service?.unregister(tok) } }
        }
    }

    private fun prepareLauncher() {
        val ctx = appCtx ?: return
        runCatching {
            val li = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
            val launch = li?.let {
                PendingIntent.getActivity(
                    ctx, 0, it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            EasNowPlaying.update {
                it.copy(
                    launchIntent = launch,
                    appIcon = "android.resource://" +
                        "${ctx.packageName}/" +
                        "${ctx.applicationInfo.icon}",
                )
            }
        }
    }

    private fun usable(): Boolean = svc?.alive() == true

    private fun scheduleRegisterRetry(reason: String) {
        if (!enabled || ready || registerRetryRunnable != null) return
        val delays = longArrayOf(5_000L, 15_000L, 45_000L)
        if (registerRetryAttempt >= delays.size) {
            EasLog.log("[nfull] 注册重试三轮仍失败，休眠等开播触发")
            return
        }
        val delay = delays[registerRetryAttempt++]
        val runnable = Runnable {
            registerRetryRunnable = null
            if (!enabled || ready) return@Runnable
            if (usable()) registerAsync() else refreshSvcAsync("retry", force = true)
        }
        registerRetryRunnable = runnable
        main.postDelayed(runnable, delay)
    }

    private fun cancelRegisterRetry() {
        registerRetryRunnable?.let { main.removeCallbacks(it) }
        registerRetryRunnable = null
        registerRetryAttempt = 0
    }

    private fun refreshSvcAsync(reason: String, force: Boolean = false) {
        if (refreshingSvc || (!force && !EasTransport.everConnected)) return
        refreshingSvc = true
        Thread({
            val binder = EasTransport.mediaCenterBinder(appCtx)
            refreshingSvc = false
            if (binder == null) {
                main.post { scheduleRegisterRetry(reason) }
                return@Thread
            }
            svc = MediaCenterSvc(binder)
            registerAsync()
        }, "suiting-mediacenter-refresh").start()
    }

    @Synchronized
    private fun register() {
        if (!enabled) return
        if (ready || !usable()) {
            if (!ready && initStarted) refreshSvcAsync("register", force = true)
            return
        }
        val s = svc ?: return
        runCatching {
            if (clientBinder == null) clientBinder = MusicClientBinder(this)
            val tok = s.registerInMusic(appPkg(), clientBinder!!.asBinder())
            if (tok == null) {
                EasLog.log("[nfull] registerInMusic token 为空，退避重试")
                main.post { scheduleRegisterRetry("register-rejected") }
                return
            }
            token = tok
            expectFocusCallback = true
            val zone = EasTransport.asyncBinderCall(
                appCtx, "mediacenter", "MediaCenterAPI", "updateZoneId",
                "0".toByteArray(), tok,
            )
            val ex = EasTransport.asyncBinderCall(
                appCtx, "mediacenter", "MediaCenterAPI", "registerEx",
                appPkg().toByteArray(), ExCallbackBinder,
            )
            check(zone && ex) { "updateZoneId/registerEx 失败 zone=$zone ex=$ex" }
            s.updateCurrentSourceType(tok, SOURCE_ONLINE)
            s.updateMediaSourceTypeList(tok, intArrayOf(SOURCE_ONLINE))
            s.setRecoveryCallback(tok, RecoveryListenerBinder)
            ready = true
            cancelRegisterRetry()
            // A8：注册途中关方控，完成后复查立即注销
            if (!enabled) {
                ready = false
                token = null
                clearPendingRequestPlay()
                runCatching { s.unregister(tok) }
                return
            }
            if (consumePendingRequestPlay()) {
                runCatching { s.requestPlay(tok) }
            }
            startTicker()
            pushState(forceLyric = true)
            longArrayOf(800L, 2500L).forEach { delay ->
                main.postDelayed({
                    if (ready && token != null) pushState(forceLyric = true)
                }, delay)
            }
            EasLog.log("[nfull] 注册成功")
        }.onFailure {
            clearPendingRequestPlay() // A8 失败清 pending
            val tok = token
            ready = false
            token = null
            expectFocusCallback = false
            if (tok != null) runCatching { s.unregister(tok) }
            EasLog.log("[nfull] register 失败已回滚: $it")
            main.post { scheduleRegisterRetry("register-failed") }
        }
    }

    private fun reRegisterAsync(reason: String) {
        io.execute { reRegister(reason) }
    }

    @Synchronized
    private fun reRegister(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastReRegisterAt < 800L) return
        lastReRegisterAt = now
        EasLog.log("[注册] $reason -> 重新注册")
        ready = false
        token = null
        register()
    }

    private fun recoverRegistration(reason: String) {
        if (!usable()) {
            refreshSvcAsync("recoverRegistration")
            return
        }
        markPendingRequestPlay()
        reRegisterAsync(reason)
        startTicker()
        longArrayOf(600L, 1600L, 3200L, 6000L).forEach { delay ->
            main.postDelayed({
                if (ready && token != null) pushState(forceLyric = true)
            }, delay)
        }
    }

    fun onUserSelectSource(sourceType: Int) {
        main.post {
            recoverRegistration("用户选择本音源 type=$sourceType")
            handler?.onEasPlay()
        }
    }

    /** 媒体中心下发控制（Binder 线程）：外源焦点窗口内拒绝一切
     * 控制（C-M14/N6：play/pause 同守，不只 next/previous）。 */
    fun onControl(action: String): Boolean {
        if (!enabled) return false
        if (foreignFocusRecently()) {
            EasLog.log("[nmc][拦截] 焦点已切给别的音源，忽略 $action")
            return false
        }
        val h = handler ?: return false
        // 引擎命令须主线程（ExoPlayer 线程约束）。
        main.post {
            when (action) {
                "play" -> h.onEasPlay()
                "pause" -> h.onEasPause()
                "next" -> h.onEasNext()
                "previous" -> h.onEasPrevious()
            }
        }
        return true
    }

    fun onLoopModeChange(code: Int) {
        if (!enabled || foreignFocusRecently()) return
        main.post { handler?.onEasLoopModeChange(code) }
    }

    private fun foreignFocusRecently(): Boolean =
        lastForeignFocusAt > 0L && SystemClock.elapsedRealtime() - lastForeignFocusAt < 8000L

    fun onMediaFocus(who: String?) {
        lastFocusWho = who
        if (who == null || who != appPkg()) {
            lastForeignFocusAt = SystemClock.elapsedRealtime()
            if (!EasNowPlaying.snapshot.playing) stopTicker()
            return
        }
        startTicker()
        if (expectFocusCallback) expectFocusCallback = false
    }

    private fun focusIsSelf(): Boolean {
        if (!ready || token == null) return true
        val who = runCatching { svc?.queryCurrentFocusClient(token!!) }.getOrNull()
        return who.isNullOrEmpty() || who == appPkg()
    }

    /** 引擎状态上行入口（主线程）：更新快照 + 推状态。 */
    fun updateNowPlaying(
        trackKey: String,
        title: String,
        artist: String,
        album: String,
        artwork: String?,
        durationMs: Long,
        positionMs: Long,
        playing: Boolean,
        lyric: String?,
        lyricLine: String?,
    ) {
        val songChanged = easSongChanged(
            EasNowPlaying.snapshot.trackKey, trackKey,
            EasNowPlaying.snapshot.title, title,
            EasNowPlaying.snapshot.artist, artist,
        )
        val wasPlaying = EasNowPlaying.snapshot.playing
        if (songChanged || (!wasPlaying && playing)) forceLyricNextPush = true
        // 无歌词传 null 必须清旧歌词，不得残留上首整篇重推
        currentLyricHash = lyric?.let {
            (it.hashCode().toLong() shl 32) or it.length.toLong()
        }
        // C-M14：整表一次替换，Binder 不读撕裂快照
        EasNowPlaying.update {
            it.copy(
                trackKey = trackKey,
                title = title,
                artist = artist,
                album = album,
                artwork = artwork,
                durationMs = durationMs,
                playing = playing,
                lyric = lyric,
                lyricLine = lyricLine,
                positionMs = positionMs,
            )
        }
        posAnchorMs = positionMs
        posAnchorTs = SystemClock.elapsedRealtime()
        if (playing) startTicker()
        pushState()
    }

    /**
     * 清空当前曲快照（批E 中10 clearQueue）：EAS/HUD 不再残留旧曲
     * 标题/歌词，停进度 ticker 并推一次空状态给媒体中心。
     */
    fun clearNowPlaying() {
        clearPendingRequestPlay()
        currentLyricHash = null
        lastPushedLyricHash = null
        forceLyricNextPush = false
        EasNowPlaying.update { EasSnapshot() }
        stopTicker()
        pushState(forceLyric = true)
    }

    /** 真实开播：补注册 + requestPlay 抢方控焦点（后台执行）。 */
    fun notifyPlayStarted() {
        if (!enabled) return
        if (!usable()) {
            if (registerRetryRunnable == null) registerRetryAttempt = 0
            refreshSvcAsync("onPlayStarted", force = true)
            return
        }
        if (!ready || token == null) {
            ready = false
            token = null
            markPendingRequestPlay()
            registerAsync()
            startTicker()
            return
        }
        val tok = token ?: return
        io.execute { runCatching { svc?.requestPlay(tok) } }
        startTicker()
        pushState(forceLyric = true)
    }

    /** 暂停：推状态 + 补焦（暂停后车机停派键），后台执行。 */
    fun notifyPaused() {
        clearPendingRequestPlay() // A8 暂停清 pending
        if (!enabled || !ready || token == null) return
        io.execute {
            doPushState()
            if (!foreignFocusRecently() && focusIsSelf()) {
                token?.let { tok ->
                    runCatching { svc?.requestPlay(tok) }
                }
            }
        }
    }

    fun pushState(forceLyric: Boolean = false) {
        io.execute { doPushState(forceLyric) }
    }

    @Synchronized
    private fun doPushState(forceLyric: Boolean = false) {
        if (!enabled || !ready || !usable() || token == null) return
        val tok = token ?: return
        runCatching {
            svc?.updateMusicPlaybackState(tok, clientBinder!!.infoBinder())
            svc?.updateCurrentProgress(tok, currentProgressMs())
            val lyric = EasNowPlaying.snapshot.lyric
            if (!lyric.isNullOrEmpty()) {
                val now = SystemClock.elapsedRealtime()
                val hash = currentLyricHash
                val shouldPush = forceLyric || forceLyricNextPush ||
                    hash == null || hash != lastPushedLyricHash ||
                    now - lastLyricPushAt >= 10_000L
                if (shouldPush) {
                    svc?.updateCurrentLyric(tok, lyric)
                    lastPushedLyricHash = hash
                    lastLyricPushAt = now
                    forceLyricNextPush = false
                }
            } else {
                // 旧歌词已清：向媒体中心推空串清残留（只推一次/强制时）
                if (forceLyric || forceLyricNextPush ||
                    lastPushedLyricHash != null
                ) {
                    svc?.updateCurrentLyric(tok, "")
                }
                lastPushedLyricHash = null
                forceLyricNextPush = false
            }
        }.onFailure { EasLog.log("[push] 失败: $it") }
    }

    fun currentProgressMs(): Long {
        var pos = posAnchorMs
        if (EasNowPlaying.snapshot.playing) {
            pos += SystemClock.elapsedRealtime() - posAnchorTs
        }
        val duration = EasNowPlaying.snapshot.durationMs
        if (duration > 0 && pos > duration) pos = duration
        EasNowPlaying.update { it.copy(positionMs = pos) }
        return pos
    }

    // A1：ticker 独立锁，主线程不进 register 共用监视器
    private val tickerLock = Any()
    private fun startTicker() {
        synchronized(tickerLock) {
            if (tickerRunning || !enabled) return
            tickerRunning = true
        }
        val runnable = object : Runnable {
            override fun run() {
                if (!tickerRunning) return
                runCatching {
                    val focusWho = lastFocusWho
                    if (!EasNowPlaying.snapshot.playing && !focusWho.isNullOrEmpty() &&
                        focusWho != appPkg()
                    ) {
                        stopTicker()
                        return
                    }
                    if (ready && token != null) {
                        val tok = token!!
                        val progress = currentProgressMs()
                        io.execute {
                            runCatching {
                                svc?.updateCurrentProgress(tok, progress)
                            }
                        }
                    }
                }
                if (tickerRunning) main.postDelayed(this, 1000L)
            }
        }
        main.postDelayed(runnable, 1000L)
    }

    private fun stopTicker() {
        synchronized(tickerLock) { tickerRunning = false }
    }

    private object ExCallbackBinder : Binder() {
        private const val EX_DESCRIPTOR = "com.ecarx.eas.xsf.mediacenter.IExCallback"

        override fun getInterfaceDescriptor(): String = EX_DESCRIPTOR

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(EX_DESCRIPTOR)
                return true
            }
            runCatching { data.enforceInterface(EX_DESCRIPTOR) }
            if (reply == null) return true
            reply.writeNoException()
            if (code == 1) reply.writeString(null) else reply.writeInt(0)
            return true
        }
    }

    private object RecoveryListenerBinder : Binder() {
        private const val LISTENER_DESCRIPTOR =
            "ecarx.xsf.mediacenter.staterecover.IMusicRecoveryListener"

        override fun getInterfaceDescriptor(): String = LISTENER_DESCRIPTOR

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(LISTENER_DESCRIPTOR)
                return true
            }
            runCatching { data.enforceInterface(LISTENER_DESCRIPTOR) }
            if (code == 2) main.post { pushState(forceLyric = true) }
            reply?.writeNoException()
            return true
        }
    }
}

/** EAS 切歌身份（单测覆盖）：trackKey 优先，同名同歌手换版本也算切歌。 */
internal fun easSongChanged(
    previousKey: String,
    newKey: String,
    previousTitle: String,
    newTitle: String,
    previousArtist: String,
    newArtist: String,
): Boolean = if (newKey.isNotEmpty() || previousKey.isNotEmpty()) {
    previousKey != newKey
} else {
    previousTitle != newTitle || previousArtist != newArtist
}
