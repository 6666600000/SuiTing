// 播放与设置偏好持久化。默认值口径对原版：
// 蓝牙歌词默认开、通知歌词默认关（player_controller.lyrics.dart 双开关）、
// HUD 歌词默认开、方控默认开（KuPlay easEnabled）、音质默认标准
// （player_controller.dart audioQuality=standard）；启动自动播放默认关、
// 安全确认默认开、播放常亮默认开（player_controller.dart）；缓存上限默认
// 512MB（play_cache_controller.dart，0=不限）；主题种子 #0F6FD8+Fidelity+
// SPEC_2021（合同 v14 规格05）、深浅跟随系统、动态取色默认关；
// 歌词字号 70–150%、全局偏移 ±20s。
package com.suiting.car.data

import android.content.Context
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.player.PlayMode

class PlayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("suiting_player", Context.MODE_PRIVATE)

    var quality: AudioQuality
        get() = AudioQuality.fromApiValue(prefs.getString(KEY_QUALITY, null))
        set(value) = prefs.edit().putString(KEY_QUALITY, value.apiValue).apply()

    /** 音质自动档（自查 C 段）：开=从无损逐档降，关=手动档。默认关（原版默认标准）。 */
    var qualityAuto: Boolean
        get() = prefs.getBoolean(KEY_QUALITY_AUTO, false)
        set(value) = prefs.edit().putBoolean(KEY_QUALITY_AUTO, value).apply()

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

    var hudLyrics: Boolean
        get() = prefs.getBoolean(KEY_HUD_LYRICS, true)
        set(value) = prefs.edit().putBoolean(KEY_HUD_LYRICS, value).apply()

    /** -1 跟随系统 / 0 浅色 / 1 深色。 */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME_MODE, -1)
        set(value) = prefs.edit().putInt(KEY_THEME_MODE, value).apply()

    var dynamicColor: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
        set(value) = prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()

    /** 种子色 ARGB（默认合同种子 #0F6FD8）。 */
    var seedColorArgb: Long
        get() = prefs.getLong(KEY_SEED_COLOR, 0xFF0F6FD8L)
        set(value) = prefs.edit().putLong(KEY_SEED_COLOR, value).apply()

    /** 配色风格 PaletteStyle 名（默认 Fidelity 保真）。 */
    var paletteStyle: String
        get() = prefs.getString(KEY_PALETTE_STYLE, null) ?: "Fidelity"
        set(value) = prefs.edit().putString(KEY_PALETTE_STYLE, value).apply()

    /** 对比度三档 0 标准 / 1 中 / 2 高（N19，规格05）。 */
    var contrastLevel: Int
        get() = prefs.getInt(KEY_CONTRAST_LEVEL, 0).coerceIn(0, 2)
        set(value) = prefs.edit()
            .putInt(KEY_CONTRAST_LEVEL, value.coerceIn(0, 2)).apply()

    /** 色彩规范 SPEC_2021 / SPEC_2025（Fidelity/Content 仅 2021，UI 过滤）。 */
    var colorSpec: String
        get() = prefs.getString(KEY_COLOR_SPEC, null) ?: "SPEC_2021"
        set(value) = prefs.edit().putString(KEY_COLOR_SPEC, value).apply()

    var autoPlayOnStartup: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PLAY, value).apply()

    var startupAutoPlayConfirm: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_CONFIRM, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PLAY_CONFIRM, value).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN, true)
        set(value) = prefs.edit().putBoolean(KEY_KEEP_SCREEN, value).apply()

    /** 歌词字号比例 0.7–1.5（经典歌词 70–150%）。 */
    var lyricFontScale: Float
        get() = prefs.getFloat(KEY_LYRIC_FONT_SCALE, 1.0f).coerceIn(0.7f, 1.5f)
        set(value) = prefs.edit()
            .putFloat(KEY_LYRIC_FONT_SCALE, value.coerceIn(0.7f, 1.5f)).apply()

    /** 全局歌词偏移毫秒 ±20000（正=歌词提前显示）。 */
    var lyricOffsetMs: Long
        get() = prefs.getLong(KEY_LYRIC_OFFSET, 0L).coerceIn(-20_000L, 20_000L)
        set(value) = prefs.edit()
            .putLong(KEY_LYRIC_OFFSET, value.coerceIn(-20_000L, 20_000L)).apply()

    var lyricTranslation: Boolean
        get() = prefs.getBoolean(KEY_LYRIC_TRANSLATION, true)
        set(value) = prefs.edit().putBoolean(KEY_LYRIC_TRANSLATION, value).apply()

    var eqEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ENABLED, false) // 默认关（用户要求），已有存档不覆盖
        set(value) = prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()

    var eqPresetName: String
        get() = prefs.getString(KEY_EQ_PRESET, null) ?: "平直"
        set(value) = prefs.edit().putString(KEY_EQ_PRESET, value).apply()

    /** 10 段毫贝尔（31Hz–16kHz，audio_effect_presets.dart 口径，±1200 钳制）。 */
    var eqLevels: List<Int>
        get() {
            val raw = prefs.getString(KEY_EQ_LEVELS, null) ?: return List(10) { 0 }
            val parsed = raw.split(",").mapNotNull { it.trim().toIntOrNull() }
            return if (parsed.size == 10) {
                parsed.map { it.coerceIn(-1200, 1200) }
            } else {
                List(10) { 0 }
            }
        }
        set(value) = prefs.edit().putString(
            KEY_EQ_LEVELS,
            value.take(10).joinToString(",") { it.coerceIn(-1200, 1200).toString() },
        ).apply()

    /**
     * EQ 自定义快照（「保存为自定义」存、点自定义 chip 应用）；
     * 与 eqLevels（当前曲线，滑杆即时持久化）分开，保存才有真动作。
     * null=从未保存。
     */
    var eqCustomLevels: List<Int>?
        get() {
            val raw = prefs.getString(KEY_EQ_CUSTOM_LEVELS, null)
                ?: return null
            val parsed = raw.split(",").mapNotNull { it.trim().toIntOrNull() }
            return if (parsed.size == 10) {
                parsed.map { it.coerceIn(-1200, 1200) }
            } else {
                null
            }
        }
        set(value) = prefs.edit().putString(
            KEY_EQ_CUSTOM_LEVELS,
            value?.take(10)?.joinToString(",") {
                it.coerceIn(-1200, 1200).toString()
            },
        ).apply()

    var syncPlaylists: Boolean
        get() = prefs.getBoolean(KEY_SYNC_PLAYLISTS, true)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_PLAYLISTS, value).apply()

    /** 账号昵称/头像缓存（登录成功与资料库刷新时写，登出清）。 */
    var accountNickname: String?
        get() = prefs.getString(KEY_ACCOUNT_NICKNAME, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT_NICKNAME, value).apply()

    var accountAvatarUrl: String?
        get() = prefs.getString(KEY_ACCOUNT_AVATAR, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT_AVATAR, value).apply()

    private companion object {
        const val KEY_QUALITY = "quality"
        const val KEY_QUALITY_AUTO = "quality_auto"
        const val KEY_BT_LYRICS = "bluetooth_lyrics_enabled"
        const val KEY_NOTIF_LYRICS = "notification_lyrics_enabled"
        const val KEY_EAS = "eas_enabled"
        const val KEY_MODE = "play_mode"
        const val KEY_HUD_LYRICS = "hud_lyrics_enabled"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_SEED_COLOR = "seed_color_argb"
        const val KEY_PALETTE_STYLE = "palette_style"
        const val KEY_COLOR_SPEC = "color_spec"
        const val KEY_CONTRAST_LEVEL = "contrast_level"
        const val KEY_AUTO_PLAY = "settings.auto_play_on_startup"
        const val KEY_AUTO_PLAY_CONFIRM = "settings.startup_auto_play_confirm"
        const val KEY_KEEP_SCREEN = "settings.keep_screen_on"
        const val KEY_LYRIC_FONT_SCALE = "lyric_font_scale"
        const val KEY_LYRIC_OFFSET = "lyric_offset_ms"
        const val KEY_LYRIC_TRANSLATION = "lyric_translation"
        const val KEY_EQ_ENABLED = "eq_enabled"
        const val KEY_EQ_PRESET = "eq_preset_name"
        const val KEY_EQ_LEVELS = "eq_levels_millibel"
        const val KEY_EQ_CUSTOM_LEVELS = "eq_custom_levels_millibel"
        const val KEY_SYNC_PLAYLISTS = "sync_playlists"
        const val KEY_ACCOUNT_NICKNAME = "account_nickname"
        const val KEY_ACCOUNT_AVATAR = "account_avatar_url"
    }
}
