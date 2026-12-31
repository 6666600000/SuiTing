// 批3 内容模型与响应解析。规格出处（逐字段对原版 Dart 解析层）：
// - lib/models/playlist.dart PlaylistSummary 各工厂 / PlaylistTag(Group) /
//   ArtistDetail / DailyRecommend / ArtistAlbum / formatPlaylistPlayCount
// - lib/models/song.dart Song.fromSearch/fromTopSong/fromTopCard/fromDaily/
//   fromPersonalFm/fromPlaylist/fromArtistAudio/fromFm/fromAlbum/fromRank、
//   parseArtists、cleanSongTitle
// - lib/models/fm.dart FmStation/FmClassGroup/FmSongPage/FmImage
// - lib/models/search_rank.dart SearchHot*/SearchArtistResult/SearchAlbumResult/
//   RankCategory/RankPreviewSong
// - lib/models/recommend_card.dart RecommendedSongCard
// - lib/models/model_parsing.dart asString/asInt/asList/asMap/normalizeImageUrl
// transport 已把成功响应的 data 提升为根（api_response.rs），解析函数同时
// 兼容未提升的 {data:...} 包装与失败信封（错误码由 ContentApi 先行判定）。
package com.suiting.car.kugou

import com.google.gson.JsonElement

// ---------------------------------------------------------------- JSON 工具

/** model_parsing.dart asString：null→null，其余 toString trim，空→null。 */
internal fun JsonElement?.asStr(): String? {
    if (this == null || isJsonNull) return null
    val text = if (isJsonPrimitive) {
        val p = asJsonPrimitive
        when {
            p.isString -> p.asString
            p.isNumber -> p.asNumber.toString()
            p.isBoolean -> p.asBoolean.toString()
            else -> return null
        }
    } else {
        return null
    }
    return text.trim().ifEmpty { null }
}

/** model_parsing.dart asInt：int 直取，其余按字符串 parse（浮点字符串失败→null）。 */
internal fun JsonElement?.asLongOrNull2(): Long? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    val p = asJsonPrimitive
    return when {
        p.isNumber -> p.asNumber.toString().toLongOrNull()
            ?: p.asNumber.toString().toDoubleOrNull()?.toLong()
        p.isString -> p.asString.trim().toLongOrNull()
        else -> null
    }
}

internal fun JsonElement?.obj(): JsonElement? =
    if (this != null && isJsonObject) this else null

internal fun JsonElement?.f(name: String): JsonElement? =
    if (this != null && isJsonObject) asJsonObject.get(name) else null

internal fun JsonElement?.str(vararg names: String): String? =
    names.firstNotNullOfOrNull { f(it).asStr() }

internal fun JsonElement?.lng(vararg names: String): Long? =
    names.firstNotNullOfOrNull { f(it).asLongOrNull2() }

internal fun JsonElement?.arr(): List<JsonElement> =
    if (this != null && isJsonArray) asJsonArray.toList() else emptyList()

internal fun JsonElement?.objList(): List<JsonElement> = arr().filter { it.isJsonObject }

/** music_api.dart _firstListValue：深度优先找第一个数组。 */
internal fun firstListValue(el: JsonElement?): List<JsonElement>? {
    if (el == null || el.isJsonNull) return null
    if (el.isJsonArray) return el.arr()
    if (el.isJsonObject) {
        for ((_, value) in el.asJsonObject.entrySet()) {
            if (value.isJsonArray) return value.arr()
            if (value.isJsonObject) firstListValue(value)?.let { return it }
        }
    }
    return null
}

/**
 * 按 Dart 各域方法的取表顺序找列表：根数组 → 根上 keys → data 数组 →
 * data 对象上 keys →（可选）_firstListValue 兜底。
 */
internal fun pickList(
    root: JsonElement,
    keys: List<String>,
    firstListFallback: Boolean = false,
): List<JsonElement> {
    if (root.isJsonArray) return root.arr()
    for (key in keys) {
        val v = root.f(key)
        if (v != null && v.isJsonArray) return v.arr()
    }
    val data = root.f("data")
    if (data != null && data.isJsonArray) return data.arr()
    if (data != null && data.isJsonObject) {
        for (key in keys) {
            val v = data.f(key)
            if (v != null && v.isJsonArray) return v.arr()
        }
    }
    if (firstListFallback) firstListValue(root)?.let { return it }
    return emptyList()
}

/** model_parsing.dart normalizeImageUrl：{size}→800，kugou 域 480 档升 800。 */
fun normalizeImageUrl(url: String?, size: Int = 800): String? {
    if (url.isNullOrEmpty()) return null
    var result = url
        .replace("{size}", size.toString())
        .replace("{SIZE}", size.toString())
        .replace("/{size}/", "/$size/")
        .replace("/{SIZE}/", "/$size/")
    if (size == 800) {
        result = Regex("""^(https?://[^/]*kugou\.com/(?:[^/]+/)?)480(/)""")
            .replace(result) { m -> "${m.groupValues[1]}800${m.groupValues[2]}" }
    }
    return result
}

/** playlist.dart formatPlaylistPlayCount：5970.7万播放 / 1.2亿播放 / 123播放。 */
fun formatPlaylistPlayCount(count: Long?): String {
    if (count == null || count <= 0) return ""
    return when {
        count >= 100_000_000 -> "${"%.1f".format(count / 100_000_000.0)}亿播放"
        count >= 10_000 -> "${"%.1f".format(count / 10_000.0)}万播放"
        else -> "${count}播放"
    }
}

/** playlist.dart positivePlayCount：0 视为无数据。 */
internal fun positivePlayCount(value: Long?): Long? =
    if (value == null || value <= 0) null else value

