// 批4 资料库模型。规格出处（逐字段对原版 Dart 解析层）：
// - lib/models/user_vip.dart UserProfile / UserVipInfo / BusiVipInfo
// - lib/models/cloud_drive.dart CloudDriveInfo / CloudDriveSongMeta / 后缀剥离
// - lib/services/music_api_playlist.dart userPlaylistsAll 分页判停与展示排序
// - rust/src/services/user.rs user_follow（ext_params=k_pic,jumptype,singerid,score；
//   原版无 Dart 解析层，关注歌手字段按 ext_params + 通用别名容错解析，待实机对拍）
package com.suiting.car.kugou

import com.google.gson.JsonElement

/** user_vip.dart UserProfile：nickname 缺失回退「随听用户」，pic 头像。 */
data class UserProfileInfo(
    val nickname: String = "随听用户",
    val avatarUrl: String? = null,
) {
    companion object {
        fun fromJson(json: JsonElement?): UserProfileInfo {
            val payload = json.f("data").obj() ?: json
            // 头像字段别名容错（原版 pic；实机响应可能嵌套
            // info/user 或用 headpic/imgurl 等别名，逐层找）
            val scopes = listOf(
                payload, payload.f("info").obj(),
                payload.f("user").obj(), payload.f("userinfo").obj(), json,
            )
            val avatar = scopes.firstNotNullOfOrNull {
                it.str(
                    "pic", "avatar", "sizable_avatar", "headpic",
                    "head_pic", "img", "imgurl", "image",
                )
            }
            val nickname = scopes.firstNotNullOfOrNull {
                it.str("nickname", "nick_name", "username")
            }
            return UserProfileInfo(
                nickname = nickname ?: "随听用户",
                avatarUrl = normalizeImageUrl(avatar),
            )
        }
    }
}

/** user_vip.dart BusiVipInfo：product_type svip=概念版VIP / tvip=畅听VIP。 */
data class BusiVipInfo(
    val isVip: Long? = null,
    val productType: String? = null,
    val busiType: String? = null,
    val vipBeginTime: String? = null,
    val vipEndTime: String? = null,
    val vipClearday: String? = null,
) {
    val active: Boolean get() = isVip == 1L

    val typeLabel: String?
        get() = when (productType) {
            "svip" -> "概念版VIP"
            "tvip" -> "畅听VIP"
            else -> null
        }

    companion object {
        fun fromJson(json: JsonElement): BusiVipInfo = BusiVipInfo(
            isVip = json.lng("is_vip"),
            productType = json.str("product_type"),
            busiType = json.str("busi_type"),
            vipBeginTime = json.str("vip_begin_time"),
            vipEndTime = json.str("vip_end_time"),
            vipClearday = json.str("vip_clearday"),
        )
    }
}

/** user_vip.dart UserVipInfo：hasVip / activeVip / 展示文案口径逐行对原版。 */
data class UserVipInfo(
    val isVip: Long? = null,
    val vipType: Long? = null,
    val busiVip: List<BusiVipInfo> = emptyList(),
    val isSuperVip: Boolean? = null,
    val isConceptVip: Boolean? = null,
) {
    val activeVip: BusiVipInfo? get() = busiVip.firstOrNull { it.active }

    val hasVip: Boolean
        get() = isVip == 1L || isSuperVip == true || isConceptVip == true ||
            activeVip != null

    /** 徽章短标签（A 短版）：只类型，日期不进徽章。 */
    val badgeLabel: String
        get() {
            if (!hasVip) return "普通账号"
            return activeVip?.typeLabel ?: when {
                isConceptVip == true -> "概念版VIP"
                isSuperVip == true -> "豪华VIP"
                else -> "VIP"
            }
        }

    /** 到期日期段（vip_end_time 原样），移副标题显示。 */
    val expiryDate: String?
        get() = activeVip?.vipEndTime?.takeIf { it.isNotEmpty() }
            ?.substringBefore(" ")?.substringBefore("T")

    /** 设置页等长文案：类型 + 到期。 */
    val displayLabel: String
        get() {
            val end = expiryDate
            return if (hasVip && end != null) "$badgeLabel · 至 $end" else badgeLabel
        }

    companion object {
        fun fromJson(json: JsonElement?): UserVipInfo {
            val payload = json.f("data").obj() ?: json
            fun boolOf(name: String): Boolean? {
                val el = payload.f(name) ?: return null
                if (!el.isJsonPrimitive) return null
                val p = el.asJsonPrimitive
                return when {
                    p.isBoolean -> p.asBoolean
                    p.isNumber -> p.asNumber.toString().toLongOrNull()?.let { it != 0L }
                    p.isString -> when (p.asString.trim().lowercase()) {
                        "true", "1" -> true
                        "false", "0" -> false
                        else -> null
                    }
                    else -> null
                }
            }
            return UserVipInfo(
                isVip = payload.lng("is_vip"),
                vipType = payload.lng("vip_type"),
                busiVip = payload.f("busi_vip").objList().map { BusiVipInfo.fromJson(it) },
                isSuperVip = boolOf("isSuperVip"),
                isConceptVip = boolOf("isConceptVip"),
            )
        }
    }
}

/** cloud_drive.dart CloudDriveInfo：list_count/used_size/availble_size/max_size。 */
data class CloudDriveInfo(
    val totalCount: Long? = null,
    val usedBytes: Long? = null,
    val availableBytes: Long? = null,
    val maxBytes: Long? = null,
) {
    val usageRatio: Double
        get() {
            val used = usedBytes ?: 0
            val max = maxBytes ?: 0
            if (max <= 0) return 0.0
            return (used.toDouble() / max).coerceIn(0.0, 1.0)
        }

    companion object {
        fun fromJson(json: JsonElement?): CloudDriveInfo {
            val payload = json.f("data").obj() ?: json
            return CloudDriveInfo(
                totalCount = payload.lng("list_count"),
                usedBytes = payload.lng("used_size"),
                availableBytes = payload.lng("availble_size", "available_size"),
                maxBytes = payload.lng("max_size"),
            )
        }
    }
}

