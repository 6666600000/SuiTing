package com.suiting.car.ui

/**
 * 设计合同常量。数值唯一出处：docs/contract.json
 * （源头 music-md3ex-car-design-v14.html 规格节）。
 * 常量名与 contract.json constants 完全一致，scripts/check_contract.py 机器校验，
 * 改数值必须先改合同再改这里，否则 CI 红。
 *
 * 画布：车机设计区 2560×1440 = 1280×720 逻辑 dp 直铺（用户 2026-12-31
 * 改口径），无等比缩放 letterbox，手机不再保证同画面；inset 避让保留。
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

    /** 形状阶梯 extraLargeIncreased 32 / extraExtraLarge 48（官方 Expressive 档，自查 C 段补齐）。 */
    const val SHAPE_EXTRA_LARGE_INCREASED_DP = 32
    const val SHAPE_EXTRA_EXTRA_LARGE_DP = 48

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

    /** Switch 52×32（规格07 官方尺寸）。 */
    const val SWITCH_WIDTH_DP = 52
    const val SWITCH_HEIGHT_DP = 32

    /** 菜单行高 48（规格07 菜单圆角 12、行高 48）。 */
    const val MENU_ROW_HEIGHT_DP = 48

    // 批5 经典半屏歌词/状态屏数值（v14 .lyricpane/.pane-head/.toolbar CSS）
    /** 非当前歌词行 21sp（.lyricpane p），字号设置 70–150% 缩放。 */
    const val LYRIC_LINE_FONT_SP = 21
    /** 当前歌词行 30sp 强调字重（.lyricpane p.cur，规格06 强调 +200）。 */
    const val LYRIC_CURRENT_FONT_SP = 30
    /** 翻译副行 15sp（.lyricpane p .tr）。 */
    const val LYRIC_TRANSLATION_FONT_SP = 15
    /** 歌词窗格横向内边距 24（.lyricpane padding 0 24）。 */
    const val LYRIC_PANE_PADDING_DP = 24
    /** 歌词行间距 6（.lyricpane gap:6）。 */
    const val LYRIC_LINE_GAP_DP = 6
    /** 偏移步进 500ms（歌词屏工具栏 -0.5s/+0.5s，原版 kLyricOffsetStep）。 */
    const val LYRIC_OFFSET_STEP_MS = 500
    /** 空/错误态图标盒 72（状态屏 loadshape，extraLarge 圆角容器）。 */
    const val STATE_ICON_BOX_DP = 72
    /** 内容窗格页头 min-height 56（.pane-head）。 */
    const val PANE_HEAD_MIN_HEIGHT_DP = 56
    /** 工具栏 min-height 56（.toolbar）。 */
    const val TOOLBAR_MIN_HEIGHT_DP = 56
    /** 大档图标按钮 56（.iconbtn.large，图标 28）。 */
    const val ICON_BUTTON_LARGE_DP = 56

    /** 主行动按钮高 56（官方按钮档 32/40/56/96/136 取 56；原硬编码 52 非官方档已改，A 段）。 */
    const val PRIMARY_BUTTON_HEIGHT_DP = 56

    /** ButtonGroup 连接组 S 档高 40（官方 Expressive 尺寸档，发现四页签，自查 B 段）。 */
    const val BUTTON_GROUP_HEIGHT_DP = 40

    // 自查 C 段补齐：组件档位/内边距/弹窗抽屉/启动页（v14 规格节 + 官方档）
    /** SplitButton 高 56（规格07，私人 FM 开始收听+thumb_down）。 */
    const val SPLIT_BUTTON_HEIGHT_DP = 56

    /** Card 圆角 large 16（规格07）。 */
    const val CARD_CORNER_DP = 16

    /** Slider 粗轨高 16（规格07 Expressive 粗轨）。 */
    const val SLIDER_TRACK_HEIGHT_DP = 16

    /** 图标档：标准 24 / 大档 28（规格07 IconButton 大档图标 28）。 */
    const val ICON_SIZE_DP = 24
    const val ICON_SIZE_LARGE_DP = 28

    /** 菜单圆角 medium 12（规格07，与 MENU_ROW_HEIGHT_DP 48 成对绑定）。 */
    const val MENU_CORNER_DP = 12

    /** 弹窗宽 440（v14 .dialog width:440，画布内居中）。 */
    const val DIALOG_WIDTH_DP = 440

    /** EQ 抽屉高 640（画布内 overlay，入合同不再硬编码）。 */
    const val EQ_SHEET_HEIGHT_DP = 640

    /** 启动页 blob 120 / 图标 64（v14 启动页屏）。 */
    const val SPLASH_BLOB_DP = 120
    const val SPLASH_ICON_DP = 64

    /** 播放器内边距（v14 .player padding:28px 4px 24px 24px）。 */
    const val PLAYER_PADDING_TOP_DP = 28
    const val PLAYER_PADDING_END_DP = 4
    const val PLAYER_PADDING_BOTTOM_DP = 24
    const val PLAYER_PADDING_START_DP = 24

    /** 内容窗格内边距（v14 .pane padding:24px 32px 24px 28px，横向取 32/28）。 */
    const val PANE_PADDING_HORIZONTAL_DP = 32

    /** 种子色 #0F6FD8，Fidelity + SPEC_2021（见 theme/Theme.kt）。 */
    const val SEED_COLOR_HEX = "#0F6FD8"

    /** slogan（2026-12-30 拍板）。 */
    const val SLOGAN = "夜航有星，好歌有伴"

    /** 五目的地，顺序与设计稿一致。 */
    val DESTINATIONS = listOf("首页", "发现", "搜索", "资料库", "设置")
}
