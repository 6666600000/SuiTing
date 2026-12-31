// 规格出处（逐行对原版，参数注出处）：
// - rust/src/services/song.rs get_play_url / normalize_quality（/v5/url，V5 签名，
//   router trackercdn.kugou.com，dfid 缺失随机 24 位 specific_dfid）
// - rust/src/services/search.rs search_raw（/v3/search/song，complexsearch router）
// - rust/src/services/lyric.rs search_lyric / get_lyric（lyrics.kugou.com，
//   decode 分支：fmt=lrc 或 contenttype!=0 走 base64 utf8，否则 KRC decode_lyrics）
// - lib/models/song.dart AudioQuality（standard=128/high=320/lossless=flac）
// - lib/services/music_api_song.dart songUrl（album_audio_id 必须纯数字才下发）
// - lib/services/music_api_lyric.dart 候选字段别名与 hash→关键字兜底顺序
// 错误码露出不吞：失败走 KgApiResult.Failure（status/errorCode 原样）。
package com.suiting.car.kugou.api

import com.google.gson.JsonElement
import com.suiting.car.kugou.KgClient
import com.suiting.car.kugou.KgCrypto
import com.suiting.car.kugou.KgRequest
import com.suiting.car.kugou.PlayUrlData
import com.suiting.car.kugou.SearchResultData
import com.suiting.car.kugou.SignatureType
import com.suiting.car.kugou.SongInfo
import java.util.Base64

/** song.dart AudioQuality 三档：apiValue/label/badge 逐字。 */
enum class AudioQuality(val apiValue: String, val label: String, val badge: String) {
    Standard("128", "标准音质", "128K"),
    High("320", "高品音质", "320K"),
    Lossless("flac", "无损音质", "FLAC"),
    ;

    /** player_logic.dart nextLowerQuality：取流失败逐档降。 */
    fun nextLower(): AudioQuality? = when (this) {
        Lossless -> High
        High -> Standard
        Standard -> null
    }

    companion object {
        fun fromApiValue(value: String?): AudioQuality =
            entries.firstOrNull { it.apiValue == value } ?: Standard
    }
}

object SongApi {
    /** song.rs MAGIC_QUALITIES。 */
    private val MAGIC_QUALITIES = setOf("piano", "acappella", "subwoofer", "ancient", "dj", "surnay")

    /** song.rs normalize_quality：magic_* 前缀 / 空缺省 128。 */
    fun normalizeQuality(quality: String?): String = when {
        quality != null && quality in MAGIC_QUALITIES -> "magic_$quality"
        !quality.isNullOrEmpty() -> quality
        else -> "128"
    }

    /**
     * song.rs get_play_url 请求构造（参数逐字，单测对拍 prepare 注入结果）。
     * dfid：session.dfid 空/占位时 random_string(24) specific_dfid。
     * album_audio_id 纯数字守卫（music_api_song.dart）：非数字按缺失传 "0"。
     */
    fun buildPlayUrlRequest(
        song: SongInfo,
        quality: AudioQuality,
        sessionDfid: String,
        freePart: Boolean = false,
    ): KgRequest {
        val dfid = if (sessionDfid.isBlank() || sessionDfid == "-") {
            KgCrypto.randomString(24)
        } else {
            sessionDfid
        }
        val albumAudioId = song.albumAudioId.takeIf { it.matches(Regex("^\\d+$")) } ?: "0"
        return KgRequest.get("/v5/url")
            .param("album_id", song.albumId.ifEmpty { "0" })
            .param("area_code", "1")
            .param("hash", song.hash.lowercase())
            .param("ssa_flag", "is_fromtrack")
            .param("version", "11430")
            .param("page_id", "967177915")
            .param("quality", normalizeQuality(quality.apiValue))
            .param("album_audio_id", albumAudioId)
            .param("behavior", "play")
            .param("pid", "411")
            .param("cmd", "26")
            .param("pidversion", "3001")
            .param("IsFreePart", if (freePart) "1" else "0")
            .param("ppage_id", "356753938,823673182,967485191")
            .param("cdnBackup", "1")
            .param("module", "")
            .param("clientver", "11430")
            .router("trackercdn.kugou.com")
            .signatureType(SignatureType.V5)
            .specificDfid(dfid)
    }

