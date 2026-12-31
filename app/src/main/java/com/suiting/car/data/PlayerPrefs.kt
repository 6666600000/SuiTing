// 播放偏好持久化。默认值口径：蓝牙歌词默认开、通知歌词默认关
// （player_controller.lyrics.dart 双开关）、方控默认开（KuPlay easEnabled）、
// 音质默认标准（player_controller.dart audioQuality=standard）。
package com.suiting.car.data

import android.content.Context
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.player.PlayMode

class PlayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("suiting_player", Context.MODE_PRIVATE)

    var quality: AudioQuality
        get() = AudioQuality.fromApiValue(prefs.getString(KEY_QUALITY, null))
        set(value) = prefs.edit().putString(KEY_QUALITY, value.apiValue).apply()

    var bluetoothLyrics: Boolean
        get() = prefs.getBoolean(KEY_BT_LYRICS, true)
        set(value) = prefs.edit().putBoolean(KEY_BT_LYRICS, value).apply()

    var notificationLyrics: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_LYRICS, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_LYRICS, value).apply()

    var easEnabled: Boolean
        get() = prefs.getBoolean(KEY_EAS, true)
        set(value) = prefs.edit().putBoolean(KEY_EAS, value).apply()

    var playMode: PlayMode
        get() = PlayMode.fromName(prefs.getString(KEY_MODE, null))
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    private companion object {
        const val KEY_QUALITY = "quality"
        const val KEY_BT_LYRICS = "bluetooth_lyrics_enabled"
        const val KEY_NOTIF_LYRICS = "notification_lyrics_enabled"
        const val KEY_EAS = "eas_enabled"
        const val KEY_MODE = "play_mode"
    }
}
