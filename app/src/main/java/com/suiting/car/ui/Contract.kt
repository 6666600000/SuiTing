package com.suiting.car.ui

/**
 * 设计合同常量。数值唯一出处：docs/contract.json
 * （源头 music-md3ex-car-design-v14.html 规格节）。
 * 常量名与 contract.json constants 完全一致，scripts/check_contract.py 机器校验，
 * 改数值必须先改合同再改这里，否则 CI 红。
 *
 * 画布：1280×720 固定逻辑画布等比缩放 letterbox，手机与车机同画面，
 * 不做 WindowSizeClass 重排、无底栏、无迷你条，Manifest 不锁方向。
 *
 * 已登记偏差（用户 2026-12-30 保留，见 contract.json deviations）：
 * 1. 三柱均衡器动画（eq-bar now-playing animation）；
 * 2. 竖向 EQ 滑杆（vertical EQ sliders，均衡器页落地）；
 * 3. 有机 blob 形状（organic blob shapes，封面/启动装饰）；
 * 4. 播放键 88dp 大档（驾驶需要，官方大档位内选择）。
 */
object Contract {
    const val CANVAS_WIDTH_DP = 1280
    const val CANVAS_HEIGHT_DP = 720
    const val RAIL_WIDTH_DP = 80
    const val RAIL_INDICATOR_WIDTH_DP = 56
    const val RAIL_INDICATOR_HEIGHT_DP = 32
    const val PLAYER_PANE_WIDTH_DP = 384
    const val COVER_SIZE_DP = 320
    const val COVER_CORNER_DP = 28
    const val PLAY_BUTTON_DP = 88
    const val SIDE_BUTTON_DP = 56
    const val TOUCH_TARGET_MIN_DP = 48
    const val QR_CARD_DP = 300
    const val SHAPE_EXTRA_SMALL_DP = 4
    const val SHAPE_SMALL_DP = 8
    const val SHAPE_MEDIUM_DP = 12
    const val SHAPE_LARGE_DP = 16
    const val SHAPE_LARGE_INCREASED_DP = 20
    const val SHAPE_EXTRA_LARGE_DP = 28

    /** 波浪进度轨高 6dp（设计合同 5–8 档内，S-18 官方 LinearWavyProgressIndicator）。 */
    const val WAVY_TRACK_HEIGHT_DP = 6

    /** 蓝牙标题歌词提前量 400ms（AVRCP 链路延迟补偿，player_controller.lyrics.dart）。 */
    const val BLUETOOTH_LYRIC_LEAD_MS = 400

    // 批3 内容页数值（v14 稿面 CSS/规格节，见 docs/contract.json 同名常量）
    /** 首页轮播高 216（.carousel height:216）。 */
    const val CAROUSEL_HEIGHT_DP = 216

    /** 详情通栏 Hero 高 252（.hero height:252）。 */
    const val HERO_HEIGHT_DP = 252

    /** SearchBar 高 56（规格07）。 */
    const val SEARCH_BAR_HEIGHT_DP = 56

    /** FilterChip 高 32（规格07，外层 48 触控）。 */
    const val FILTER_CHIP_HEIGHT_DP = 32

    /** 歌曲行两行高 72（规格07 ListItem / .songcard min-height:72）。 */
    const val SONG_ROW_MIN_HEIGHT_DP = 72

    /** 歌单卡封面高 120（.plcard .cov height:120，四列网格）。 */
    const val PLAYLIST_COVER_HEIGHT_DP = 120

    /** 歌单卡右下直达播放键 48（规格07 Card）。 */
    const val CARD_PLAY_BUTTON_DP = 48

    // 批4 资料库/设置/队列/弹窗数值（v14 稿面 CSS/规格07，见 docs/contract.json 同名常量）
    /** 资料库预览磁贴 min-height 112（.tile）。 */
    const val LIBRARY_TILE_MIN_HEIGHT_DP = 112

    /** 磁贴图标盒 48（.tile .ic）。 */
    const val LIBRARY_TILE_ICON_DP = 48

    /** 底抽屉宽 680（.sheet width:680，队列/加入歌单）。 */
    const val SHEET_WIDTH_DP = 680

    /** 均衡器竖滑杆轨高 300（.eqbar .track height:300，偏差保留竖滑杆）。 */
    const val EQ_TRACK_HEIGHT_DP = 300

    /** 均衡器竖滑杆轨宽 16（.eqbar .track width:16，官方 Slider 粗轨 16）。 */
    const val EQ_TRACK_WIDTH_DP = 16

    /** Switch 52×32（规格07 官方尺寸）。 */
    const val SWITCH_WIDTH_DP = 52
    const val SWITCH_HEIGHT_DP = 32

    /** 菜单行高 48（规格07 菜单圆角 12、行高 48）。 */
    const val MENU_ROW_HEIGHT_DP = 48

    /** 种子色 #0F6FD8，Fidelity + SPEC_2021（见 theme/Theme.kt）。 */
    const val SEED_COLOR_HEX = "#0F6FD8"

    /** slogan（2026-12-30 拍板）。 */
    const val SLOGAN = "夜航有星，好歌有伴"

    /** 五目的地，顺序与设计稿一致。 */
    val DESTINATIONS = listOf("首页", "发现", "搜索", "资料库", "设置")
}
