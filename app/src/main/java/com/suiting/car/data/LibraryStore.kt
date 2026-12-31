// 本机记录：最近播放 + 队列快照（启动自动播放恢复）。
// 口径对原版：playback_history_service.dart（去重插头、上限 500、
// 读取上限 100）；队列快照只存前 200 首（player_controller.dart
// _playbackStateMaxQueueSize 口径），冷启恢复队列/当前曲/进度。
package com.suiting.car.data

import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.suiting.car.kugou.SingerLite
import com.suiting.car.kugou.SongInfo

/** SongInfo 本机序列化（字段对 song.dart toCache/fromCache 的展示必需集）。 */
object SongCacheCodec {
    fun encode(song: SongInfo): JsonObject = JsonObject().apply {
        addProperty("hash", song.hash)
        addProperty("name", song.name)
        addProperty("singer", song.singer)
        addProperty("albumId", song.albumId)
        addProperty("albumName", song.albumName)
        addProperty("duration", song.duration)
        addProperty("image", song.image)
        addProperty("albumAudioId", song.albumAudioId)
        addProperty("id", song.id)
        addProperty("isCloudDrive", song.isCloudDrive)
        val singers = JsonArray()
        song.singers.forEach { singer ->
            singers.add(JsonObject().apply {
                addProperty("id", singer.id)
                addProperty("name", singer.name)
                addProperty("singerPic", singer.singerPic)
            })
        }
        add("singers", singers)
    }

    fun decode(obj: JsonObject): SongInfo? {
        fun str(name: String): String =
            obj.get(name)?.takeIf { it.isJsonPrimitive }?.asString ?: ""
        val hash = str("hash")
        if (hash.isEmpty()) return null
        val singers = obj.get("singers")
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?.filter { it.isJsonObject }
            ?.map { el ->
                val o = el.asJsonObject
                SingerLite(
                    id = o.get("id")?.takeIf { it.isJsonPrimitive }?.asString ?: "",
                    name = o.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: "",
                    singerPic = o.get("singerPic")
                        ?.takeIf { it.isJsonPrimitive }?.asString ?: "",
                )
            } ?: emptyList()
        return SongInfo(
            hash = hash,
            name = str("name"),
            singer = str("singer"),
            singers = singers,
            albumId = str("albumId"),
            albumName = str("albumName"),
            duration = obj.get("duration")
                ?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L,
            image = str("image"),
            albumAudioId = str("albumAudioId"),
            id = str("id"),
            isCloudDrive = obj.get("isCloudDrive")
                ?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
        )
    }

    fun encodeList(songs: List<SongInfo>): String {
        val arr = JsonArray()
        songs.forEach { arr.add(encode(it)) }
        return arr.toString()
    }

    fun decodeList(raw: String?): List<SongInfo> {
        if (raw.isNullOrEmpty()) return emptyList()
        val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull()
            ?: return emptyList()
        if (!parsed.isJsonArray) return emptyList()
        return parsed.asJsonArray
            .filter { it.isJsonObject }
            .mapNotNull { decode(it.asJsonObject) }
    }
}

data class QueueSnapshot(
    val songs: List<SongInfo>,
    val currentIndex: Int,
    val positionMs: Long,
)

class LibraryStore(context: Context) {
    private val prefs =
        context.getSharedPreferences("suiting_library", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- 最近播放

    /** playback_history_service.dart record：同 hash 去重插头，上限 500。 */
    @Synchronized
    fun recordPlayed(song: SongInfo) {
        if (song.hash.isEmpty()) return
        val list = SongCacheCodec.decodeList(prefs.getString(KEY_HISTORY, null))
            .filter { it.hash != song.hash }
            .toMutableList()
        list.add(0, song)
        prefs.edit()
            .putString(KEY_HISTORY, SongCacheCodec.encodeList(list.take(MAX_RECORDS)))
            .apply()
    }

    fun recentPlayed(limit: Int = 100): List<SongInfo> =
        SongCacheCodec.decodeList(prefs.getString(KEY_HISTORY, null)).take(limit)

    fun recentCount(): Int =
        SongCacheCodec.decodeList(prefs.getString(KEY_HISTORY, null)).size

    fun clearRecent() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    // ---------------------------------------------------------------- 队列快照

    fun saveQueue(songs: List<SongInfo>, currentIndex: Int, positionMs: Long) {
        if (songs.isEmpty()) {
            prefs.edit().remove(KEY_QUEUE).apply()
            return
        }
        val capped = songs.take(MAX_QUEUE)
        val obj = JsonObject().apply {
            add("songs", JsonParser.parseString(SongCacheCodec.encodeList(capped)))
            addProperty("currentIndex", currentIndex.coerceIn(0, capped.lastIndex))
            addProperty("positionMs", positionMs.coerceAtLeast(0L))
        }
        prefs.edit().putString(KEY_QUEUE, obj.toString()).apply()
    }

    fun loadQueue(): QueueSnapshot? {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return null
        val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull()
            ?: return null
        if (!parsed.isJsonObject) return null
        val obj = parsed.asJsonObject
        val songs = SongCacheCodec.decodeList(obj.get("songs")?.toString())
        if (songs.isEmpty()) return null
        val index = obj.get("currentIndex")
            ?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        val position = obj.get("positionMs")
            ?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
        return QueueSnapshot(
            songs = songs,
            currentIndex = index.coerceIn(0, songs.lastIndex),
            positionMs = position.coerceAtLeast(0L),
        )
    }

    private companion object {
        const val KEY_HISTORY = "playback_history"
        const val KEY_QUEUE = "queue_snapshot"
        const val MAX_RECORDS = 500
        const val MAX_QUEUE = 200
    }
}