/** playlist.dart _parseFormattedPlayCount：1724.4万 / 1.2亿 / 纯数字 → 整数。 */
internal fun parseFormattedPlayCount(el: JsonElement?): Long? {
    el.asLongOrNull2()?.let { return it }
    val text = el.asStr() ?: return null
    val match = Regex("""^([\d.]+)\s*(亿|万)?$""").matchEntire(text) ?: return null
    val number = match.groupValues[1].toDoubleOrNull() ?: return null
    val factor = when (match.groupValues[2]) {
        "亿" -> 100_000_000.0
        "万" -> 10_000.0
        else -> 1.0
    }
    return Math.round(number * factor)
}

// ---------------------------------------------------------------- 歌名清洗

/** song.dart cleanSongTitle：剥离与歌手匹配的「歌手 - 」前缀，不匹配保留原名。 */
fun cleanSongTitle(rawTitle: String?, artist: String?, artists: List<SingerLite>): String {
    if (rawTitle == null) return "未知歌曲"
    val trimmed = rawTitle.trim()
    if (trimmed.isEmpty()) return "未知歌曲"
    val match = Regex("""\s+[-–—]\s+""").find(trimmed) ?: return trimmed
    val prefix = trimmed.substring(0, match.range.first).trim()
    val suffix = trimmed.substring(match.range.last + 1).trim()
    if (suffix.isEmpty() || prefix.isEmpty()) return trimmed
    val cleanArtist = artist?.trim()
    if (cleanArtist.isNullOrEmpty() || cleanArtist == "未知艺人" || cleanArtist == "群星") {
        return suffix
    }
    val prefixNorm = prefix.lowercase()
    val artistNorm = cleanArtist.lowercase()
    if (prefixNorm == artistNorm) return suffix
    fun normArtists(s: String): String =
        s.lowercase().split(Regex("""[/、\\,，&+]|\s+"""))
            .map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
    if (normArtists(prefix) == normArtists(cleanArtist)) return suffix
    if (artists.any { it.name.trim().lowercase() == prefixNorm }) return suffix
    val subArtists = cleanArtist.split(Regex("""[/、\\,，&+]"""))
        .map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    if (prefixNorm in subArtists) return suffix
    val prefixSub = prefix.split(Regex("""[/、\\,，&+]"""))
        .map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    if (prefixSub.isNotEmpty() && prefixSub.all { artistNorm.contains(it) }) return suffix
    return trimmed
}

/** song.dart parseArtists：singerinfo/authors/author/singers/Singers + 根兜底。 */
internal fun parseArtists(json: JsonElement?, fallbackName: String?): List<SingerLite> {
    val artists = mutableListOf<SingerLite>()
    fun addFromMap(item: JsonElement?) {
        val id = item.str(
            "id", "author_id", "AuthorID", "AuthorId", "singerid", "singer_id",
            "SingerId", "SingerID", "singer_id_new", "encode_singer_id",
            "singerId", "authorId",
        ) ?: return
        val name = item.str(
            "name", "author_name", "SingerName", "singername", "singer_name",
            "singerName", "authorName",
        ) ?: return
        if (artists.any { it.id == id }) return
        artists += SingerLite(
            id = id,
            name = name,
            singerPic = normalizeImageUrl(item.str("sizable_avatar", "avatar")) ?: "",
        )
    }
    for (key in listOf("singerinfo", "authors", "author", "singers", "Singers")) {
        val value = json.f(key)
        when {
            value != null && value.isJsonArray -> value.objList().forEach(::addFromMap)
            value != null && value.isJsonObject -> addFromMap(value)
        }
    }
    addFromMap(json)
    if (artists.isEmpty() && !fallbackName.isNullOrEmpty()) {
        fallbackName.split(Regex("""\s*[/、,，&]\s*"""))
            .map { it.trim() }.filter { it.isNotEmpty() }
            .forEach { artists += SingerLite(id = "", name = it) }
    }
    return artists
}

private fun durationSecFromMs(el: JsonElement?): Long =
    el.asLongOrNull2()?.let { it / 1000 } ?: 0

private fun durationSecFromSec(el: JsonElement?): Long = el.asLongOrNull2() ?: 0

/** model_parsing.dart durationFromTopCardSeconds：带小数秒 → 秒（四舍五入到毫秒再取秒）。 */
private fun durationSecFromDecimalSec(el: JsonElement?): Long {
    if (el == null || el.isJsonNull || !el.isJsonPrimitive) return 0
    val p = el.asJsonPrimitive
    val seconds = when {
        p.isNumber -> p.asDouble
        p.isString -> p.asString.trim().toDoubleOrNull()
        else -> null
    } ?: return 0
    return Math.round(seconds * 1000) / 1000
}

// ---------------------------------------------------------------- 歌曲解析
// SongInfo.duration 单位秒（批2 口径）；Dart Duration 毫秒在此折算。

/** song.dart Song.fromSearch（OriSongName+Suffix 优先）。 */
fun songFromSearch(json: JsonElement): SongInfo {
    val songId = json.str("MixSongID", "mixsongid", "songid", "audio_id", "fileid")
    val hash = json.str("FileHash", "hash", "hash_320", "hash_flac") ?: ""
    val artists = parseArtists(
        json,
        fallbackName = json.str("SingerName", "author_name", "singername", "singer_name"),
    )
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty {
        json.str("SingerName", "author_name", "singername", "singer_name") ?: "未知艺人"
    }
    val oriSongName = json.str("OriSongName")
    val suffix = json.str("Suffix") ?: ""
    val oriTitle = oriSongName?.let { if (suffix.isNotEmpty()) "$it $suffix" else it }
    val fallbackRaw = json.str("songname", "SongName", "FileName", "name", "audio_name")
        ?: "未知歌曲"
    val title = oriTitle ?: cleanSongTitle(fallbackRaw, resolvedArtist, artists)
    val duration = listOf(
        durationSecFromSec(json.f("Duration")),
        durationSecFromMs(json.f("timelen")),
        durationSecFromSec(json.f("time_length")),
        durationSecFromSec(json.f("duration")),
    ).firstOrNull { it > 0 } ?: 0
    return SongInfo(
        hash = hash,
        name = title,
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("AlbumID", "album_id") ?: "",
        albumName = json.str("AlbumName", "album_name") ?: "",
        duration = duration,
        image = normalizeImageUrl(json.str("Image", "sizable_cover", "img")) ?: "",
        albumAudioId = songId ?: "",
        id = songId ?: hash,
    )
}

