// IMediaCenterSvc AIDL Proxy（手拼 Parcel）。descriptor/transaction code 为
// ECARX 跨进程接口规格（KuPlay 实车验证口径），只保留随听用到的入口：
// 注册/注销/抢焦点/状态上行/进度歌词/焦点查询/恢复监听。
package com.suiting.car.eas

import android.os.IBinder
import android.os.Parcel

internal class MediaCenterSvc(private val remote: IBinder) {
    companion object {
        const val DESCRIPTOR = "ecarx.xsf.mediacenter.IMediaCenterSvc"
        const val STATE_DESCRIPTOR = "ecarx.xsf.mediacenter.staterecover.IStateRecoverApiSvc"

        private const val T_UNREGISTER = 4
        private const val T_REQUEST_PLAY = 5
        private const val T_UPDATE_MUSIC_PLAYBACK_STATE = 6
        private const val T_UPDATE_MEDIA_SOURCE_TYPE_LIST = 7
        private const val T_UPDATE_CURRENT_SOURCE_TYPE = 8
        private const val T_UPDATE_CURRENT_PROGRESS = 10
        private const val T_UPDATE_CURRENT_LYRIC = 14
        private const val T_REGISTER_IN_MUSIC = 19
        private const val T_GET_STATE_BINDER = 31
        private const val T_QUERY_CURRENT_FOCUS_CLIENT = 42
        private const val S_SET_RECOVERY_CALLBACK = 5
    }

    fun alive(): Boolean = remote.isBinderAlive

    private fun <T> transact(
        code: Int,
        filler: ((Parcel) -> Unit)?,
        reader: ((Parcel) -> T)?,
    ): T? {
        if (!alive()) return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DESCRIPTOR)
            filler?.invoke(data)
            if (!remote.transact(code, data, reply, 0)) return null
            reply.readException()
            reader?.invoke(reply)
        } catch (t: Throwable) {
            EasLog.log("[mcsvc] transact code=$code 失败: $t")
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    /** registerInMusic(pkg, IMusicClient) → token（19）：方控派键归属入口。 */
    fun registerInMusic(pkg: String, client: IBinder): IBinder? {
        if (pkg.isEmpty()) return null
        return transact(
            T_REGISTER_IN_MUSIC,
            { d -> d.writeString(pkg); d.writeStrongBinder(client) },
            { r -> r.readStrongBinder() },
        )
    }

    fun unregister(token: IBinder): Boolean? = transact(
        T_UNREGISTER,
        { d -> d.writeStrongBinder(token) },
        { r -> r.readInt() != 0 },
    )

    /** requestPlay(token)（5）：抢媒体焦点，只在真实开播时调用。 */
    fun requestPlay(token: IBinder): Boolean? = transact(
        T_REQUEST_PLAY,
        { d -> d.writeStrongBinder(token) },
        { r -> r.readInt() != 0 },
    )

    fun queryCurrentFocusClient(token: IBinder): String? = transact(
        T_QUERY_CURRENT_FOCUS_CLIENT,
        { d -> d.writeStrongBinder(token) },
        { r -> r.readString() },
    )

    fun updateCurrentSourceType(token: IBinder, type: Int) {
        transact<Unit>(T_UPDATE_CURRENT_SOURCE_TYPE, { d ->
            d.writeStrongBinder(token); d.writeInt(type)
        }, null)
    }

    fun updateMediaSourceTypeList(token: IBinder, types: IntArray) {
        transact<Unit>(T_UPDATE_MEDIA_SOURCE_TYPE_LIST, { d ->
            d.writeStrongBinder(token); d.writeIntArray(types)
        }, null)
    }

    /** updateMusicPlaybackState(token, IMusicPlaybackInfo)（6）：服务端回调 getter 拉数据。 */
    fun updateMusicPlaybackState(token: IBinder, info: IBinder): Boolean? = transact(
        T_UPDATE_MUSIC_PLAYBACK_STATE,
        { d -> d.writeStrongBinder(token); d.writeStrongBinder(info) },
        { r -> r.readInt() != 0 },
    )

    fun updateCurrentProgress(token: IBinder, positionMs: Long) {
        transact<Unit>(T_UPDATE_CURRENT_PROGRESS, { d ->
            d.writeStrongBinder(token); d.writeLong(positionMs)
        }, null)
    }

    fun updateCurrentLyric(token: IBinder, lyric: String) {
        transact<Unit>(T_UPDATE_CURRENT_LYRIC, { d ->
            d.writeStrongBinder(token); d.writeString(lyric)
        }, null)
    }

    /** setMusicRecoveryCallback（stateBinder 31 → code 5）：车机恢复上次音源时补推。 */
    fun setRecoveryCallback(token: IBinder, listener: IBinder): Boolean? {
        val state = transact(T_GET_STATE_BINDER, null) { r -> r.readStrongBinder() }
            ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(STATE_DESCRIPTOR)
            data.writeStrongBinder(token)
            data.writeStrongBinder(listener)
            if (!state.transact(S_SET_RECOVERY_CALLBACK, data, reply, 0)) return null
            reply.readException()
            reply.readInt() != 0
        } catch (t: Throwable) {
            EasLog.log("[mcsvc] setRecoveryCallback 失败: $t")
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