/** cloud_drive.dart CloudDriveSongMeta：song + 文件大小/比特率/扩展名/添加时间。 */
data class CloudDriveSongMeta(
    val song: SongInfo,
    val fileSize: Long? = null,
    val bitrate: Long? = null,
    val fileExt: String? = null,
    val addedAtMs: Long? = null,
) {
    companion object {
        fun fromJson(json: JsonElement): CloudDriveSongMeta {
            val albumInfo = json.f("album_info").obj()
            val artists = json.f("authors").objList().mapNotNull { item ->
                val name = item.str("author_name") ?: return@mapNotNull null
                SingerLite(
                    id = item.str("author_id") ?: "",
                    name = name,
                    singerPic = normalizeImageUrl(item.str("sizable_avatar")) ?: "",
                )
            }.toMutableList()
            val authorName = json.str("author_name")
            if (artists.isEmpty() && !authorName.isNullOrEmpty()) {
                authorName.split(Regex("""\s*[/、,，&]\s*"""))
                    .map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { artists += SingerLite(name = it) }
            }
            val artistName = artists.joinToString(" / ") { it.name }
            val ext = json.str("ext")
            val rawName = json.str("name", "audio_name") ?: ""
            val cleanName = stripCloudFileExtension(rawName, ext)
            val resolvedArtist = artistName.ifEmpty { authorName ?: "未知艺人" }
            val cleanedTitle = cleanSongTitle(
                cleanName.ifEmpty { "未知歌曲" },
                resolvedArtist,
                artists,
            )
            val song = SongInfo(
                hash = json.str("hash", "hash_std") ?: "",
                name = cleanedTitle,
                singer = resolvedArtist,
                singers = artists,
                albumId = albumInfo.str("album_id") ?: "",
                albumName = albumInfo.str("album_name") ?: "",
                duration = (json.lng("timelen") ?: 0) / 1000,
                image = normalizeImageUrl(albumInfo.str("sizable_cover")) ?: "",
                albumAudioId = json.str("album_audio_id", "audio_id") ?: "",
                id = json.str("audio_id", "album_audio_id", "hash") ?: "",
                isCloudDrive = true,
                addedAtMs = json.lng("add_time")?.let { it * 1000 },
            )
            val addTime = json.lng("add_time")
            return CloudDriveSongMeta(
                song = song,
                fileSize = json.lng("size"),
                bitrate = json.lng("bitrate"),
                fileExt = ext,
                addedAtMs = addTime?.let { it * 1000 },
            )
        }
    }
}

/** cloud_drive.dart _stripCloudFileExtension：优先 ext 字段，否则常见音频后缀。 */
fun stripCloudFileExtension(name: String, ext: String?): String {
    if (!ext.isNullOrEmpty()) {
        val normalized = if (ext.startsWith(".")) ext else ".$ext"
        if (name.lowercase().endsWith(normalized.lowercase())) {
            return name.dropLast(normalized.length)
        }
    }
    val dot = name.lastIndexOf('.')
    if (dot > 0) {
        val possible = name.substring(dot).lowercase()
        if (possible in listOf(".mp3", ".flac", ".wav", ".m4a", ".aac", ".ogg")) {
            return name.substring(0, dot)
        }
    }
    return name
}

data class CloudDriveResult(
    val info: CloudDriveInfo,
    val songs: List<CloudDriveSongMeta>,
)

/** 关注歌手（user.rs user_follow ext_params 含 singerid/k_pic；字段容错待实机对拍）。 */
data class FollowArtist(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
) {
    companion object {
        fun fromJson(json: JsonElement): FollowArtist? {
            val name = json.str(
                "singername", "singer_name", "author_name", "name", "nickname",
            ) ?: return null
            return FollowArtist(
                id = json.str("singerid", "singer_id", "author_id", "id", "userid") ?: "",
                name = name,
                avatarUrl = normalizeImageUrl(
                    json.str("k_pic", "pic", "avatar", "sizable_avatar", "imgurl", "img"),
                ),
            )
        }
    }
}

/**
 * music_api_playlist.dart _orderUserPlaylistsForDisplay：
 * 前两条（我喜欢/默认收藏）不动，第 3 条起整体反转。
 */
fun orderUserPlaylistsForDisplay(playlists: List<PlaylistSummary>): List<PlaylistSummary> {
    if (playlists.size <= 2) return playlists
    return playlists.take(2) + playlists.drop(2).reversed()
}

/** 资料库分组（library_page.dart 分组口径）：我喜欢/自建/收藏歌单/收藏专辑。 */
data class LibraryGroups(
    val liked: PlaylistSummary? = null,
    val created: List<PlaylistSummary> = emptyList(),
    val collectedPlaylists: List<PlaylistSummary> = emptyList(),
    val collectedAlbums: List<PlaylistSummary> = emptyList(),
) {
    companion object {
        fun from(playlists: List<PlaylistSummary>): LibraryGroups {
            val visible = playlists.filter { !it.isSystemDefaultCollect }
            return LibraryGroups(
                liked = visible.firstOrNull { it.isLikedPlaylist },
                created = visible.filter { it.isCreatedPlaylist },
                collectedPlaylists = visible.filter {
                    !it.isLikedPlaylist && !it.isCreatedPlaylist && !it.isCollectedAlbum
                },
                collectedAlbums = visible.filter { it.isCollectedAlbum },
            )
        }
    }
}
