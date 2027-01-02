package com.suiting.car.ui

/**
 * 设计合同常量。数值唯一出处：docs/contract.json
 * （源头 music-md3ex-car-design-v15.html 规格节，批0裁决全B）。
 * 常量名与 contract.json constants 完全一致，scripts/check_contract.py 机器校验，
 * 改数值必须先改合同再改这里，否则 CI 红。
 *
 * 画布：车机设计区 2560×1440 = 1280×720 逻辑 dp 直铺（用户 2026-12-31
 * 改口径），无等比缩放 letterbox，手机不再保证同画面；inset 避让保留。
 *
 * 已登记偏差（用户 2026-12-30 保留，见 contract.json deviations）：
 * 1. 三柱均衡器动画（eq-bar now-playing animation）；
 * 2. 竖向 EQ 滑杆（vertical EQ sliders，均衡器页落地）；
 * 3. 有机 blob 形状（organic blob shapes，封面/启动装饰）。
 * 更正登记（2027-01-01 首页量测）：播放键以 v14 首页 CSS
 * .controls .playbtn 80×80（图标 40）为准；此前合同登记 88 为
 * 误登记偏差，已更正 80 并删偏差条，controls 总宽
 * 48+56+80+56+48+4×12=336 与 p-title/p-prog/p-tools 齐宽。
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
    const val PLAY_BUTTON_DP = 80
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

    /** 波浪进度 C 方案（2027-01-01 用户选）：官方 LinearWavyProgressIndicator
     * 高10/线宽4/波长40 不传 stroke 覆盖；gap/stop 归零为用户
     * 反馈定版偏差（官方间隙透白段），登记 contract.json。 */
    const val WAVY_TRACK_HEIGHT_DP = 4

    /** 波浪容器高 44（容纳 Slider thumb）/ 波浪高 10（官方默认）。 */
    const val WAVE_CONTAINER_HEIGHT_DP = 44
    const val WAVE_SVG_HEIGHT_DP = 10

    /** Slider 竖线 thumb 4×24（用户定版，官方 44 登记偏差）、无光环、拖动保持 4 宽。 */
    const val WAVE_THUMB_WIDTH_DP = 4
    const val WAVE_THUMB_HEIGHT_DP = 24
    const val SNACKBAR_MIN_WIDTH_DP = 288
    const val SNACKBAR_MAX_WIDTH_DP = 568

    /** 蓝牙标题歌词提前量 400ms（AVRCP 链路延迟补偿，player_controller.lyrics.dart）。 */
    const val BLUETOOTH_LYRIC_LEAD_MS = 400

    // 批3 内容页数值（v14 稿面 CSS/规格节，见 docs/contract.json 同名常量）
    /** 首页轮播高 216（.carousel height:216）。 */
    const val CAROUSEL_HEIGHT_DP = 216

    /** 详情 Hero 高 252（.hero pane内756宽四角28，裁决C6）。 */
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
    /** 资料库预览磁贴高 140（.ptile 屏面 16+44+12+52+16，裁决C11）。 */
    const val LIBRARY_TILE_MIN_HEIGHT_DP = 140

    /** 磁贴图标盒 44（.ptile .ph .ic，裁决C11）。 */
    const val LIBRARY_TILE_ICON_DP = 44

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

    /** EQ 抽屉轨高 240（整页轨 300 的抽屉压缩档，整抽屉一屏可见不滚动）。 */
    const val EQ_SHEET_TRACK_HEIGHT_DP = 240

    /** 启动页 blob 120 / 图标 64（v14 启动页屏）。 */
    const val SPLASH_BLOB_DP = 120
    const val SPLASH_ICON_DP = 96

    /** 播放器内边距（v14 .player padding:28px 4px 24px 24px）。 */
    const val PLAYER_PADDING_TOP_DP = 28
    const val PLAYER_PADDING_END_DP = 4
    const val PLAYER_PADDING_BOTTOM_DP = 24
    const val PLAYER_PADDING_START_DP = 24

    /** 内容窗格内边距（v14 .pane padding:24px 32px 24px 28px，横向取 32/28）。 */
    const val PANE_PADDING_HORIZONTAL_DP = 32
    const val PANE_PADDING_START_DP = 28

    // 2027-01-01 首页量测补齐（v14 首页 CSS 逐项）
    /** 播放器内宽 336（.p-title/.p-prog/.p-tools width:336，controls 同宽）。 */
    const val PLAYER_INNER_WIDTH_DP = 336

    /** controls mode 键 48（.controls .mode，选中 primary+底部 4dp 圆点）。 */
    const val MODE_BUTTON_DP = 48

    /** 播放键图标 40（.controls .playbtn .ms font-size:40）。 */
    const val PLAY_ICON_DP = 40

    /** 工具行 tile min-height 64（.p-tools .tool，竖排 icon24+label12、圆角16）。 */
    const val TOOL_TILE_MIN_HEIGHT_DP = 64
    const val TOOL_LABEL_FONT_SP = 12

    /** rail 紧凑顶排（.rail padding:20px 0 16px、gap:12；.railitem min-height:56）。 */
    const val RAIL_TOP_PADDING_DP = 20
    const val RAIL_GAP_DP = 12
    const val RAIL_ITEM_MIN_HEIGHT_DP = 56
    const val RAIL_ITEM_WIDTH_DP = 72

    /** pane-head 标题 32/800（v14 首页/发现/设置等屏内联 font-size:32px;font-weight:800）。 */
    const val PANE_TITLE_FONT_SP = 32

    /** 轮播标题 26/800 固定字号（B方案：不随形变插值）、左上标签 12 ls.14em。 */
    const val CAROUSEL_TITLE_FONT_SP = 26
    const val CAROUSEL_LABEL_FONT_SP = 12

    /** 轮播标题 B 方案：形变进度过 55% 淡入+上移 10dp，副题 65% 跟进。 */
    const val CAROUSEL_TITLE_FADE_START_PERCENT = 55
    const val CAROUSEL_SUBTITLE_FADE_START_PERCENT = 65
    const val CAROUSEL_TITLE_RISE_DP = 10

    /** 快捷卡 b15/700 span13（.quick b/span，ic48 四形状 sh-a/b/c/d）。 */
    const val QUICK_TITLE_FONT_SP = 15
    const val QUICK_SUBTITLE_FONT_SP = 13

    /** 发现页 plgrid 封面高 130（v14 发现屏 plcard 内联 height:130px，3 列）。 */
    const val DISCOVER_PLAYLIST_COVER_HEIGHT_DP = 130

    /** 详情 Hero 标题 40/800（.hero .ht h3，left32 bottom28）。 */
    const val HERO_TITLE_FONT_SP = 40

    // 批1 共享件数值（v15 .pane/.hero/.set-card/.acct/.popmenu 屏面）
    /** pane 纵向内边距 24 / 子项 gap 16（.pane padding 24/32/24/28、gap:16）。 */
    const val PANE_PADDING_VERTICAL_DP = 24
    const val PANE_GAP_DP = 16

    /** Hero 高档：艺人/专辑 220、多选态 200（屏面内联 height）。 */
    const val HERO_HEIGHT_COMPACT_DP = 220
    const val HERO_HEIGHT_MULTISELECT_DP = 200

    /** tonal 大档按钮高 52（裁决 C9：新建/多选/登录/重试）。 */
    const val TONAL_LARGE_BUTTON_HEIGHT_DP = 52

    /** 设置行 min-height 64（.srow）、账号卡头像 64（.acct .ava）。 */
    const val SETTINGS_ROW_MIN_HEIGHT_DP = 64
    const val ACCOUNT_AVATAR_DP = 64

    /** 弹出菜单宽 300（.popmenu width:300）。 */
    const val MENU_WIDTH_DP = 300

    /** 空/错误态标题 20（状态屏内联 font-size:20px，场景字阶 stateTitle）。 */
    const val STATE_TITLE_FONT_SP = 20

    // 批2 逐屏数值（v15 ptile/电台/收藏/云盘屏面，见 contract.json）
    /** ptile 预览封面/more 盒 52（.ptile .prev 3×52+more52，圆角 8 gap8）。 */
    const val LIBRARY_TILE_PREVIEW_DP = 52

    /** ptile 副标题 13（.ptile .ph span，与标题 16/700 同行）。 */
    const val LIBRARY_TILE_SUBTITLE_FONT_SP = 13

    /** 电台/游客网格封面高 140（裁决 C12 radioAndGuest 3 列档）。 */
    const val RADIO_GUEST_COVER_HEIGHT_DP = 140

    /** 收藏网格封面高 150（裁决 C12 collected 3 列档）。 */
    const val COLLECTED_COVER_HEIGHT_DP = 150

    /** 云盘 pane-head 内搜 searchbar 宽 300（v15 云盘屏 max300）。 */
    const val CLOUD_SEARCH_BAR_WIDTH_DP = 300

    // 批5 中低清销数值（A-21/A-23/A-24，见 contract.json batch5Registrations）
    /** 登录右列标题 26/800、正文行高 23.8（14×1.7）、脚注 13（M19）。 */
    const val LOGIN_TITLE_FONT_SP = 26
    const val LOGIN_BODY_LINE_HEIGHT_SP = 23.8f
    const val LOGIN_FOOTNOTE_FONT_SP = 13

    /** EQ 频段标签 13（M14 eqbar 标签档）。 */
    const val EQ_BAND_LABEL_FONT_SP = 13

    /** Hero 标题行高 46（40×1.15）、轮播标题行高 31.2（26×1.2）。 */
    const val HERO_TITLE_LINE_HEIGHT_SP = 46
    const val CAROUSEL_TITLE_LINE_HEIGHT_SP = 31.2f

    /** 状态屏内边距纵24/横32、内容 gap12（A-23 登记）。 */
    const val STATE_PADDING_VERTICAL_DP = 24
    const val STATE_PADDING_HORIZONTAL_DP = 32
    const val STATE_CONTENT_GAP_DP = 12

    /** 种子色 #0F6FD8，Fidelity + SPEC_2021（见 theme/Theme.kt）。 */
    const val SEED_COLOR_HEX = "#0F6FD8"

    /** slogan（2026-12-30 拍板）。 */
    const val SLOGAN = "夜航有星，好歌有伴"

    // 手机版批1 壳（定稿 music-md3ex-phone-design-v3.html 规格节，
    // 用户 2027-01-02 全 A 拍板；偏差 D-P1/D-P2/D-P10/D-P11 见
    // contract.json phoneDeviations，不称官方）
    /** 宽度断点：<600 手机壳、≥600 车机壳（官方 compact/medium 界）。 */
    const val PHONE_BREAKPOINT_DP = 600

    /** 页面水平边距 16（官方 compact 窗口边距）。 */
    const val PHONE_PAGE_MARGIN_DP = 16

    /** 底栏内容高 80（官方 NavigationBar 默认形态）；自查批A 中14：
     * heightIn(min=80) 且导航 inset 在 80 之外，三键档不挤压图标标签。 */
    const val PHONE_NAV_BAR_HEIGHT_DP = 80

    /** Snackbar 底距下限 96（定稿 bottom:96）；自查批A 中3：
     * chrome 栈/键盘更高时按 PhoneInsets 策略抬到其上方 16。 */
    const val PHONE_SNACKBAR_MIN_BOTTOM_DP = 96

    /** 迷你条高 64 / 左右边距 12 / 与底栏间隙 8 / 封面 48 / 底进度 3（D-P1）。 */
    const val PHONE_MINI_HEIGHT_DP = 64
    const val PHONE_MINI_MARGIN_DP = 12
    const val PHONE_MINI_GAP_DP = 8
    const val PHONE_MINI_COVER_DP = 48
    const val PHONE_MINI_PROGRESS_DP = 3

    /** 首页轮播主卡 316×240 圆角 28、邻卡露出 40（A 案用户拍板，D-P2/D-P10）。 */
    const val PHONE_CAROUSEL_WIDTH_DP = 316
    const val PHONE_CAROUSEL_HEIGHT_DP = 240
    const val PHONE_CAROUSEL_PEEK_DP = 40

    /** 播放页主封面 312 圆角 28（D-P3，三封面分页批3）。 */
    const val PHONE_PLAYER_COVER_DP = 312

    /** 轮播指示点 7 / 选中 20（定稿规格节）。 */
    const val PHONE_CAROUSEL_DOT_DP = 7

    // 手机版批2 内容页（定稿 v3 规格节 02–08/23–27 屏）
    /** 发现精选宽卡高 196（368×196 全宽，D-P10）。 */
    const val PHONE_FEATURE_CARD_HEIGHT_DP = 196

    /** 歌单网格 2 列方形封面设计宽 178（400 设计宽：边距16×2+列隙12，
     * (400-44)/2=178；实际按容器宽等分保持方形，D-P10）。 */
    const val PHONE_PLAYLIST_COVER_DP = 178
    const val PHONE_GRID_GAP_DP = 12

    /** 歌单卡直达播放键 44（车机 48 手机适配，D-P4）。 */
    const val PHONE_CARD_PLAY_BUTTON_DP = 44

    /** 资料库磁贴高 100（自查批D 附录：实际约124收至100，图标盒40）。 */
    const val PHONE_LIBRARY_TILE_MIN_HEIGHT_DP = 100

    /** 歌手行头像 56（搜索歌手结果/关注行，定稿 05 屏）。 */
    const val PHONE_ARTIST_AVATAR_DP = 56

    /** 均衡器五段竖滑杆轨高 230（车机整页 300/抽屉 240 手机适配登记）。 */
    const val PHONE_EQ_TRACK_HEIGHT_DP = 230

    // 手机版批3 播放（定稿 v3 09/10/12/17/18 屏）
    /** 三封面分页：邻封面露出约 24、页间距 20（400 设计宽居中边距 44−20=24）、邻封面缩放 0.90（D-P3）。 */
    const val PHONE_PLAYER_COVER_PEEK_DP = 24
    const val PHONE_PLAYER_COVER_SPACING_DP = 20

    /** 迷你条左右滑切歌阈值 64（自查 I3，低风险落地登记 D-P13）。 */
    const val PHONE_MINI_SWIPE_THRESHOLD_DP = 64

    /** 歌词页底部播放键小档 64（定稿 .playbtn.small，图标 32）。 */
    const val PHONE_LYRIC_PLAY_BUTTON_DP = 64

    /** 歌词页点按回播放页排除区：页头顶部约 96、footer 底部约 180（D-P13）。 */
    const val PHONE_LYRIC_HEADER_EXCLUDE_DP = 96
    const val PHONE_LYRIC_FOOTER_EXCLUDE_DP = 180

    // 手机版批4 二级页（定稿 v3 11/14/15/19/20/21/22/28 屏）
    /** 歌单详情 Hero 高 264、底圆角 32、标题 32（D-P4 手机适配，
     * 车机 Hero 252/标题 40 不照搬；标题字阶 headlineLarge 32 官方）。 */
    const val PHONE_HERO_HEIGHT_DP = 264

    /** 列表工具行图标 20、文字 13（规格节：定位/排序/多选/筛选）。 */
    const val PHONE_TOOL_ICON_DP = 20

    /** 多选操作栏高 72（28 屏底部栏：图标 24+文字 13 纵排四项，
     * 官方无此组件，D-P14 登记不称官方）；自查批A 低5 形态改
     * 浮动圆角卡：边距/底距同迷你条（12/8）、圆角 20、阴影 3。 */
    const val PHONE_MULTI_BAR_HEIGHT_DP = 72

    /** 收藏歌单行封面 56（19 屏行列表；与歌手行头像同档）。 */
    const val PHONE_COLLECTED_COVER_DP = 56

    // 手机版批5 登录（定稿 v3 13/31 屏）
    /** 登录页品牌图标盒 72（13 屏 music_note 圆盒，与状态
     * 图标盒 STATE_ICON_BOX 同档，偏差登记 D-P5）。 */
    const val PHONE_LOGIN_LOGO_DP = 72

    /** 扫码白卡状态图标 48（31 屏四态图标，D-P5）。 */
    const val PHONE_QR_STATE_ICON_DP = 48

    // 手机版自查修复批D 拍板数值（P1–P15 改后形态，用户确认）
    /** 二级页标题 20（裁定②：定稿屏面 backbar 20，规格表28作废登记）。 */
    const val PHONE_SECONDARY_TITLE_SP = 20
    /** 节标题 19（附录 P1）。 */
    const val PHONE_SECTION_TITLE_SP = 19
    /** 迷你条歌名 15/700（附录 P8，胶囊A定版）。 */
    const val PHONE_MINI_TITLE_SP = 15
    /** 轮播播放键 52（附录 P1）。 */
    const val PHONE_CAROUSEL_PLAY_BUTTON_DP = 52
    /** 设置行最小高 57 / 设置搜索框高 48（中5 手机化，车机64/56不变）。 */
    const val PHONE_SETTINGS_ROW_MIN_HEIGHT_DP = 57
    const val PHONE_SETTINGS_SEARCH_HEIGHT_DP = 48
    /** 居中弹窗宽 336 / 按钮高 44（附录 P11）。 */
    const val PHONE_DIALOG_WIDTH_DP = 336
    const val PHONE_DIALOG_BUTTON_HEIGHT_DP = 44
    /** 扫码白卡 196（附录 P10，车机 QR_CARD 300 不变）。 */
    const val PHONE_QR_CARD_DP = 196
    /** 队列抽屉总高目标 648（低8，车机列表420收缩登记不变）。 */
    const val PHONE_QUEUE_SHEET_HEIGHT_DP = 648
    /** 歌曲菜单宽 232（附录 P14，车机 MENU_WIDTH 300 不变）。 */
    const val PHONE_MENU_WIDTH_DP = 232
    /** 榜单名次宽 30 / SongRow 副字13 / 行高收紧64（P13，车机44/14/72不变）。 */
    const val PHONE_RANK_NUMBER_WIDTH_DP = 30
    const val PHONE_SONG_ROW_SUBTITLE_SP = 13
    const val PHONE_SONG_ROW_MIN_HEIGHT_DP = 64
    /** 资料库账号头像 54（附录 P6）。 */
    const val PHONE_LIBRARY_AVATAR_DP = 54
    /** 艺人 Hero 高 250（附录 P14，歌单/专辑 Hero 264 不变）。 */
    const val PHONE_ARTIST_HERO_HEIGHT_DP = 250
    /** 新歌速递横卡宽 260（低1 横向 mini-card）。 */
    const val PHONE_NEW_SONG_CARD_WIDTH_DP = 260
    /** 磁贴/页头头像图标盒 40（批D 附录）。 */
    const val PHONE_TILE_ICON_DP = 40

    /** 五目的地，顺序与设计稿一致。 */
    val DESTINATIONS = listOf("首页", "发现", "搜索", "资料库", "设置")
}
