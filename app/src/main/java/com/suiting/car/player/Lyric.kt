// 歌词行解析与蓝牙/通知标题矩阵（纯逻辑，单测覆盖）。
// 口径出处：lib/controllers/player_controller.lyrics.dart
// - 蓝牙标题歌词默认开，提前 400ms 取行（_bluetoothLyricLead，AVRCP 链路延迟补偿）；
//   开+播放中+提前行非空 → MediaSession title=提前行，displayTitle 回到歌名
//   （通知歌词开时 displayTitle=「歌名 - 歌手」）；暂停/切歌/关开关/空行恢复歌名。
// - 通知栏歌词默认关；开+播放中有当前行 → artist=准时当前行（不提前），
//   displayTitle=「歌名 - 歌手」；其余恢复歌手。两开关独立组合。
// 经典半屏歌词页为批5，本文件只供蓝牙/通知/HUD 单行与整篇 LRC 上行。
package com.suiting.car.player

data class LyricLine(val timeMs: Long, val text: String)

object LyricParser {
    private val LRC_TAG = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
    private val KRC_LINE = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val KRC_WORD = Regex("""<\d+,\d+,\d+>""")
    private val OFFSET_TAG = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)

    /**
     * 解析 LRC（[mm:ss.xx] 多标签行）与 KRC 明文（[startMs,dur]<w>字…）为行列表。
     * 空文本行保留（蓝牙空行恢复歌名靠它）；无时间标签的元数据行丢弃；
     * [offset:] 按 LRC 惯例平移（正值提前：time-offset）。
     */
    fun parse(content: String): List<LyricLine> {
        if (content.isBlank()) return emptyList()
        val offset = OFFSET_TAG.find(content)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val lines = mutableListOf<LyricLine>()
        for (raw in content.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val krc = KRC_LINE.find(line)
            if (krc != null) {
                val start = krc.groupValues[1].toLongOrNull() ?: continue
                val text = KRC_WORD.replace(krc.groupValues[3], "").trim()
                lines += LyricLine((start - offset).coerceAtLeast(0), text)
                continue
            }
            val tags = LRC_TAG.findAll(line).toList()
            if (tags.isEmpty()) continue
            val text = LRC_TAG.replace(line, "").trim()
            for (tag in tags) {
                val min = tag.groupValues[1].toLongOrNull() ?: continue
                val sec = tag.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = tag.groupValues[3]
                val fracMs = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100
                    2 -> fracRaw.toLong() * 10
                    else -> fracRaw.take(3).toLong()
                }
                lines += LyricLine(
                    (min * 60_000 + sec * 1_000 + fracMs - offset).coerceAtLeast(0),
                    text,
                )
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    /** positionMs 处当前行下标；首行之前返回 -1。 */
    fun indexAt(lines: List<LyricLine>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].timeMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    fun lineAt(lines: List<LyricLine>, positionMs: Long): String? =
        lines.getOrNull(indexAt(lines, positionMs))?.text

    /** 整篇 LRC 重组（EAS HUD 上行）：[mm:ss.xx]text。 */
    fun toLrc(lines: List<LyricLine>): String = lines.joinToString("\n") { line ->
        val totalSec = line.timeMs / 1000
        val cs = (line.timeMs % 1000) / 10
        "[%02d:%02d.%02d]%s".format(totalSec / 60, totalSec % 60, cs, line.text)
    }
}

/** MediaSession 元数据三字段（title/artist/displayTitle）组合结果。 */
data class LyricMetadata(val title: String, val artist: String, val displayTitle: String)

object LyricMetadataMatrix {
    /** player_controller.lyrics.dart _bluetoothLyricLead = 400ms。 */
    const val BLUETOOTH_LEAD_MS = 400L

    /**
     * 双开关矩阵（见文件头口径）。[positionMs] 为准时位置；
     * 蓝牙行按 position+400 取，通知行按 position 取。
     */
    fun compose(
        songTitle: String,
        singer: String,
        lines: List<LyricLine>,
        positionMs: Long,
        playing: Boolean,
        bluetoothEnabled: Boolean,
        notificationEnabled: Boolean,
    ): LyricMetadata {
        val btLine = if (bluetoothEnabled && playing) {
            LyricParser.lineAt(lines, positionMs + BLUETOOTH_LEAD_MS)?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val notifLine = if (notificationEnabled && playing) {
            LyricParser.lineAt(lines, positionMs)?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        return LyricMetadata(
            title = btLine ?: songTitle,
            artist = notifLine ?: singer,
            displayTitle = if (notifLine != null) "$songTitle - $singer" else songTitle,
        )
    }
}
