// 均衡器预设。规格出处：lib/models/audio_effect_presets.dart
// kEqualizerPresets（16 条，10 段标准倍频程 31/62/125/250/500/1k/2k/4k/8k/16kHz，
// 单位毫贝尔，±1200 设备钳制）+ PlayerEqualizerLogic 重采样到设备段数。
// 设计稿均衡器屏为 5 段竖滑杆（60/230/910/3.6k/14k，偏差保留）：
// UI 五段取 10 段曲线在对应频点的插值，保存时写回 10 段。
package com.suiting.car.player

data class EqPreset(val name: String, val levels: List<Int>)

object EqPresets {
    /** audio_effect_presets.dart 10 段中心频率 Hz。 */
    val BAND_CENTERS_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    /** v14 均衡器屏五段标签（60Hz/230Hz/910Hz/3.6kHz/14kHz）。 */
    val UI_BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
    val UI_BAND_HZ = listOf(60, 230, 910, 3600, 14000)

    val PRESETS: List<EqPreset> = listOf(
        EqPreset("平直", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        EqPreset("流行", listOf(0, 100, 250, 350, 300, 150, 100, 150, 250, 250)),
        EqPreset("摇滚", listOf(400, 300, 100, -150, -200, -100, 200, 400, 450, 450)),
        EqPreset("人声", listOf(-250, -150, 0, 250, 450, 500, 350, 150, 0, -150)),
        EqPreset("低音", listOf(800, 700, 500, 250, 0, -100, -150, -200, -250, -300)),
        EqPreset("古典", listOf(300, 250, 150, 0, 0, 0, 100, 200, 250, 300)),
        EqPreset("电子", listOf(650, 500, 150, -100, -150, 0, 300, 500, 600, 700)),
        EqPreset("舞曲", listOf(500, 400, 150, 0, -150, -300, -150, 150, 350, 450)),
        EqPreset("爵士", listOf(250, 200, 100, 0, 100, 150, 100, 150, 250, 250)),
        EqPreset("金属", listOf(450, 300, 50, -200, -250, -150, 150, 350, 450, 500)),
        EqPreset("民谣", listOf(100, 150, 250, 300, 250, 150, 100, 100, 150, 200)),
        EqPreset("嘻哈", listOf(650, 550, 300, 50, -100, -100, 100, 250, 400, 450)),
        EqPreset("乡村", listOf(200, 250, 200, 50, -50, 0, 150, 250, 300, 250)),
        EqPreset("蓝调", listOf(200, 250, 150, 50, 100, 200, 250, 250, 200, 150)),
        EqPreset("R&B", listOf(550, 450, 200, 0, -100, -50, 150, 300, 350, 300)),
        EqPreset("柔和", listOf(0, 0, 50, 100, 200, 250, 200, 100, -50, -150)),
    )

    fun byName(name: String): EqPreset? = PRESETS.firstOrNull { it.name == name }

    /**
     * PlayerEqualizerLogic 重采样：10 段曲线按对数频率插值到目标频点，
     * 结果钳制 ±1200 毫贝尔。
     */
    fun resample(levels10: List<Int>, targetHz: List<Int>): List<Int> {
        require(levels10.size == 10) { "EQ 曲线须为 10 段" }
        return targetHz.map { hz ->
            val clamped = hz.coerceIn(BAND_CENTERS_HZ.first(), BAND_CENTERS_HZ.last())
            val upper = BAND_CENTERS_HZ.indexOfFirst { it >= clamped }
            val value = when {
                upper <= 0 -> levels10.first().toDouble()
                BAND_CENTERS_HZ[upper] == clamped -> levels10[upper].toDouble()
                else -> {
                    val loHz = BAND_CENTERS_HZ[upper - 1].toDouble()
                    val hiHz = BAND_CENTERS_HZ[upper].toDouble()
                    val fraction = (kotlin.math.ln(clamped.toDouble()) - kotlin.math.ln(loHz)) /
                        (kotlin.math.ln(hiHz) - kotlin.math.ln(loHz))
                    levels10[upper - 1] + (levels10[upper] - levels10[upper - 1]) * fraction
                }
            }
            kotlin.math.round(value).toInt().coerceIn(-1200, 1200)
        }
    }

    /** UI 五段值（10 段曲线在 60/230/910/3.6k/14k 的插值）。 */
    fun uiLevels(levels10: List<Int>): List<Int> = resample(levels10, UI_BAND_HZ)

    /**
     * UI 五段写回 10 段：五段锚点频点插值生成整条曲线
     * （自定义曲线以五段为准，保存为自定义）。
     */
    fun fromUiLevels(uiLevels: List<Int>): List<Int> {
        require(uiLevels.size == 5) { "UI EQ 须为 5 段" }
        return BAND_CENTERS_HZ.map { hz ->
            val clamped = hz.coerceIn(UI_BAND_HZ.first(), UI_BAND_HZ.last())
            val upper = UI_BAND_HZ.indexOfFirst { it >= clamped }
            val value = when {
                upper <= 0 -> uiLevels.first().toDouble()
                UI_BAND_HZ[upper] == clamped -> uiLevels[upper].toDouble()
                else -> {
                    val loHz = UI_BAND_HZ[upper - 1].toDouble()
                    val hiHz = UI_BAND_HZ[upper].toDouble()
                    val fraction = (kotlin.math.ln(clamped.toDouble()) - kotlin.math.ln(loHz)) /
                        (kotlin.math.ln(hiHz) - kotlin.math.ln(loHz))
                    uiLevels[upper - 1] + (uiLevels[upper] - uiLevels[upper - 1]) * fraction
                }
            }
            kotlin.math.round(value).toInt().coerceIn(-1200, 1200)
        }
    }
}
