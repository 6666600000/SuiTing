// IMusicClient / IMusicPlaybackInfo Binder 实现：方向盘按键入口 + HUD 数据拉取。
// descriptor/transaction code 为 ECARX 接口规格（KuPlay 实车验证口径）。
// 播放状态枚举是媒体中心自己的：PAUSED=0 / PLAYING=1（不是 MediaSession 的 2/3，
// 填错 HUD 恒「正在加载」且方控失效）。
package com.suiting.car.eas

import android.app.PendingIntent
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Parcelable

/** 正在播放快照（Binder 线程读、主线程写，volatile 整体近似一致即可）。 */
internal object EasNowPlaying {
    @Volatile var trackKey: String = ""
    @Volatile var title: String = ""
    @Volatile var artist: String = ""
    @Volatile var album: String = ""
    @Volatile var durationMs: Long = 0L
    @Volatile var positionMs: Long = 0L
    @Volatile var playing: Boolean = false
    @Volatile var artwork: String? = null
    @Volatile var lyric: String? = null
    @Volatile var lyricLine: String? = null
    @Volatile var appIcon: String? = null
    @Volatile var launchIntent: PendingIntent? = null

    /** 切歌必须变、同曲必须稳定（否则卡片每秒重载）。 */
    fun uuid(): String {
        val t = title
        if (t.isEmpty()) return "suiting-empty"
        // trackKey（hash）入 uuid：同名同歌手不同版本也变
        return Integer.toHexString(
            (trackKey + '|' + t + '|' + artist + '|' + album).hashCode(),
        )
    }

    fun artworkUri(): Uri? = artwork?.takeIf { it.isNotEmpty() }
        ?.let { runCatching { Uri.parse(it) }.getOrNull() }
}

