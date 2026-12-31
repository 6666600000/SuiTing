// 歌词解析与蓝牙/通知标题矩阵（纯逻辑，单测覆盖）。
// 解析逐行对原版 lib/services/music_api_lyric_parser.dart parseLyrics：
// - 先解析 [language:] 变体轨（翻译 type!=0 / 音译 type==0），KRC 原始行序
//   与变体行严格 1:1（含空占位）时按原始行号直挂，否则 byTime→最近
//   （≤250ms）→索引对齐（raw 1:1 / 剔头行后 1:1 / Needleman-Wunsch
//   锚点对齐 / 旧固定偏移启发式）兜底，声明头行（谐音标注/著作权）滤除；
// - KRC [start,dur]<wordStart,wordDur,0>字… 逐字时间保留（经典半屏
//   逐字高亮），空文本行跳过（原版口径，间奏空档靠 duration 过期判定）；
// - LRC 同时间戳第二行并入 translation（原文+翻译写法）；
// - [offset:] 按原版 _extractOffset 直接相加（start+offset，钳制 ≥0）。
// 蓝牙/通知矩阵口径 player_controller.lyrics.dart：蓝牙标题默认开提前
// 400ms、通知默认关准时行、双开关独立、暂停/空档恢复歌名/歌手。
package com.suiting.car.player

import com.google.gson.JsonElement
import com.suiting.car.ui.Contract
import com.google.gson.JsonParser
import java.util.Base64
import kotlin.math.abs

data class LyricWord(val timeMs: Long, val durationMs: Long, val text: String)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val durationMs: Long = 0L,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
    val romanization: String? = null,
)

object LyricParser {
    private val LRC_TAG = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val KRC_LINE = Regex("""^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*](.*)$""")
    private val KRC_WORD = Regex("""<\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*>""")
    private val OFFSET_TAG = Regex("""^\[offset:([+-]?\d+)]""", RegexOption.MULTILINE)
    private val LANGUAGE_TAG = Regex("""^\[language:([A-Za-z0-9+/\\-_]+=*)]""", RegexOption.MULTILINE)
    private val LATIN_ANCHOR = Regex("""[a-z0-9][a-z0-9.@/&]*""")

    /** music_api_lyric_parser.dart parseLyrics 全流程。 */
    fun parse(content: String?): List<LyricLine> {
        if (content.isNullOrBlank()) return emptyList()
        val normalized = content
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\\r\\n", "\n")
            .replace("\\n", "\n")
        val variants = parseVariants(normalized)
        val krcLines = parseKrc(normalized, variants)
        val parsed = if (krcLines.isNotEmpty()) {
            krcLines
        } else {
            mergeSameTimeTranslation(parseLrc(normalized))
        }
        if (parsed.isEmpty()) return emptyList()
        return mergeVariants(parsed, variants)
    }

    private fun extractOffset(content: String): Long =
        OFFSET_TAG.find(content)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

    private fun mergeSameTimeTranslation(lines: List<LyricLine>): List<LyricLine> {
        if (lines.size < 2) return lines
        val merged = mutableListOf<LyricLine>()
        for (line in lines) {
            val last = merged.lastOrNull()
            if (last != null && last.translation == null && last.romanization == null &&
                line.timeMs == last.timeMs && !sameLyricText(last.text, line.text)
            ) {
                merged[merged.lastIndex] = last.copy(translation = line.text)
                continue
            }
            merged += line
        }
        return merged
    }

