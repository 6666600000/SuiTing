// 规格出处：rust/src/kugou/models.rs（SingerLite/SongInfo/SearchResultData/PlayUrlData）。
// 字段映射对齐 models.rs 的 serde rename；解析容错：缺失/类型不符取默认值（serde default 等价）。
// JSON 用 Gson JsonElement。
package com.suiting.car.kugou

import com.google.gson.JsonElement

/** models.rs resolve_size_placeholder：{size} 替换为给定尺寸。 */
fun resolveSizePlaceholder(url: String, size: String): String =
    // C-M04：{SIZE} 大写占位同口径替换
    url.replace("{size}", size).replace("{SIZE}", size)

internal fun JsonElement?.asStringOr(default: String = ""): String = when {
    this == null || isJsonNull -> default
    isJsonPrimitive && asJsonPrimitive.isString -> asString
    isJsonPrimitive && asJsonPrimitive.isNumber -> asJsonPrimitive.asNumber.toString()
    else -> default
}

internal fun JsonElement?.asLongOr(default: Long = 0): Long = when {
    this == null || isJsonNull -> default
    isJsonPrimitive && asJsonPrimitive.isNumber -> asJsonPrimitive.asNumber.toString().toLongOrNull()
        ?: asJsonPrimitive.asDouble.toLong()
    isJsonPrimitive && asJsonPrimitive.isString -> asString.trim().toLongOrNull() ?: default
    else -> default
}

internal fun JsonElement?.fieldOrNull(name: String): JsonElement? =
    if (this != null && isJsonObject) asJsonObject.get(name) else null

/** models.rs SingerLite：id / name / avatar→singerPic。 */
data class SingerLite(
    val id: String = "",
    val name: String = "",
    val singerPic: String = "",
) {
    companion object {
        fun fromJson(json: JsonElement?): SingerLite = SingerLite(
            id = json.fieldOrNull("id").asStringOr(),
            name = json.fieldOrNull("name").asStringOr(),
            singerPic = json.fieldOrNull("avatar").asStringOr(),
        )
    }
}

/** models.rs SongInfo：FileHash/FileName/SingerName/Singers/AlbumID/AlbumName/Duration/Image。 */
data class SongInfo(
    val hash: String = "",
    val name: String = "",
    val singer: String = "",
    val singers: List<SingerLite> = emptyList(),
    val albumId: String = "",
    val albumName: String = "",
    val duration: Long = 0,
    val image: String = "",
    /** song.dart albumAudioId：album_audio_id 优先，回退 MixSongID/mixsongid/audio_id。 */
    val albumAudioId: String = "",
    /** song.dart id（各来源工厂的 id 口径，批3 内容页定位/多选键；无 hash 曲目靠它区分）。 */
    val id: String = "",
    /** song.dart isCloudDrive：云盘曲目取流走 cloudSongUrl 专属接口（批4）。 */
    val isCloudDrive: Boolean = false,
    /** 添加时间（毫秒，自查 C 段排序「按添加时间」）；接口未给为 null。 */
    val addedAtMs: Long? = null,
) {
    /** models.rs SongInfo::cover：{size}→400；解析层已升 800 的
     * 尺寸段同降 400（C-L04 通知/HUD 不拉 800 大图）。 */
    fun cover(): String = Regex(
        """^(https?://[^/]*kugou\.com/(?:[^/]+/)*?)800(/)""",
    ).replace(resolveSizePlaceholder(image, "400")) { m ->
        "${m.groupValues[1]}400${m.groupValues[2]}"
    }

    companion object {
        fun fromJson(json: JsonElement?): SongInfo = SongInfo(
            hash = json.fieldOrNull("FileHash").asStringOr(),
            name = json.fieldOrNull("FileName").asStringOr(),
            singer = json.fieldOrNull("SingerName").asStringOr(),
            singers = json.fieldOrNull("Singers")
                ?.takeIf { it.isJsonArray }
                ?.asJsonArray?.map { SingerLite.fromJson(it) } ?: emptyList(),
            albumId = json.fieldOrNull("AlbumID").asStringOr(),
            albumName = json.fieldOrNull("AlbumName").asStringOr(),
            duration = json.fieldOrNull("Duration").asLongOr(),
            image = json.fieldOrNull("Image").asStringOr(),
            albumAudioId = listOf("album_audio_id", "MixSongID", "mixsongid", "audio_id")
                .firstNotNullOfOrNull { key ->
                    json.fieldOrNull(key).asStringOr().takeIf { it.isNotEmpty() }
                } ?: "",
        )
    }
}

/** models.rs SearchResultData：total / lists→songs。 */
data class SearchResultData(
    val total: Long = 0,
    val songs: List<SongInfo> = emptyList(),
) {
    companion object {
        fun fromJson(json: JsonElement?): SearchResultData = SearchResultData(
            total = json.fieldOrNull("total").asLongOr(),
            songs = json.fieldOrNull("lists")
                ?.takeIf { it.isJsonArray }
                ?.asJsonArray?.map { SongInfo.fromJson(it) } ?: emptyList(),
        )
    }
}

/** models.rs PlayUrlData：url/hash/priv_status/err_code（data 内容，外层信封已由 api_response 解包）。 */
data class PlayUrlData(
    val urls: List<String> = emptyList(),
    val hash: String = "",
    val privStatus: Long = 0,
    val errCode: Long = 0,
) {
    /** models.rs is_success：有可用播放地址。 */
    val isSuccess: Boolean get() = urls.isNotEmpty()

    /** models.rs requires_vip。 */
    val requiresVip: Boolean get() = privStatus == 1L

    /** models.rs requires_album_purchase。 */
    val requiresAlbumPurchase: Boolean get() = privStatus == 10L

    companion object {
        fun fromJson(json: JsonElement?): PlayUrlData = PlayUrlData(
            urls = json.fieldOrNull("url")
                ?.takeIf { it.isJsonArray }
                ?.asJsonArray?.map { it.asStringOr() } ?: emptyList(),
            hash = json.fieldOrNull("hash").asStringOr(),
            privStatus = json.fieldOrNull("priv_status").asLongOr(),
            errCode = json.fieldOrNull("err_code").asLongOr(),
        )
    }
}
