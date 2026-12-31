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

    /** 种子色 #0F6FD8，Fidelity + SPEC_2021（见 theme/Theme.kt）。 */
    const val SEED_COLOR_HEX = "#0F6FD8"

    /** slogan（2026-12-30 拍板）。 */
    const val SLOGAN = "夜航有星，好歌有伴"

    /** 五目的地，顺序与设计稿一致。 */
    val DESTINATIONS = listOf("首页", "发现", "搜索", "资料库", "设置")
}
