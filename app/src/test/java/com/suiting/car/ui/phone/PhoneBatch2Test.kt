// 手机版批2 单测：方形封面等分、搜索态判定、设置搜索匹配、
// 音质副标题真实口径、资料库游客副标题、批4/批5 标注文案。
package com.suiting.car.ui.phone

import com.suiting.car.kugou.api.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneBatch2Test {

    @Test
    fun playlistCoverSquareAtDesignWidth() {
        // 400 设计宽：(400-16*2-12)/2 = 178 方形封面
        assertEquals(178f, phonePlaylistCoverDp(400f), 0.001f)
        // 窄屏等分收缩保持方形，不溢出
        assertEquals(158f, phonePlaylistCoverDp(360f), 0.001f)
        // 宽于设计宽封顶 178，不无限放大
        assertEquals(178f, phonePlaylistCoverDp(599f), 0.001f)
    }

    @Test
    fun searchStatePriority() {
        assertEquals(
            "suggestions",
            phoneSearchState(true, true, true, "夜航"),
        )
        assertEquals(
            "searching",
            phoneSearchState(false, true, true, "夜航"),
        )
        assertEquals(
            "error",
            phoneSearchState(false, false, true, "夜航"),
        )
        assertEquals(
            "results",
            phoneSearchState(false, false, false, "夜航"),
        )
        // 清词回初始态
        assertEquals(
            "initial",
            phoneSearchState(false, false, false, ""),
        )
    }

    @Test
    fun settingsSearchMatches() {
        assertTrue(phoneSettingsMatches("", "音质"))
        assertTrue(phoneSettingsMatches("音质", "播放", "音质"))
        assertTrue(phoneSettingsMatches(" 歌词 ", "歌词设置"))
        assertFalse(phoneSettingsMatches("下载", "播放", "音质"))
    }

    @Test
    fun qualitySubtitleHasNoWifiClaim() {
        val manual = phoneQualitySubtitle(AudioQuality.Lossless, false)
        assertTrue(manual.contains("无损音质"))
        assertFalse(manual.contains("Wi-Fi"))
        val auto = phoneQualitySubtitle(AudioQuality.Standard, true)
        assertTrue(auto.startsWith("自动"))
        assertFalse(auto.contains("Wi-Fi"))
    }

    @Test
    fun libraryTileSubtitleGuestVsLoggedIn() {
        assertEquals(
            "登录后可用",
            phoneLibraryTileSubtitle(true, "128 首"),
        )
        assertEquals(
            "128 首",
            phoneLibraryTileSubtitle(false, "128 首"),
        )
    }

    @Test
    fun batchNoticesNameBatch() {
        assertTrue(batch4Notice("夜航电台").contains("批4"))
        assertTrue(batch5LoginNotice("我喜欢").contains("批5"))
    }
}