/** song.dart Song.fromTopSong（新歌速递）。 */
fun songFromTopSong(json: JsonElement): SongInfo {
    val hash = json.str("hash", "hash_320", "hash_flac") ?: ""
    val audioId = json.str("audio_id", "album_audio_id")
    val author = json.str("author_name") ?: "未知艺人"
    val artists = parseArtists(json, fallbackName = author)
    val rawTitle = json.str("songname", "filename") ?: "未知歌曲"
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, author, artists),
        singer = author,
        singers = artists,
        albumId = json.str("album_id") ?: "",
        albumName = json.str("album_name") ?: "",
        duration = durationSecFromMs(json.f("timelength")),
        image = normalizeImageUrl(json.str("album_sizable_cover")) ?: "",
        albumAudioId = json.str("album_audio_id") ?: "",
        id = audioId ?: hash,
    )
}

/** song.dart Song.fromTopCard（首页推荐歌曲卡）。 */
fun songFromTopCard(json: JsonElement): SongInfo {
    val songId = json.str("songid")
    val mixSongId = json.str("mixsongid")
    val authorName = json.str("author_name")
    val artists = parseArtists(json, fallbackName = authorName)
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty { authorName ?: "未知艺人" }
    val rawTitle = json.str("songname") ?: "未知歌曲"
    val hash = json.str("hash") ?: ""
    val duration = listOf(
        durationSecFromDecimalSec(json.f("time_length")),
        durationSecFromSec(json.f("time_length")),
        durationSecFromMs(json.f("timelen")),
    ).firstOrNull { it > 0 } ?: 0
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: "",
        albumName = json.str("album_name") ?: "",
        duration = duration,
        image = normalizeImageUrl(json.str("sizable_cover")) ?: "",
        albumAudioId = json.str("album_audio_id") ?: mixSongId ?: songId ?: "",
        id = mixSongId ?: songId ?: hash,
    )
}

/** song.dart Song.fromDaily（每日推荐）。 */
fun songFromDaily(json: JsonElement): SongInfo {
    val songId = json.str("songid", "audio_id")
    val artists = parseArtists(json, fallbackName = json.str("author_name"))
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty { json.str("author_name") ?: "未知艺人" }
    val rawTitle = json.str("songname", "audio_name") ?: "未知歌曲"
    val hash = json.str("hash", "hash_320", "hash_flac") ?: ""
    val duration = listOf(
        durationSecFromDecimalSec(json.f("time_length")),
        durationSecFromSec(json.f("time_length")),
        durationSecFromMs(json.f("timelen")),
        durationSecFromMs(json.f("timelength")),
    ).firstOrNull { it > 0 } ?: 0
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: "",
        albumName = json.str("album_name") ?: "",
        duration = duration,
        image = normalizeImageUrl(json.str("sizable_cover")) ?: "",
        albumAudioId = json.str("album_audio_id") ?: json.str("mixsongid") ?: songId ?: "",
        id = json.str("mixsongid") ?: songId ?: hash,
    )
}

/** song.dart Song.fromPersonalFm（私人 FM）。 */
fun songFromPersonalFm(json: JsonElement): SongInfo {
    val songId = json.str("songid")
    val mixSongId = json.str("mixsongid")
    val hash = json.str("hash") ?: ""
    val authorName = json.str("author_name")
    val artists = parseArtists(json, fallbackName = authorName)
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty { authorName ?: "未知艺人" }
    val rawTitle = json.str("songname", "audio_name", "name") ?: "未知歌曲"
    val transParam = json.f("trans_param")
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: "",
        albumName = json.str("album_name") ?: "",
        duration = durationSecFromSec(json.f("time_length")),
        image = normalizeImageUrl(
            transParam.str("union_cover") ?: json.str("sizable_cover", "cover"),
        ) ?: "",
        albumAudioId = mixSongId ?: songId ?: "",
        id = songId ?: mixSongId ?: hash,
    )
}

/** song.dart Song.fromPlaylist（歌单曲目，含无 hash 下架条目）。 */
fun songFromPlaylist(json: JsonElement): SongInfo {
    val artists = parseArtists(json, fallbackName = null)
    val artist = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artist.ifEmpty { "未知艺人" }
    val albumInfo = json.f("albuminfo").obj()
    val hash = json.str("hash", "hash_320", "hash_flac", "FileHash") ?: ""
    val rawTitle = json.str("name", "audio_name") ?: "未知歌曲"
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: albumInfo.str("album_id", "id") ?: "",
        albumName = albumInfo.str("name", "album_name") ?: json.str("album_name") ?: "",
        duration = durationSecFromMs(json.f("timelen")),
        image = normalizeImageUrl(
            json.str("cover") ?: albumInfo.str("sizable_cover", "cover"),
        ) ?: "",
        albumAudioId = json.str("mixsongid", "album_audio_id", "audio_id") ?: "",
        id = json.str("fileid", "mixsongid") ?: hash,
        // 添加时间防御式解析（自查 C 段）：秒/毫秒归一化，无字段为 null
        addedAtMs = json.lng(
            "add_time", "collect_time", "create_time", "addtime",
        )?.let { raw -> if (raw in 1..9_999_999_999L) raw * 1000 else raw },
    )
}

