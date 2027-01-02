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

    // C-L07：编解码移单线程后台，切歌主线程不全量编码 500 条。
    // 批E 中10：io 队列与世代号放 companion 全实例共享——旧版每实例
    // 一条队列，引擎 saveQueue 的异步写与 clearQueue 的同步 remove
    // 不经同一队列，点「不用了」后旧快照仍可落盘、冷启弹窗复活。
    // 现统一串行化：写/清同队列按提交序执行，且每次写/清递增世代号，
    // 排队中的旧世代写在执行时自检作废（双保险，纯函数单测）。
    private fun submitIo(block: () -> Unit) {
        io.submit(block)
    }

    private fun awaitIo() {
        // 屏障任务：单线程队列中它完成即此前全部写已落盘
        runCatching {
            io.submit { }.get(2, java.util.concurrent.TimeUnit.SECONDS)
        }
    }

    // ---------------------------------------------------------------- 最近播放

    /** playback_history_service.dart record：同 hash 去重插头，上限 500。 */
    fun recordPlayed(song: SongInfo) {
        if (song.hash.isEmpty()) return
        // 历史是增量写：只捕获当前世代不递增（连记多首不互相作废），
        // 只有 clearRecent 递增使清前排队写作废
        val generation = historyGeneration.get()
        submitIo {
            if (!queueSnapshotWriteAllowed(
                    generation, historyGeneration.get(),
                )
            ) {
                return@submitIo
            }
            synchronized(this) {
                val list = SongCacheCodec
                    .decodeList(prefs.getString(KEY_HISTORY, null))
                    .filter { it.hash != song.hash }
                    .toMutableList()
                list.add(0, song)
                prefs.edit()
                    .putString(
                        KEY_HISTORY,
                        SongCacheCodec.encodeList(list.take(MAX_RECORDS)),
                    )
                    .apply()
            }
        }
    }

    fun recentPlayed(limit: Int = 100): List<SongInfo> {
        awaitIo()
        return SongCacheCodec
            .decodeList(prefs.getString(KEY_HISTORY, null)).take(limit)
    }

    fun recentCount(): Int {
        awaitIo()
        return SongCacheCodec
            .decodeList(prefs.getString(KEY_HISTORY, null)).size
    }

    fun clearRecent() {
        // 与 recordPlayed 同队列串行，清后旧记录写不复活（批E 中10 同口径）
        val generation = historyGeneration.incrementAndGet()
        submitIo {
            if (queueSnapshotWriteAllowed(
                    generation, historyGeneration.get(),
                )
            ) {
                prefs.edit().remove(KEY_HISTORY).apply()
            }
        }
    }

    // ---------------------------------------------------------------- 队列快照

    fun saveQueue(songs: List<SongInfo>, currentIndex: Int, positionMs: Long) {
        // 批E 中10：每次写/清递增世代号；清队列（空）与写同队列串行，
        // 清之后排队中的旧快照写世代已过期，执行时自检作废不落盘，
        // 冷启不复活。清后新队列的写世代最新，正常落盘。
        val generation = queueGeneration.incrementAndGet()
        if (songs.isEmpty()) {
            submitIo {
                if (queueSnapshotWriteAllowed(
                        generation, queueGeneration.get(),
                    )
                ) {
                    prefs.edit().remove(KEY_QUEUE).apply()
                }
            }
            return
        }
        // C-M13：200 首窗口以当前曲为中心截取，当前曲不被钳到错位
        val (capped, cappedIndex) = queueSnapshotWindow(
            songs, currentIndex, MAX_QUEUE,
        )
        submitIo {
            if (!queueSnapshotWriteAllowed(
                    generation, queueGeneration.get(),
                )
            ) {
                return@submitIo
            }
            val obj = JsonObject().apply {
                add(
                    "songs",
                    JsonParser.parseString(
                        SongCacheCodec.encodeList(capped),
                    ),
                )
                addProperty("currentIndex", cappedIndex)
                addProperty("positionMs", positionMs.coerceAtLeast(0L))
            }
            prefs.edit().putString(KEY_QUEUE, obj.toString()).apply()
        }
    }

    fun loadQueue(): QueueSnapshot? {
        awaitIo()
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

        // 全实例共享单线程队列 + 世代号（批E 中10，见类内注释）
        val io: java.util.concurrent.ExecutorService =
            java.util.concurrent.Executors.newSingleThreadExecutor()
        val queueGeneration = java.util.concurrent.atomic.AtomicLong(0L)
        val historyGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    }
}

/** 快照窗口（单测覆盖）：超上限时以当前曲为中心取窗，索引随窗平移。 */
internal fun <T> queueSnapshotWindow(
    songs: List<T>,
    currentIndex: Int,
    maxQueue: Int,
): Pair<List<T>, Int> {
    if (songs.size <= maxQueue) {
        return songs to currentIndex.coerceIn(0, songs.lastIndex)
    }
    val current = currentIndex.coerceIn(0, songs.lastIndex)
    val start = (current - maxQueue / 2)
        .coerceIn(0, songs.size - maxQueue)
    return songs.subList(start, start + maxQueue) to (current - start)
}

/**
 * 快照写世代判定（批E 中10，纯函数单测）：只有最新世代的写/清可落盘，
 * 旧世代（清队列前排队的快照写）作废——「不用了」后不复活。
 */
internal fun queueSnapshotWriteAllowed(
    writeGeneration: Long,
    currentGeneration: Long,
): Boolean = writeGeneration == currentGeneration