    private fun parseKrc(content: String, variants: Variants): List<LyricLine> {
        val offset = extractOffset(content)
        val rawMatches = content.lineSequence()
            .mapNotNull { KRC_LINE.find(it.trim()) }
            .toList()
        val totalRaw = rawMatches.size
        val transByIndex = variants.translation.byIndex
        val romaByIndex = variants.romanization.byIndex
        val hasDirectTrans = transByIndex.size == totalRaw
        val hasDirectRoma = romaByIndex.size == totalRaw
        val lines = mutableListOf<LyricLine>()
        for ((rawIndex, match) in rawMatches.withIndex()) {
            val start = match.groupValues[1].toLongOrNull() ?: continue
            val duration = match.groupValues[2].toLongOrNull() ?: continue
            val body = match.groupValues[3]
            val wordMatches = KRC_WORD.findAll(body).toList()
            val words = mutableListOf<LyricWord>()
            for ((index, wordMatch) in wordMatches.withIndex()) {
                val wordStart = wordMatch.groupValues[1].toLongOrNull() ?: 0L
                val wordDuration = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                val wordEnd = wordMatches.getOrNull(index + 1)?.range?.first ?: body.length
                val wordText = body.substring(wordMatch.range.last + 1, wordEnd)
                if (wordText.isEmpty()) continue
                words += LyricWord(
                    timeMs = (start + wordStart + offset).coerceAtLeast(0),
                    durationMs = wordDuration.coerceAtLeast(0),
                    text = wordText,
                )
            }
            val displayWords = trimWords(words)
            val text = if (displayWords.isEmpty()) {
                KRC_WORD.replace(body, "").trim()
            } else {
                displayWords.joinToString("") { it.text }
            }
            if (text.isEmpty()) continue
            var directTranslation: String? = null
            if (hasDirectTrans) {
                val candidate = transByIndex[rawIndex].trim()
                if (candidate.isNotEmpty() && !isVariantHeaderRow(candidate) &&
                    !sameLyricText(text, candidate)
                ) {
                    directTranslation = candidate
                }
            }
            var directRomanization: String? = null
            if (hasDirectRoma) {
                val candidate = romaByIndex[rawIndex].trim()
                if (candidate.isNotEmpty() && !isVariantHeaderRow(candidate) &&
                    !sameLyricText(text, candidate)
                ) {
                    directRomanization = candidate
                }
            }
            lines += LyricLine(
                timeMs = (start + offset).coerceAtLeast(0),
                text = text,
                durationMs = duration.coerceAtLeast(0),
                words = displayWords,
                translation = directTranslation,
                romanization = directRomanization,
            )
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun trimWords(words: List<LyricWord>): List<LyricWord> {
        val result = words.toMutableList()
        while (result.isNotEmpty() && result.first().text.isBlank()) result.removeAt(0)
        while (result.isNotEmpty() && result.last().text.isBlank()) {
            result.removeAt(result.lastIndex)
        }
        if (result.isEmpty()) return result
        result[0] = result[0].copy(text = result[0].text.trimStart())
        result[result.lastIndex] =
            result[result.lastIndex].copy(text = result[result.lastIndex].text.trimEnd())
        return result.filter { it.text.isNotEmpty() }
    }

    private fun parseLrc(content: String): List<LyricLine> {
        val offset = extractOffset(content)
        val lines = mutableListOf<LyricLine>()
        for (rawLine in content.lineSequence()) {
            val matches = LRC_TAG.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val text = LRC_TAG.replace(rawLine, "").trim()
            if (text.isEmpty()) continue
            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fraction = match.groupValues[3].ifEmpty { "0" }
                val millis = if (fraction.length == 3) {
                    fraction.toLong()
                } else {
                    fraction.padEnd(3, '0').toLong()
                }
                lines += LyricLine(
                    timeMs = (minutes * 60_000 + seconds * 1_000 + millis + offset)
                        .coerceAtLeast(0),
                    text = text,
                )
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    // ------------------------------------------------------------ 变体轨

    private data class TimedVariant(
        val byTime: Map<Long, String> = emptyMap(),
        val byIndex: List<String> = emptyList(),
    ) {
        val isEmpty: Boolean get() = byTime.isEmpty() && byIndex.isEmpty()
    }

    private data class Variants(
        val translation: TimedVariant = TimedVariant(),
        val romanization: TimedVariant = TimedVariant(),
    ) {
        val isEmpty: Boolean get() = translation.isEmpty && romanization.isEmpty
    }

    private fun parseVariants(content: String): Variants {
        val encoded = LANGUAGE_TAG.find(content)?.groupValues?.get(1)
        if (encoded.isNullOrEmpty()) return Variants()
        return runCatching {
            var normalized = encoded.replace('-', '+').replace('_', '/')
            val mod4 = normalized.length % 4
            if (mod4 > 0) normalized += "=".repeat(4 - mod4)
            val decoded = String(Base64.getDecoder().decode(normalized), Charsets.UTF_8)
            val json = JsonParser.parseString(decoded)
            val translationByTime = mutableMapOf<Long, String>()
            val translationByIndex = mutableListOf<String>()
            val romanizationByTime = mutableMapOf<Long, String>()
            val romanizationByIndex = mutableListOf<String>()
            collectLanguageRows(
                json, translationByTime, translationByIndex,
                romanizationByTime, romanizationByIndex,
            )
            Variants(
                translation = TimedVariant(translationByTime, translationByIndex),
                romanization = TimedVariant(romanizationByTime, romanizationByIndex),
            )
        }.getOrDefault(Variants())
    }

    private fun collectLanguageRows(
        value: JsonElement?,
        translationByTime: MutableMap<Long, String>,
        translationByIndex: MutableList<String>,
        romanizationByTime: MutableMap<Long, String>,
        romanizationByIndex: MutableList<String>,
    ) {
        if (value == null || value.isJsonNull) return
        if (value.isJsonArray) {
            for (item in value.asJsonArray) {
                collectLanguageRows(
                    item, translationByTime, translationByIndex,
                    romanizationByTime, romanizationByIndex,
                )
            }
            return
        }
        if (!value.isJsonObject) return
        val obj = value.asJsonObject
        val sectionType = obj.get("type")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asLong?.toInt()
        val lyricContent = obj.get("lyricContent")
        if (lyricContent != null && lyricContent.isJsonArray) {
            for (row in lyricContent.asJsonArray) {
                val parsed = parseLanguageRow(row, sectionType) ?: continue
                val byTime = if (sectionType == 0) romanizationByTime else translationByTime
                val byIndex = if (sectionType == 0) romanizationByIndex else translationByIndex
                if (parsed.first != null) {
                    byTime[parsed.first!!] = parsed.second
                } else {
                    byIndex += parsed.second
                }
            }
        }
        for ((_, child) in obj.entrySet()) {
            if (child.isJsonArray || child.isJsonObject) {
                collectLanguageRows(
                    child, translationByTime, translationByIndex,
                    romanizationByTime, romanizationByIndex,
                )
            }
        }
    }

    /** 返回 (time?, text)；空数组占位保留 (null, "") 维持行序。 */
    private fun parseLanguageRow(row: JsonElement, sectionType: Int?): Pair<Long?, String>? {
        if (!row.isJsonArray) return null
        val array = row.asJsonArray
        if (array.size() == 0) return null to ""
        val first = array[0]
        val time = if (array.size() == 2 && first.isJsonPrimitive &&
            first.asJsonPrimitive.isNumber
        ) {
            first.asLong
        } else {
            null
        }
        if (time != null) {
            val second = array[1]
            val text = if (second.isJsonPrimitive && second.asJsonPrimitive.isString) {
                second.asString
            } else {
                ""
            }
            return time to text
        }
        val parts = array.map { item ->
            when {
                item.isJsonNull -> ""
                item.isJsonPrimitive && item.asJsonPrimitive.isString -> item.asString
                item.isJsonPrimitive -> item.asJsonPrimitive.toString()
                else -> item.toString()
            }
        }
        val text = if (sectionType == 0) {
            parts.joinToString("").trim()
        } else {
            parts.map { it.trim() }.filter { it.isNotEmpty() }
                .joinToString(" ").trim()
        }
        return null to text
    }

    private fun mergeVariants(lines: List<LyricLine>, variants: Variants): List<LyricLine> {
        if (variants.isEmpty) return lines
        val indexedTranslations = indexedVariants(lines, variants.translation)
        val indexedRomanizations = indexedVariants(lines, variants.romanization)
        return lines.mapIndexed { index, line ->
            val trans = line.translation
                ?: variants.translation.byTime[line.timeMs]
                ?: nearestVariant(line.timeMs, variants.translation.byTime)
                ?: indexedTranslations[index]
            val roma = line.romanization
                ?: variants.romanization.byTime[line.timeMs]
                ?: nearestVariant(line.timeMs, variants.romanization.byTime)
                ?: indexedRomanizations[index]
            line.copy(translation = trans, romanization = roma)
        }
    }

    private fun indexedVariants(
        lines: List<LyricLine>,
        variant: TimedVariant,
    ): Map<Int, String> {
        if (variant.byIndex.isEmpty()) return emptyMap()
        if (variant.byIndex.size == lines.size) {
            val result = mutableMapOf<Int, String>()
            for (i in lines.indices) {
                val text = variant.byIndex[i].trim()
                if (text.isEmpty() || isVariantHeaderRow(text) ||
                    sameLyricText(lines[i].text, text)
                ) {
                    continue
                }
                result[i] = text
            }
            return result
        }
        val padded = variant.byIndex.map { it.trim() }
            .filter { !isVariantHeaderRow(it) }
        if (padded.size == lines.size) {
            val result = mutableMapOf<Int, String>()
            for (i in lines.indices) {
                val text = padded[i]
                if (text.isEmpty() || sameLyricText(lines[i].text, text)) continue
                result[i] = text
            }
            return result
        }
        val rows = padded.filter { it.isNotEmpty() }
        if (rows.isEmpty() || lines.isEmpty()) return emptyMap()
        val aligned = alignVariantRowsToLines(rows, lines)
        if (aligned != null) {
            val result = mutableMapOf<Int, String>()
            for ((lineIndex, rowIndex) in aligned) {
                if (sameLyricText(lines[lineIndex].text, rows[rowIndex])) continue
                result[lineIndex] = rows[rowIndex]
            }
            return result
        }
        val result = mutableMapOf<Int, String>()
        val leadingEmpty = padded.takeWhile { it.isEmpty() }.size
        val offset = if (leadingEmpty > 0) {
            0
        } else {
            (lines.size - padded.size).coerceIn(0, lines.size)
        }
        for (i in padded.indices) {
            val lineIndex = i + offset
            if (lineIndex >= lines.size) break
            val text = padded[i]
            if (text.isEmpty() || sameLyricText(lines[lineIndex].text, text)) continue
            result[lineIndex] = text
        }
        return result
    }

    /** Needleman-Wunsch 全局对齐（原版 _alignVariantRowsToLines 逐行）。 */
    private fun alignVariantRowsToLines(
        rows: List<String>,
        lines: List<LyricLine>,
    ): Map<Int, Int>? {
        val rowCount = rows.size
        val lineCount = lines.size
        val linesWithHan = lines.count { hasHan(it.text) }
        val rowsWithHan = rows.count { hasHan(it) }
        val penalizeLatinOnly = lineCount > linesWithHan && rowsWithHan <= linesWithHan
        val scores = Array(rowCount) { IntArray(lineCount) }
        var anchorPairs = 0
        for (r in 0 until rowCount) {
            for (l in 0 until lineCount) {
                val score = variantPairScore(rows[r], lines[l].text, penalizeLatinOnly)
                scores[r][l] = score
                if (score > 0) anchorPairs++
            }
        }
        if (anchorPairs < 1) return null
        val gapPenalty = -1
        val dp = Array(rowCount + 1) { IntArray(lineCount + 1) }
        for (i in 1..rowCount) dp[i][0] = i * gapPenalty
        for (j in 1..lineCount) dp[0][j] = j * gapPenalty
        for (i in 1..rowCount) {
            for (j in 1..lineCount) {
                val diagonal = dp[i - 1][j - 1] + scores[i - 1][j - 1]
                val skipRow = dp[i - 1][j] + gapPenalty
                val skipLine = dp[i][j - 1] + gapPenalty
                dp[i][j] = maxOf(diagonal, skipRow, skipLine)
            }
        }
        val pairs = mutableMapOf<Int, Int>()
        var i = rowCount
        var j = lineCount
        while (i > 0 && j > 0) {
            when {
                dp[i][j] == dp[i - 1][j - 1] + scores[i - 1][j - 1] -> {
                    pairs[j - 1] = i - 1
                    i--
                    j--
                }
                dp[i][j] == dp[i - 1][j] + gapPenalty -> i--
                else -> j--
            }
        }
        return pairs
    }

    private fun variantPairScore(
        rowText: String,
        lineText: String,
        penalizeLatinOnly: Boolean,
    ): Int {
        val compactRow = compactLyricText(rowText)
        val compactLine = compactLyricText(lineText)
        if (compactRow.isNotEmpty() && compactRow == compactLine) return 3
        val anchors = latinAnchors(lineText)
        if (anchors.isNotEmpty()) {
            val rowLower = rowText.lowercase().replace(" ", "")
            if (anchors.all { rowLower.contains(it) }) return 2
        }
        if (penalizeLatinOnly && !hasHan(lineText)) return -1
        return 0
    }

    private fun hasHan(text: String): Boolean = text.any { isHan(it.code) }

    private fun latinAnchors(text: String): List<String> =
        LATIN_ANCHOR.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 4 }
            .toList()

    private fun sameLyricText(a: String, b: String): Boolean =
        compactLyricText(a) == compactLyricText(b)

    private fun isVariantHeaderRow(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.contains("谐音标注") ||
            (trimmed.contains("著作权") && trimmed.contains("享有"))
    }

    private fun compactLyricText(text: String): String {
        val builder = StringBuilder()
        for (ch in text.lowercase()) {
            val code = ch.code
            if (isHan(code) || isKana(code) || isHangul(code) || isLatin(code) ||
                code in 0x30..0x39
            ) {
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    private fun isHan(code: Int): Boolean =
        code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAFF

    private fun isKana(code: Int): Boolean =
        code in 0x3040..0x30FF || code in 0x31F0..0x31FF

    private fun isHangul(code: Int): Boolean =
        code in 0x1100..0x11FF || code in 0x3130..0x318F || code in 0xAC00..0xD7AF

    private fun isLatin(code: Int): Boolean =
        code in 0x41..0x5A || code in 0x61..0x7A

    private fun nearestVariant(timeMs: Long, variants: Map<Long, String>): String? {
        var bestDistance = Long.MAX_VALUE
        var bestText: String? = null
        for ((key, value) in variants) {
            val distance = abs(key - timeMs)
            if (distance < bestDistance && distance <= 250) {
                bestDistance = distance
                bestText = value
            }
        }
        return bestText
    }

    // ------------------------------------------------------------ 取行/进度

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

    /**
     * 当前行文本。KRC 行 duration 已过且下一行未到 = 间奏空档，返回 null
     * （蓝牙/通知恢复歌名）；LRC 无 duration 时沿用上一行（原版口径）。
     */
    fun lineAt(lines: List<LyricLine>, positionMs: Long): String? {
        val index = indexAt(lines, positionMs)
        val line = lines.getOrNull(index) ?: return null
        if (line.durationMs > 0 && positionMs > line.timeMs + line.durationMs) {
            val next = lines.getOrNull(index + 1)
            if (next == null || positionMs < next.timeMs) return null
        }
        return line.text
    }

    /**
     * 当前行已唱比例 0..1（逐字高亮线性跟随，v14 动效节 spatial slow +
     * 逐字线性）。有逐字时间按字时长加权；无逐字按行 duration 或下一行
     * 起点线性推进；都无则整行已唱返回 1。
     */
    fun sungFraction(line: LyricLine, positionMs: Long, nextTimeMs: Long? = null): Float {
        if (positionMs <= line.timeMs) return 0f
        if (line.words.isNotEmpty()) {
            val totalChars = line.words.sumOf { it.text.length }.coerceAtLeast(1)
            var sung = 0f
            for (word in line.words) {
                val wordFraction = when {
                    positionMs <= word.timeMs -> 0f
                    word.durationMs <= 0 -> 1f
                    else -> ((positionMs - word.timeMs).toFloat() / word.durationMs)
                        .coerceIn(0f, 1f)
                }
                sung += wordFraction * word.text.length
            }
            return (sung / totalChars).coerceIn(0f, 1f)
        }
        val endMs = when {
            line.durationMs > 0 -> line.timeMs + line.durationMs
            nextTimeMs != null && nextTimeMs > line.timeMs -> nextTimeMs
            else -> return 1f
        }
        return ((positionMs - line.timeMs).toFloat() / (endMs - line.timeMs))
            .coerceIn(0f, 1f)
    }

    /**
     * 当前行已唱字符数（逐字高亮落点）：有逐字时间按字逐个推进
     * （字内按时长比例折算字符），无逐字按 sungFraction 线性折算。
     */
    fun sungCharCount(line: LyricLine, positionMs: Long, nextTimeMs: Long? = null): Int {
        if (positionMs <= line.timeMs) return 0
        if (line.words.isEmpty()) {
            return (line.text.length * sungFraction(line, positionMs, nextTimeMs))
                .toInt().coerceIn(0, line.text.length)
        }
        var sung = 0f
        for (word in line.words) {
            val wordFraction = when {
                positionMs <= word.timeMs -> 0f
                word.durationMs <= 0 -> 1f
                else -> ((positionMs - word.timeMs).toFloat() / word.durationMs)
                    .coerceIn(0f, 1f)
            }
            sung += wordFraction * word.text.length
        }
        return sung.toInt().coerceIn(0, line.text.length)
    }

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
    /**
     * player_controller.lyrics.dart _bluetoothLyricLead = 400ms。
     * 单源：数值只在 docs/contract.json / Contract.BLUETOOTH_LYRIC_LEAD_MS，
     * 此处别名引用，不再双写（A 段门禁查使用，防双源漂移）。
     */
    val BLUETOOTH_LEAD_MS: Long = Contract.BLUETOOTH_LYRIC_LEAD_MS.toLong()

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
            LyricParser.lineAt(lines, positionMs + BLUETOOTH_LEAD_MS)
                ?.takeIf { it.isNotEmpty() }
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