/** song.dart Song.fromArtistAudio（艺人热门）。 */
fun songFromArtistAudio(json: JsonElement, artistId: String? = null): SongInfo {
    val authorName = json.str("author_name")
    var artists = parseArtists(json, fallbackName = authorName)
    if (!artistId.isNullOrEmpty() && authorName != null && artists.all { it.id.isEmpty() }) {
        artists = listOf(SingerLite(id = artistId, name = authorName))
    }
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty { authorName ?: "未知艺人" }
    val rawTitle = json.str("audio_name", "name") ?: "未知歌曲"
    val transParam = json.f("trans_param")
    val duration = listOf(
        durationSecFromMs(json.f("timelength")),
        durationSecFromMs(json.f("timelen")),
    ).firstOrNull { it > 0 } ?: 0
    return SongInfo(
        hash = json.str("hash") ?: "",
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: "",
        albumName = json.str("album_name") ?: "",
        duration = duration,
        image = normalizeImageUrl(
            transParam.str("union_cover") ?: json.str("sizable_cover", "cover"),
        ) ?: "",
        albumAudioId = json.str("album_audio_id") ?: "",
        id = json.str("album_audio_id", "audio_id", "hash") ?: "",
    )
}

/** song.dart _splitSongDisplayName（FM 的「歌手 - 歌名」展示名拆分）。 */
internal fun splitSongDisplayName(value: String?): Pair<String?, String?> {
    if (value == null) return null to null
    val match = Regex("""\s[-–—]\s""").find(value) ?: return null to value
    val artist = value.substring(0, match.range.first).trim()
    val title = value.substring(match.range.last + 1).trim()
    return (artist.ifEmpty { null }) to (title.ifEmpty { value })
}

/** song.dart Song.fromFm（电台歌曲）。 */
fun songFromFm(json: JsonElement): SongInfo {
    val displayName = json.str("audio_name", "songname", "name")
    val (splitArtist, splitTitle) = splitSongDisplayName(displayName)
    val artists = parseArtists(
        json,
        fallbackName = json.str("author_name", "SingerName") ?: splitArtist,
    )
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty { splitArtist ?: "未知艺人" }
    val rawTitle = splitTitle ?: displayName ?: "未知歌曲"
    val transParam = json.f("trans_param")
    val hash = json.str("hash", "FileHash", "320hash", "hash_320", "hash_flac") ?: ""
    val duration = listOf(
        durationSecFromMs(json.f("time")),
        durationSecFromMs(json.f("320time")),
        durationSecFromMs(json.f("timelen")),
        durationSecFromMs(json.f("timelength")),
    ).firstOrNull { it > 0 } ?: 0
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: "",
        albumName = json.str("album_name") ?: "",
        duration = duration,
        image = normalizeImageUrl(
            transParam.str("union_cover")
                ?: json.str("sizable_cover", "cover", "imgurl"),
        ) ?: "",
        albumAudioId = json.str("album_audio_id", "audio_id", "sid") ?: "",
        id = json.str("album_audio_id", "audio_id", "sid", "hash") ?: "",
    )
}

/** song.dart Song.fromAlbum（专辑曲目 base/audio_info/album_info 嵌套）。 */
fun songFromAlbum(json: JsonElement): SongInfo {
    val base = json.f("base").obj()
    val audioInfo = json.f("audio_info").obj()
    val albumInfo = json.f("album_info").obj()
    val artists = json.f("authors").objList().mapNotNull { item ->
        val name = item.str("author_name") ?: return@mapNotNull null
        SingerLite(id = item.str("author_id") ?: "", name = name)
    }
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty { base.str("author_name") ?: "未知艺人" }
    val rawTitle = base.str("audio_name") ?: "未知歌曲"
    val hash = audioInfo.str("hash") ?: ""
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = base.str("album_id") ?: "",
        albumName = albumInfo.str("album_name") ?: "",
        duration = durationSecFromMs(audioInfo.f("duration")),
        image = normalizeImageUrl(albumInfo.str("cover")) ?: "",
        albumAudioId = base.str("album_audio_id") ?: json.str("album_audio_id") ?: "",
        id = hash.ifEmpty { base.str("album_id") ?: json.str("id") ?: "" },
    )
}

/** song.dart Song.fromRank（排行榜扁平/嵌套两种形态）。 */
fun songFromRank(json: JsonElement): SongInfo {
    val base = json.f("base").obj()
    val audioInfo = json.f("audio_info").obj()
    val albumInfo = json.f("album_info").obj()
    val artists = parseArtists(
        json,
        fallbackName = json.str("singername", "author_name", "singer_name")
            ?: base.str("author_name"),
    )
    val artistName = artists.joinToString(" / ") { it.name }
    val resolvedArtist = artistName.ifEmpty {
        json.str("singername", "author_name") ?: base.str("author_name") ?: "未知艺人"
    }
    val rawTitle = json.str("songname", "filename", "audio_name", "name")
        ?: base.str("audio_name") ?: "未知歌曲"
    val hash = json.str("hash", "hash_320", "hash_flac", "hash_128")
        ?: audioInfo.str("hash", "hash_320", "hash_flac", "hash_128", "hash_high") ?: ""
    val duration = listOf(
        durationSecFromSec(json.f("time_length")),
        durationSecFromMs(json.f("timelen")),
        durationSecFromMs(json.f("timelength")),
        durationSecFromMs(audioInfo.f("duration")),
        durationSecFromMs(audioInfo.f("duration_128")),
        durationSecFromMs(audioInfo.f("duration_320")),
        durationSecFromMs(audioInfo.f("duration_flac")),
        durationSecFromMs(audioInfo.f("duration_high")),
    ).firstOrNull { it > 0 } ?: 0
    return SongInfo(
        hash = hash,
        name = cleanSongTitle(rawTitle, resolvedArtist, artists),
        singer = resolvedArtist,
        singers = artists,
        albumId = json.str("album_id") ?: base.str("album_id") ?: "",
        albumName = json.str("album_name") ?: albumInfo.str("album_name") ?: "",
        duration = duration,
        image = normalizeImageUrl(
            json.str("sizable_cover", "img", "cover")
                ?: albumInfo.str("sizable_cover", "cover"),
        ) ?: "",
        albumAudioId = json.str("album_audio_id")
            ?: audioInfo.str("hash_128", "hash") ?: json.str("hash") ?: "",
        id = json.str("album_audio_id", "audio_id")
            ?: audioInfo.str("hash_128", "hash") ?: json.str("hash") ?: "",
    )
}