    /** 取播放地址。成功须 urls 非空；VIP/专辑购买/错误码原样露出。 */
    suspend fun getPlayUrl(
        client: KgClient,
        song: SongInfo,
        quality: AudioQuality,
    ): KgApiResult<PlayUrlData> {
        val root = client.send {
            buildPlayUrlRequest(song, quality, client.session.dfid)
        }
        return parsePlayUrl(root)
    }

    fun parsePlayUrl(root: JsonElement): KgApiResult<PlayUrlData> {
        val payload = payloadOf(root)
        val data = PlayUrlData.fromJson(payload)
        if (data.isSuccess) return KgApiResult.Success(data)
        return KgApiResult.Failure(
            status = longField(root, "status") ?: longField(payload, "status"),
            errorCode = errorCodeOf(root, payload),
            root = root,
        )
    }

    /** search.rs search_raw(song)：/v3/search/song 参数逐字。 */
    fun buildSearchRequest(keyword: String, page: Long = 1, pageSize: Long = 30): KgRequest =
        KgRequest.get("/v3/search/song")
            .param("keyword", keyword)
            .param("page", page.toString())
            .param("pagesize", pageSize.toString())
            .param("platform", "AndroidFilter")
            .param("iscorrection", "1")
            .router("complexsearch.kugou.com")
            .signatureType(SignatureType.Default)