internal class MusicClientBinder(
    private val bridge: CarBridge,
) {
    private val clientDescriptor = "ecarx.xsf.mediacenter.IMusicClient"
    private val infoDescriptor = "ecarx.xsf.mediacenter.IMusicPlaybackInfo"

    private val info = InfoBinder()
    private val client = ClientBinder()

    fun asBinder(): IBinder = client
    fun infoBinder(): IBinder = info

    private fun writeUri(reply: Parcel, uri: Uri?) {
        if (uri == null) reply.writeInt(0) else {
            reply.writeInt(1)
            uri.writeToParcel(reply, 1)
        }
    }

    private fun writePendingIntent(reply: Parcel, pi: PendingIntent?) {
        if (pi == null) reply.writeInt(0) else {
            reply.writeInt(1)
            pi.writeToParcel(reply, 1)
        }
    }

    private inner class InfoBinder : Binder() {
        override fun getInterfaceDescriptor(): String = infoDescriptor

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(infoDescriptor)
                return true
            }
            runCatching { data.enforceInterface(infoDescriptor) }
            if (reply == null) return true
            when (code) {
                1, 33 -> { // getLaunchIntent / getPlayerIntent
                    reply.writeNoException()
                    writePendingIntent(reply, EasNowPlaying.launchIntent)
                }
                2 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.title) }
                3 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.artist) }
                4 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.album) }
                5, 6 -> { reply.writeNoException(); reply.writeString("") }
                7 -> { reply.writeNoException(); reply.writeLong(EasNowPlaying.durationMs) }
                8, 19, 31, 32 -> { reply.writeNoException(); reply.writeInt(0) }
                9 -> { reply.writeNoException(); reply.writeInt(CarBridge.SOURCE_ONLINE) }
                10, 13, 15, 17 -> { reply.writeNoException(); reply.writeInt(0) }
                11 -> { // getPlaybackStatus：PAUSED=0 / PLAYING=1
                    reply.writeNoException()
                    reply.writeInt(if (EasNowPlaying.playing) 1 else 0)
                }
                12 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.lyric ?: "") }
                14 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.lyricLine ?: "") }
                16 -> { reply.writeNoException(); writeUri(reply, EasNowPlaying.artworkUri()) }
                18 -> { reply.writeNoException(); reply.writeInt(bridge.loopModeCode()) }
                20, 21, 22, 23, 29 -> { reply.writeNoException(); reply.writeInt(0) }
                28 -> { reply.writeNoException(); reply.writeInt(1) } // 支持循环模式切换
                24 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.uuid()) }
                25 -> { reply.writeNoException(); reply.writeString(CarBridge.APP_NAME) }
                26 -> { reply.writeNoException(); reply.writeString(EasNowPlaying.appIcon ?: "") }
                27 -> { reply.writeNoException(); reply.writeString(bridge.appPkg()) }
                30 -> { reply.writeNoException(); reply.writeString("") }
                else -> {
                    EasLog.log("[nmc] 未知 playback code=$code")
                    return false
                }
            }
            return true
        }
    }

    private inner class ClientBinder : Binder() {
        override fun getInterfaceDescriptor(): String = clientDescriptor

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(clientDescriptor)
                return true
            }
            runCatching { data.enforceInterface(clientDescriptor) }
            if (reply == null) {
                when (code) {
                    1 -> bridge.onControl("play")
                    2 -> bridge.onControl("pause")
                    3 -> bridge.onControl("next")
                    4 -> bridge.onControl("previous")
                }
                return true
            }
            when (code) {
                10 -> { // getMusicPlaybackInfo
                    reply.writeNoException()
                    reply.writeStrongBinder(info)
                }
                11 -> { // getMediaSourceTypeList
                    reply.writeNoException()
                    reply.writeIntArray(intArrayOf(CarBridge.SOURCE_ONLINE))
                }
                12 -> { // getCurrentSourceType
                    reply.writeNoException()
                    reply.writeInt(CarBridge.SOURCE_ONLINE)
                }
                13 -> { // getCurrentProgress
                    reply.writeNoException()
                    reply.writeLong(bridge.currentProgressMs())
                }
                14, 28 -> { // getPlaylist / getContentList：不上行列表
                    reply.writeNoException()
                    reply.writeTypedList(ArrayList<Parcelable>())
                }
                29 -> { // getMultiMediaList
                    runCatching { data.createIntArray() }
                    reply.writeNoException()
                    reply.writeInt(0)
                }
                1 -> { bridge.onControl("play"); reply.writeNoException(); reply.writeInt(1) }
                2 -> { bridge.onControl("pause"); reply.writeNoException(); reply.writeInt(1) }
                3 -> {
                    val handled = bridge.onControl("next")
                    reply.writeNoException(); reply.writeInt(if (handled) 1 else 0)
                }
                4 -> {
                    val handled = bridge.onControl("previous")
                    reply.writeNoException(); reply.writeInt(if (handled) 1 else 0)
                }
                18 -> { bridge.onControl("play"); reply.writeNoException(); reply.writeInt(1) }
                5, 22 -> { // onForward / onMediaForward
                    val handled = bridge.onControl("next")
                    reply.writeNoException(); reply.writeInt(if (handled) 1 else 0)
                }
                6, 23 -> { // onRewind / onMediaRewind
                    val handled = bridge.onControl("previous")
                    reply.writeNoException(); reply.writeInt(if (handled) 1 else 0)
                }
                7 -> { // onLoopModeChange(int)
                    val mode = runCatching { data.readInt() }.getOrDefault(-1)
                    bridge.onLoopModeChange(mode)
                    reply.writeNoException(); reply.writeInt(1)
                }
                30 -> { // ctrlPlayMediaList
                    runCatching { data.readInt() }
                    bridge.onControl("play")
                    reply.writeNoException(); reply.writeInt(1)
                }
                31 -> { // ctrlPauseMediaList
                    runCatching { data.readInt() }
                    bridge.onControl("pause")
                    reply.writeNoException(); reply.writeInt(1)
                }
                8 -> { // onSourceSelected：用户切回本音源，完整恢复+起播
                    val type = runCatching { data.readInt() }.getOrDefault(-1)
                    bridge.onUserSelectSource(type)
                    reply.writeNoException(); reply.writeInt(1)
                }
                17 -> { // onSourceChanged
                    runCatching { data.readInt(); data.readString() }
                    reply.writeNoException(); reply.writeInt(1)
                }
                25 -> { // onMediaCenterFocusChanged(String)
                    val who = runCatching { data.readString() }.getOrNull()
                    bridge.onMediaFocus(who)
                    reply.writeNoException()
                }
                26 -> { // onExit：不真退出，退出就没有音源了
                    reply.writeNoException(); reply.writeInt(0)
                }
                24, 33 -> { // onMediaQualityChange / operationType
                    runCatching { data.readInt() }
                    reply.writeNoException(); reply.writeInt(1)
                }
                27 -> {
                    runCatching { data.readInt(); data.readInt(); data.readString() }
                    reply.writeNoException(); reply.writeInt(1)
                }
                21 -> {
                    runCatching { data.readInt(); data.readString() }
                    reply.writeNoException(); reply.writeInt(1)
                }
                15, 16, 9, 19, 20 -> { // collect/download/旧式媒体对象：未声明能力
                    reply.writeNoException(); reply.writeInt(0)
                }
                32 -> {
                    runCatching { data.readInt(); data.readInt() }
                    reply.writeNoException(); reply.writeInt(-1)
                }
                34 -> {
                    runCatching { data.readInt(); data.readString(); data.readInt() }
                    reply.writeNoException()
                }
                else -> {
                    EasLog.log("[nmc] 未知 transaction code=$code")
                    return false
                }
            }
            return true
        }
    }
}