// ---------------------------------------------------------------- 歌单

/**
 * playlist.dart PlaylistSummary（批4 补齐账号字段与分类判定，逐行对原版）：
 * type 0=自建 1=收藏；source 1=自建 2=音乐库；listId 数字 id（增删曲目）；
 * musiclibId 收藏专辑的专辑 id。
 */
data class PlaylistSummary(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val songCount: Long? = null,
    val playCount: Long? = null,
    val creatorName: String? = null,
    val intro: String? = null,
    val isDefault: Long? = null,
    val creatorUserId: String? = null,
    val currentUserId: String? = null,
    val sourceGlobalId: String? = null,
    val sourceListId: String? = null,
    val type: Long? = null,
    val source: Long? = null,
    val listId: String? = null,
    val musiclibId: String? = null,
) {
    /** playlist.dart isLikedPlaylist：is_def=2 或标题「我喜欢」。 */
    val isLikedPlaylist: Boolean get() = isDefault == 2L || title.trim() == "我喜欢"

    /** playlist.dart isSystemDefaultCollect：is_def=1「默认收藏」，不可删、一般不展示。 */
    val isSystemDefaultCollect: Boolean
        get() = isDefault == 1L || title.trim() == "默认收藏"

    /** playlist.dart _hasValidMusiclibId：musiclib_id=0 视为无效（issue #56）。 */
    private val hasValidMusiclibId: Boolean
        get() {
            val raw = musiclibId?.trim()
            if (raw.isNullOrEmpty()) return false
            val parsed = raw.toLongOrNull()
            return parsed == null || parsed != 0L
        }

    /**
     * playlist.dart isCollectedAlbum（车机分叉口径）：musiclib_id 有效且
     * list_create_gid 为空才是真专辑收藏；音乐库歌单同时带 gid 不是专辑。
     */
    val isCollectedAlbum: Boolean
        get() {
            if (isLikedPlaylist) return false
            if (hasValidMusiclibId) return sourceGlobalId.isNullOrEmpty()
            if (type == 0L || type == 1L) return false
            if (isDefault == 0L || isDefault == 1L || isDefault == 2L) return false
            if (!sourceGlobalId.isNullOrEmpty()) return false
            return !sourceListId.isNullOrEmpty()
        }

    /** playlist.dart albumId。 */
    val albumId: String?
        get() = when {
            !isCollectedAlbum -> null
            hasValidMusiclibId -> musiclibId
            !sourceListId.isNullOrEmpty() -> sourceListId
            else -> null
        }

    /** playlist.dart isCreatedPlaylist。 */
    val isCreatedPlaylist: Boolean
        get() {
            if (isLikedPlaylist || isCollectedAlbum || isSystemDefaultCollect) return false
            if (type == 0L) return true
            if (type == 1L) return false
            if (!currentUserId.isNullOrEmpty() && !creatorUserId.isNullOrEmpty()) {
                return currentUserId == creatorUserId
            }
            return false
        }

    /** playlist.dart canEditTracks：自建/我喜欢/默认收藏可增删曲目。 */
    val canEditTracks: Boolean
        get() = isLikedPlaylist || isCreatedPlaylist || isSystemDefaultCollect

    /** playlist.dart canDeleteOrUncollect。 */
    val canDeleteOrUncollect: Boolean
        get() = !isLikedPlaylist && !isSystemDefaultCollect &&
            (isCreatedPlaylist || type == 1L || isCollectedAlbum)

    /** 副标题拼播放量（F 方案：无封面角标，播放量进副标题）。 */
    fun subtitleWithPlayCount(): String {
        val parts = listOfNotNull(
            subtitle?.takeIf { it.isNotEmpty() },
            formatPlaylistPlayCount(playCount).takeIf { it.isNotEmpty() },
        )
        return parts.joinToString(" · ")
    }

    companion object {
        /** PlaylistSummary.fromRecommend（/top/playlist special_list）。 */
        fun fromRecommend(json: JsonElement): PlaylistSummary {
            val gid = json.str("global_collection_id")
            return PlaylistSummary(
                id = gid ?: json.str("specialid") ?: "",
                title = json.str("specialname") ?: "未命名歌单",
                subtitle = json.str("nickname", "intro"),
                coverUrl = normalizeImageUrl(json.str("flexible_cover")),
                playCount = positivePlayCount(json.lng("play_count")),
                creatorName = json.str("nickname"),
                intro = json.str("intro"),
                sourceGlobalId = gid,
            )
        }

        /** PlaylistSummary.fromSearch（/search type=special，只认 gid）。 */
        fun fromSearch(json: JsonElement): PlaylistSummary {
            val nickname = json.str("nickname")
            val gid = json.str("gid") ?: ""
            return PlaylistSummary(
                id = gid,
                title = json.str("specialname") ?: "未命名歌单",
                subtitle = nickname,
                coverUrl = normalizeImageUrl(json.str("img")),
                songCount = json.lng("song_count"),
                playCount = positivePlayCount(
                    parseFormattedPlayCount(json.f("total_play_count"))
                        ?: json.lng("play_count"),
                ),
                creatorName = nickname,
                sourceGlobalId = gid.ifEmpty { null },
            )
        }

        /** PlaylistSummary.fromKugouSpecial（getSpecial special_db）。 */
        fun fromKugouSpecial(json: JsonElement): PlaylistSummary {
            val gid = json.str("global_collection_id")
            val nickname = json.str("nickname")
            return PlaylistSummary(
                id = gid ?: json.str("specialid") ?: "",
                title = json.str("specialname") ?: "未命名歌单",
                subtitle = nickname,
                coverUrl = kugouSpecialCoverUrl(json.str("img", "imgurl")),
                songCount = json.lng("songcount", "song_count"),
                playCount = positivePlayCount(
                    parseFormattedPlayCount(json.f("total_play_count"))
                        ?: json.lng("play_count"),
                ),
                creatorName = nickname,
                intro = json.str("intro"),
            )
        }

        /** PlaylistSummary.fromUser（/user/playlist info 条目，字段逐行对原版）。 */
        fun fromUser(json: JsonElement, currentUserId: String? = null): PlaylistSummary {
            val creatorName = json.str("list_create_username")
            val sourceGlobalId = json.str("list_create_gid")
            val sourceListId = json.str("list_create_listid")
            return PlaylistSummary(
                id = sourceGlobalId ?: json.str("global_collection_id")
                    ?: json.str("listid") ?: "",
                title = json.str("name") ?: "我的歌单",
                subtitle = creatorName,
                coverUrl = normalizeImageUrl(json.str("pic")),
                songCount = json.lng("count"),
                isDefault = json.lng("is_def", "is_default"),
                creatorName = creatorName,
                creatorUserId = json.str("list_create_userid"),
                currentUserId = currentUserId,
                sourceGlobalId = sourceGlobalId,
                sourceListId = sourceListId,
                type = json.lng("type"),
                source = json.lng("source"),
                listId = json.str("listid"),
                musiclibId = json.str("musiclib_id"),
            )
        }

        /** PlaylistSummary.fromDetail（/playlist/detail）。 */
        fun fromDetail(json: JsonElement): PlaylistSummary = PlaylistSummary(
            id = json.str("global_collection_id", "listid") ?: "",
            title = json.str("name") ?: "歌单",
            subtitle = json.str("list_create_username", "intro"),
            coverUrl = normalizeImageUrl(json.str("pic")),
            songCount = json.lng("count"),
            playCount = positivePlayCount(
                json.lng("heat")
                    ?: parseFormattedPlayCount(json.f("total_play_count"))
                    ?: json.lng("play_count"),
            ),
            creatorName = json.str("list_create_username"),
            intro = json.str("intro"),
            isDefault = json.lng("is_def", "is_default"),
            creatorUserId = json.str("list_create_userid"),
            sourceGlobalId = json.str("global_collection_id", "list_create_gid"),
            sourceListId = json.str("list_create_listid"),
            type = json.lng("type"),
            source = json.lng("source"),
            listId = json.str("listid"),
            musiclibId = json.str("musiclib_id"),
        )

        /** PlaylistSummary._kugouSpecialCoverUrl：240 档补升 800。 */
        internal fun kugouSpecialCoverUrl(url: String?): String? {
            val normalized = normalizeImageUrl(url) ?: return null
            return Regex("""^(https?://[^/]*(?:kugou|kgimg)\.com/(?:[^/]+/)?)240(/)""")
                .replace(normalized) { m -> "${m.groupValues[1]}800${m.groupValues[2]}" }
        }
    }
}

