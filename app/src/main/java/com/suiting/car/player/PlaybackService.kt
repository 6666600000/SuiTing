// MediaSessionService：通知/蓝牙/系统媒体卡片入口。引擎单例在 PlayerHub，
// Activity 与 Service 共用同一 ExoPlayer/MediaSession（系统冷启服务时也能自建）。
// 通知标题优先 displayTitle（蓝牙歌词占用 title 时通知仍显示歌名，OneMusic 同款）。
package com.suiting.car.player

import android.content.Context
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.data.SessionStore
import com.suiting.car.kugou.KgClient
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

object PlayerHub {
    @Volatile
    var engine: PlayerEngine? = null
        private set

    /** 幂等创建引擎（会话从 SessionStore 恢复，刷新落盘回写）。 */
    @Synchronized
    fun getOrCreate(context: Context): PlayerEngine {
        engine?.let { return it }
        val appContext = context.applicationContext
        // 批E 离线感知初始化（错误文案判定，幂等）
        com.suiting.car.data.NetworkStatus.init(appContext)
        val store = SessionStore(appContext)
        val session = store.load()
        val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        val kg = KgClient(http, session) { store.save(session) }
        val created = PlayerEngine(appContext, kg, PlayerPrefs(appContext))
        engine = created
        return created
    }

    /** 扫码登录成功后同步会话到引擎（同一 KgSession 实例时无需）。 */
    fun kgClient(context: Context): KgClient = getOrCreate(context).kgClient()
}

/** 引擎持有的 KgClient（登录网关共用同一会话，t1 刷新链统一）。 */
fun PlayerEngine.kgClient(): KgClient = kgClientRef

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            object : DefaultMediaNotificationProvider(
                this,
                { NOTIFICATION_ID },
                DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID,
                DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID,
            ) {
                override fun getNotificationContentTitle(
                    mediaMetadata: MediaMetadata,
                ): CharSequence? = mediaMetadata.displayTitle ?: mediaMetadata.title
            },
        )
        val engine = PlayerHub.getOrCreate(this)
        addSession(engine.session)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession =
        PlayerHub.getOrCreate(this).session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val player = PlayerHub.engine?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        PlayerHub.engine?.session?.let { removeSession(it) }
        super.onDestroy()
    }

    private companion object {
        const val NOTIFICATION_ID = 1001
    }
}
