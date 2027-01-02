// 手机版自查修复批D 单测：轮播几何（H1）、标题档（中4）、
// 来源文案判定（低3）、Hero 路由判定（实机新增）、
// 歌词 stepper（中5）、问候副题真口径（附录）。
package com.suiting.car.ui.phone

import com.suiting.car.player.QueueSource
import com.suiting.car.ui.Contract
import com.suiting.car.ui.RouteKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAuditBatchDTest {

    // H1：400 设计宽内容368（已扣边距16×2）→主卡316/露邻40
    @Test
    fun carouselGeometry400() {
        val content = 400f - Contract.PHONE_PAGE_MARGIN_DP * 2
        assertEquals(368f, content, 0.001f)
        assertEquals(316f, phoneCarouselCardWidthDp(content), 0.001f)
        assertEquals(40f, phoneCarouselPeekDp(content), 0.001f)
    }

    // H1：窄屏收缩不溢出，宽屏封顶316
    @Test
    fun carouselGeometryNarrowAndWide() {
        assertEquals(268f, phoneCarouselCardWidthDp(320f), 0.001f)
        assertEquals(40f, phoneCarouselPeekDp(320f), 0.001f)
        assertEquals(316f, phoneCarouselCardWidthDp(560f), 0.001f)
        assertEquals(0f, phoneCarouselCardWidthDp(40f), 0.001f)
    }

    // 中4：二级标题统一20，节标题19
    @Test
    fun titleTiers() {
        assertEquals(20, phonePageTitleFontSp())
        assertEquals(20, Contract.PHONE_SECONDARY_TITLE_SP)
        assertEquals(19, Contract.PHONE_SECTION_TITLE_SP)
    }

    // 批D 拍板数值合同锁
    @Test
    fun batchDContractValues() {
        assertEquals(57, Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP)
        assertEquals(48, Contract.PHONE_SETTINGS_SEARCH_HEIGHT_DP)
        assertEquals(336, Contract.PHONE_DIALOG_WIDTH_DP)
        assertEquals(44, Contract.PHONE_DIALOG_BUTTON_HEIGHT_DP)
        assertEquals(196, Contract.PHONE_QR_CARD_DP)
        assertEquals(648, Contract.PHONE_QUEUE_SHEET_HEIGHT_DP)
        assertEquals(232, Contract.PHONE_MENU_WIDTH_DP)
        assertEquals(30, Contract.PHONE_RANK_NUMBER_WIDTH_DP)
        assertEquals(13, Contract.PHONE_SONG_ROW_SUBTITLE_SP)
        assertEquals(64, Contract.PHONE_SONG_ROW_MIN_HEIGHT_DP)
        assertEquals(54, Contract.PHONE_LIBRARY_AVATAR_DP)
        assertEquals(100, Contract.PHONE_LIBRARY_TILE_MIN_HEIGHT_DP)
        assertEquals(250, Contract.PHONE_ARTIST_HERO_HEIGHT_DP)
        assertEquals(52, Contract.PHONE_CAROUSEL_PLAY_BUTTON_DP)
        assertEquals(15, Contract.PHONE_MINI_TITLE_SP)
        // 胶囊A：边距/高/封面/进度不变，圆角32
        assertEquals(12, Contract.PHONE_MINI_MARGIN_DP)
        assertEquals(64, Contract.PHONE_MINI_HEIGHT_DP)
        assertEquals(48, Contract.PHONE_MINI_COVER_DP)
        assertEquals(3, Contract.PHONE_MINI_PROGRESS_DP)
        assertEquals(32, Contract.SHAPE_EXTRA_LARGE_INCREASED_DP)
    }

    // 低3：有来源「播放自歌单/来源名」
    @Test
    fun playerHeaderWithSource() {
        val (kicker, title) = phonePlayerHeaderTexts(
            QueueSource("播放自歌单", "华语精选"),
            albumName = "叶惠美",
            singer = "周杰伦",
        )
        assertEquals("播放自歌单", kicker)
        assertEquals("华语精选", title)
    }

    // 低3：来源不明诚实回正在播放/专辑名，专辑空退歌手
    @Test
    fun playerHeaderUnknownSource() {
        assertEquals(
            "正在播放" to "叶惠美",
            phonePlayerHeaderTexts(null, "叶惠美", "周杰伦"),
        )
        assertEquals(
            "正在播放" to "周杰伦",
            phonePlayerHeaderTexts(null, "", "周杰伦"),
        )
        assertEquals(
            "正在播放" to "叶惠美",
            phonePlayerHeaderTexts(
                QueueSource("播放自歌单", "  "),
                "叶惠美",
                "周杰伦",
            ),
        )
    }

    // 低3：来源构造 kicker 口径与空名拒绝
    @Test
    fun queueSourceBuilder() {
        assertEquals(
            QueueSource("播放自专辑", "叶惠美"),
            phoneQueueSource("专辑", "叶惠美"),
        )
        assertEquals(
            QueueSource("播放自排行榜", "飙升榜"),
            phoneQueueSource("排行榜", "飙升榜"),
        )
        assertNull(phoneQueueSource("歌单", "  "))
    }

    // 实机新增：Hero 路由 edge-to-edge，其余不
    @Test
    fun heroEdgeToEdgeRoutes() {
        assertTrue(phoneRouteHeroEdgeToEdge(RouteKind.Playlist))
        assertTrue(phoneRouteHeroEdgeToEdge(RouteKind.Artist))
        assertTrue(phoneRouteHeroEdgeToEdge(RouteKind.Album))
        assertTrue(phoneRouteHeroEdgeToEdge(RouteKind.Rank))
        assertFalse(phoneRouteHeroEdgeToEdge(RouteKind.RankList))
        assertFalse(phoneRouteHeroEdgeToEdge(RouteKind.Cloud))
        assertFalse(phoneRouteHeroEdgeToEdge(RouteKind.Account))
        assertFalse(phoneRouteHeroEdgeToEdge(null))
    }

    // 中5：歌词字号/偏移 stepper 钳位
    @Test
    fun lyricSteppers() {
        assertEquals(1.05f, phoneLyricFontScaleStep(1.0f, 1), 0.001f)
        assertEquals(0.7f, phoneLyricFontScaleStep(0.7f, -1), 0.001f)
        assertEquals(1.5f, phoneLyricFontScaleStep(1.5f, 1), 0.001f)
        assertEquals(0.5f, phoneLyricOffsetStep(0f, 1), 0.001f)
        assertEquals(-20f, phoneLyricOffsetStep(-20f, -1), 0.001f)
        assertEquals(20f, phoneLyricOffsetStep(20f, 1), 0.001f)
    }

    // 附录：问候副题真口径
    @Test
    fun greetingSubtitle() {
        assertEquals(
            "上次听到《晴天》· 继续播放",
            phoneGreetingSubtitle("晴天"),
        )
        assertEquals("今天想听点什么", phoneGreetingSubtitle(null))
        assertEquals("今天想听点什么", phoneGreetingSubtitle(""))
    }
}