/** playlist.dart PlaylistTag / PlaylistTagGroup（getSpecial data.tagids）。 */
data class PlaylistTag(val id: String, val name: String) {
    val isAll: Boolean get() = id.isEmpty()

    companion object {
        val ALL = PlaylistTag(id = "", name = "全部")
    }
}

data class PlaylistTagGroup(val name: String, val tags: List<PlaylistTag>)

/** music_api_playlist.dart parseKugouPlaylistTagGroups：保持接口下发顺序。 */
fun parseKugouPlaylistTagGroups(root: JsonElement): List<PlaylistTagGroup> {
    if (root.lng("status") != 1L) return emptyList()
    val tagids = root.f("data").f("tagids").obj() ?: return emptyList()
    val groups = mutableListOf<PlaylistTagGroup>()
    for ((groupName, groupValue) in tagids.asJsonObject.entrySet()) {
        val tags = groupValue.f("data").objList().mapNotNull { item ->
            val id = item.str("id") ?: return@mapNotNull null
            val name = item.str("name") ?: return@mapNotNull null
            PlaylistTag(id = id, name = name)
        }
        if (tags.isNotEmpty()) groups += PlaylistTagGroup(name = groupName, tags = tags)
    }
    return groups
}

/** music_api_playlist.dart parseKugouSpecialPlaylists：顶层 special_db。 */
fun parseKugouSpecialPlaylists(root: JsonElement): List<PlaylistSummary> =
    root.f("special_db").objList()
        .map { PlaylistSummary.fromKugouSpecial(it) }
        .filter { it.id.isNotEmpty() }

/** playlist.dart DailyRecommend（/recommend/songs）。 */
data class DailyRecommend(
    val title: String,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val songs: List<SongInfo> = emptyList(),
) {
    companion object {
        fun fromJson(json: JsonElement): DailyRecommend {
            val date = json.str("creation_date")
            return DailyRecommend(
                title = if (date == null) "每日推荐" else "每日推荐 $date",
                subtitle = json.str("sub_title"),
                coverUrl = normalizeImageUrl(json.str("cover_img_url")),
                songs = json.f("song_list").objList()
                    .map { songFromDaily(it) }
                    .filter { it.hash.isNotEmpty() },
            )
        }
    }
}