    suspend fun searchSongs(
        client: KgClient,
        keyword: String,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<SearchResultData> {
        val root = client.send { buildSearchRequest(keyword, page, pageSize) }
        return parseSearch(root)
    }

    fun parseSearch(root: JsonElement): KgApiResult<SearchResultData> {
        val payload = payloadOf(root)
        val data = SearchResultData.fromJson(payload)
        val errorCode = errorCodeOf(root, payload)
        if (data.songs.isEmpty() && errorCode != null && errorCode != 0L) {
            return KgApiResult.Failure(longField(root, "status"), errorCode, root)
        }
        return KgApiResult.Success(data)
    }

    // ---------------------------------------------------------------- 歌词

    /** lyric.rs LYRIC_HOST。 */
    const val LYRIC_HOST = "https://lyrics.kugou.com"

    data class LyricCandidate(val id: String, val accessKey: String)

    /** lyric.rs search_lyric 参数逐字。 */
    fun buildLyricSearchRequest(
        hash: String?,
        albumAudioId: String?,
        keyword: String?,
    ): KgRequest = KgRequest.get("/v1/search")
        .baseUrl(LYRIC_HOST)
        .param("album_audio_id", albumAudioId?.takeIf { it.matches(Regex("^\\d+$")) } ?: "0")
        .param("duration", "0")
        .param("hash", hash ?: "")
        .param("keyword", keyword ?: "")
        .param("lrctxt", "1")
        .param("man", "no")
        .signatureType(SignatureType.Default)

    /** lyric.rs get_lyric 参数逐字。 */
    fun buildLyricDownloadRequest(id: String, accessKey: String, fmt: String): KgRequest =
        KgRequest.get("/download")
            .baseUrl(LYRIC_HOST)
            .param("ver", "1")
            .param("client", "android")
            .param("id", id)
            .param("accesskey", accessKey)
            .param("fmt", fmt)
            .param("charset", "utf8")
            .signatureType(SignatureType.Default)

    /**
     * music_api_lyric.dart 顺序：hash+album_audio_id 精确 →「歌手 歌名」关键字兜底；
     * 候选 id/accesskey 字段别名递归查找；格式 krc 优先、空则 lrc。
     * 返回解码后歌词文本（KRC 明文或 LRC），无歌词返回 null（不抛错打断播放）。
     */
    suspend fun fetchLyricText(client: KgClient, song: SongInfo): String? {
        var candidate: LyricCandidate? = null
        if (song.hash.isNotEmpty()) {
            val root = client.send {
                buildLyricSearchRequest(song.hash, song.albumAudioId, null)
            }
            candidate = findLyricCandidate(root)
        }
        if (candidate == null) {
            val keywords = "${song.singer} ${song.name}".trim()
            if (keywords.isNotEmpty()) {
                candidate = runCatching {
                    findLyricCandidate(client.send { buildLyricSearchRequest(null, null, keywords) })
                }.getOrNull()
            }
        }
        val found = candidate ?: return null
        for (fmt in listOf("krc", "lrc")) {
            val text = runCatching {
                val root = client.send {
                    buildLyricDownloadRequest(found.id, found.accessKey, fmt)
                }
                decodeLyricResponse(root, fmt)
            }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    /** music_api_lyric.dart _findLyricCandidate：根直查 + 容器键递归。 */
    fun findLyricCandidate(root: JsonElement?): LyricCandidate? {
        if (root == null || root.isJsonNull) return null
        if (root.isJsonArray) {
            for (item in root.asJsonArray) findLyricCandidate(item)?.let { return it }
            return null
        }
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject
        val id = listOf("id", "lyrics_id", "lyric_id", "lyricid")
            .firstNotNullOfOrNull { stringField(obj.get(it)) }
        val key = listOf("accesskey", "access_key", "accessKey")
            .firstNotNullOfOrNull { stringField(obj.get(it)) }
        if (!id.isNullOrEmpty() && !key.isNullOrEmpty()) return LyricCandidate(id, key)
        for (container in listOf("candidates", "candidate", "list", "lyrics", "items", "info", "data")) {
            findLyricCandidate(obj.get(container))?.let { return it }
        }
        return null
    }

    /**
     * lyric.rs get_lyric decode 分支：content 为空→null；
     * fmt=lrc 或 contenttype!=0 → base64 utf8；否则 KRC decode_lyrics。
     */
    fun decodeLyricResponse(root: JsonElement, fmt: String): String? {
        val payload = payloadOf(root)
        val content = stringField(payload.fieldOrNull("content")) ?: return null
        if (content.isEmpty()) return null
        val contentType = longField(payload, "contenttype") ?: 0L
        return if (fmt == "lrc" || contentType != 0L) {
            runCatching { String(Base64.getDecoder().decode(content), Charsets.UTF_8) }.getOrNull()
        } else {
            KgCrypto.decodeLyrics(content)
        }
    }

    // ---------------------------------------------------------------- 解析工具

    private fun JsonElement?.fieldOrNull(name: String): JsonElement? =
        if (this != null && isJsonObject) asJsonObject.get(name) else null

    private fun payloadOf(root: JsonElement): JsonElement {
        val data = root.fieldOrNull("data")
        return if (data != null && data.isJsonObject) data else root
    }

    private fun stringField(el: JsonElement?): String? {
        if (el == null || el.isJsonNull || !el.isJsonPrimitive) return null
        val p = el.asJsonPrimitive
        return when {
            p.isString -> p.asString
            p.isNumber -> p.asNumber.toString()
            else -> null
        }
    }

    private fun longField(root: JsonElement, name: String): Long? {
        val el = root.fieldOrNull(name) ?: return null
        if (!el.isJsonPrimitive) return null
        val p = el.asJsonPrimitive
        return when {
            p.isNumber -> p.asNumber.toString().toLongOrNull()
            p.isString -> p.asString.trim().toLongOrNull()
            else -> null
        }
    }

    private fun errorCodeOf(root: JsonElement, payload: JsonElement): Long? =
        listOf("err_code", "error_code", "errcode", "errorCode", "errCode")
            .firstNotNullOfOrNull { longField(root, it) ?: longField(payload, it) }
}