/** recommend_card.dart RecommendedSongCard（/top/card 一组）。 */
data class RecommendedSongCard(
    val cardId: Long,
    val title: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val songs: List<SongInfo> = emptyList(),
) {
    val songSummary: String
        get() = if (songs.isEmpty()) {
            "推荐歌曲"
        } else {
            "${songs.first().name} · ${songs.first().singer}"
        }

    companion object {
        fun fromJson(cardId: Long, title: String, json: JsonElement): RecommendedSongCard {
            val songs = json.f("song_list").objList()
                .map { songFromTopCard(it) }
                .filter { it.hash.isNotEmpty() }
            return RecommendedSongCard(
                cardId = cardId,
                title = title,
                description = json.str("rec_desc"),
                coverUrl = songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() },
                songs = songs,
            )
        }
    }
}

// ---------------------------------------------------------------- 排行榜

/** search_rank.dart RankPreviewSong（榜单前三预览，不可播）。 */
data class RankPreviewSong(
    val title: String,
    val artist: String = "",
    val coverUrl: String? = null,
) {
    companion object {
        fun fromJson(json: JsonElement): RankPreviewSong {
            var title = json.str("name") ?: ""
            var artist = json.str("author") ?: ""
            if (title.isEmpty() || artist.isEmpty()) {
                val full = json.str("songname") ?: ""
                val sep = full.indexOf(" - ")
                if (sep >= 0) {
                    if (artist.isEmpty()) artist = full.substring(0, sep).trim()
                    if (title.isEmpty()) title = full.substring(sep + 3).trim()
                } else if (title.isEmpty()) {
                    title = full
                }
            }
            return RankPreviewSong(
                title = title,
                artist = artist,
                coverUrl = normalizeImageUrl(json.f("trans_param").str("union_cover")),
            )
        }
    }
}

/** search_rank.dart RankCategory。 */
data class RankCategory(
    val rankId: Long,
    val rankName: String,
    val rankType: Long = 0,
    val imageUrl: String? = null,
    val children: List<RankCategory> = emptyList(),
    val topPreviews: List<RankPreviewSong> = emptyList(),
    val updateFrequency: String = "",
) {
    val cardCoverUrl: String?
        get() = topPreviews.firstOrNull()?.coverUrl ?: imageUrl

    companion object {
        fun fromJson(json: JsonElement): RankCategory = RankCategory(
            rankId = json.lng("rankid") ?: 0,
            rankName = json.str("rankname") ?: "未知榜单",
            rankType = json.lng("ranktype") ?: 0,
            imageUrl = normalizeImageUrl(json.str("imgurl")),
            children = json.f("children").objList().map { fromJson(it) },
            topPreviews = json.f("songinfo").objList()
                .map { RankPreviewSong.fromJson(it) }
                .filter { it.title.isNotEmpty() }
                .take(3),
            updateFrequency = json.str("update_frequency", "frequency", "period") ?: "",
        )
    }
}

// ---------------------------------------------------------------- 电台 FM

/** fm.dart FmStation。 */
data class FmStation(
    val id: String,
    val name: String,
    val type: Long,
    val classId: String? = null,
    val className: String? = null,
    val description: String? = null,
    val bannerUrl: String? = null,
    val imageUrl: String? = null,
    val previewSongs: List<SongInfo> = emptyList(),
) {
    val subtitle: String
        get() = description?.takeIf { it.isNotEmpty() }
            ?: className?.takeIf { it.isNotEmpty() }
            ?: previewSongs.firstOrNull()?.name
            ?: "电台"

    val artworkUrl: String?
        get() = imageUrl ?: bannerUrl
            ?: previewSongs.firstOrNull()?.image?.takeIf { it.isNotEmpty() }

    companion object {
        fun fromJson(json: JsonElement, classId: String? = null): FmStation {
            val songs = (json.f("rcmdlist").takeIf { it != null && it.isJsonArray }
                ?: json.f("songlist")).objList()
                .map { songFromFm(it) }
                .filter { it.hash.isNotEmpty() }
            return FmStation(
                id = json.str("fmid") ?: "",
                name = json.str("fmname") ?: "未命名电台",
                type = json.lng("fmtype", "type") ?: 2,
                classId = json.str("classid") ?: classId,
                className = json.str("classname"),
                description = json.str("description"),
                bannerUrl = normalizeImageUrl(json.str("banner")),
                imageUrl = normalizeImageUrl(json.str("imgurl")),
                previewSongs = songs,
            )
        }
    }
}

/** fm.dart FmClassGroup。 */
data class FmClassGroup(
    val id: String,
    val name: String,
    val stations: List<FmStation>,
) {
    companion object {
        fun fromJson(json: JsonElement): FmClassGroup {
            val id = json.str("classid") ?: ""
            val stations = json.f("fmlist").objList()
                .map { FmStation.fromJson(it, classId = id) }
                .filter { it.id.isNotEmpty() }
            val firstClassName = stations.firstNotNullOfOrNull {
                it.className?.takeIf { name -> name.isNotEmpty() }
            }
            return FmClassGroup(
                id = id,
                name = json.str("classname") ?: firstClassName ?: "分类 $id",
                stations = stations,
            )
        }
    }
}

/** fm.dart FmImage。 */
data class FmImage(
    val fmid: String,
    val imageUrl: String? = null,
    val bannerUrl: String? = null,
) {
    companion object {
        fun fromJson(json: JsonElement): FmImage = FmImage(
            fmid = json.str("fmid", "fmId") ?: "",
            imageUrl = normalizeImageUrl(json.str("imgUrl100", "imgurl")),
            bannerUrl = normalizeImageUrl(json.str("banner")),
        )
    }
}

// ---------------------------------------------------------------- 艺人/专辑

/** playlist.dart ArtistDetail（含 introText 分段拼接规则）。 */
data class ArtistDetail(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val birthday: String? = null,
    val intro: String? = null,
    val introSections: List<Pair<String, String>> = emptyList(),
) {
    val introText: String
        get() {
            val buffer = mutableListOf<String>()
            val introBody = intro?.trim() ?: ""
            if (introBody.isNotEmpty()) buffer += introBody
            for ((title, contentRaw) in introSections) {
                val content = contentRaw.trim()
                if (content.isEmpty()) continue
                if (content == introBody) continue
                buffer += if (title.trim().isEmpty()) content else "${title.trim()}\n$content"
            }
            return buffer.joinToString("\n\n")
        }

    companion object {
        fun fromJson(json: JsonElement, id: String): ArtistDetail = ArtistDetail(
            id = id,
            name = json.str("author_name") ?: "未知歌手",
            avatarUrl = normalizeImageUrl(json.str("sizable_avatar", "avatar")),
            birthday = json.str("birthday"),
            intro = json.str("intro"),
            introSections = json.f("long_intro").objList().map {
                (it.str("title") ?: "") to (it.str("content") ?: "")
            },
        )
    }
}

/** playlist.dart ArtistAlbum（/artist/albums 与 /album/detail 共用）。 */
data class ArtistAlbum(
    val id: String,
    val name: String,
    val coverUrl: String? = null,
    val authorName: String? = null,
    val authorId: String? = null,
    val publishDate: String? = null,
    val intro: String? = null,
    val language: String? = null,
) {
    companion object {
        fun fromJson(json: JsonElement): ArtistAlbum {
            val firstAuthor = json.f("authors").objList().firstOrNull()
            return ArtistAlbum(
                id = json.str("album_id", "id") ?: "",
                name = json.str("album_name", "name") ?: "未知专辑",
                coverUrl = normalizeImageUrl(json.str("sizable_cover", "cover")),
                authorName = json.str("author_name"),
                authorId = firstAuthor.str("author_id")
                    ?: json.str("author_id", "singerid"),
                publishDate = json.str("publish_date"),
                intro = json.str("intro"),
                language = json.str("language"),
            )
        }
    }
}

// ---------------------------------------------------------------- 搜索

/** search_rank.dart SearchHotCategory / SearchHotKeyword。 */
data class SearchHotKeyword(val keyword: String, val reason: String? = null)

data class SearchHotCategory(val name: String, val keywords: List<SearchHotKeyword>) {
    companion object {
        fun fromJson(json: JsonElement): SearchHotCategory = SearchHotCategory(
            name = json.str("name") ?: "",
            keywords = json.f("keywords").objList().map {
                SearchHotKeyword(
                    keyword = it.str("keyword") ?: "",
                    reason = it.str("reason"),
                )
            }.filter { it.keyword.isNotEmpty() },
        )
    }
}

/** search_rank.dart SearchArtistResult。 */
data class SearchArtistResult(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
) {
    companion object {
        /**
         * artist.rs singer_list 条目解析（自查 B 段歌手发现）。
         * 原版核心只有请求构造（dead_code，未接 Dart 解析），
         * 字段名按酷狗歌手条目通行口径防御式多名兼容
         * （singerid/singername/imgurl 等），实机响应待验。
         */
        fun fromSingerList(json: JsonElement): SearchArtistResult =
            SearchArtistResult(
                id = json.str("singerid", "singer_id", "author_id", "id") ?: "",
                name = json.str(
                    "singername", "singer_name", "author_name", "name",
                ) ?: "未知歌手",
                avatarUrl = normalizeImageUrl(
                    json.str("imgurl", "sizable_avatar", "avatar", "pic", "img"),
                ),
            )
    }
}

/** search_rank.dart SearchAlbumResult（歌手字段名 singer）。 */
data class SearchAlbumResult(
    val albumId: String,
    val albumName: String,
    val artistName: String = "",
    val coverUrl: String? = null,
    val songCount: Long = 0,
) {
    companion object {
        fun fromJson(json: JsonElement): SearchAlbumResult = SearchAlbumResult(
            albumId = json.str("albumid", "album_id", "id") ?: "",
            albumName = json.str("albumname", "album_name", "name") ?: "未知专辑",
            artistName = json.str("singer", "singername", "author_name", "singer_name") ?: "",
            coverUrl = normalizeImageUrl(json.str("sizable_cover", "cover", "img")),
            songCount = json.lng("songcount", "song_count") ?: 0,
        )
    }
}

/**
 * music_api_search.dart searchArtists 的去重提取（头像补全在 ContentApi）：
 * complexsearch 不支持 singer 类型，从歌曲结果提取去重歌手。
 */
fun extractSearchArtists(songs: List<SongInfo>): List<SearchArtistResult> {
    val seen = mutableSetOf<String>()
    val artists = mutableListOf<SearchArtistResult>()
    for (song in songs) {
        for (artist in song.singers) {
            if (artist.id.isNotEmpty() && seen.add(artist.id)) {
                artists += SearchArtistResult(
                    id = artist.id,
                    name = artist.name,
                    avatarUrl = artist.singerPic.takeIf { it.isNotEmpty() },
                )
            } else if (artist.id.isEmpty() && artist.name.isNotEmpty() &&
                seen.add("name:${artist.name}")
            ) {
                artists += SearchArtistResult(id = "", name = artist.name)
            }
        }
    }
    return artists
}
