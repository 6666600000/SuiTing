// 搜索历史。口径：lib/services/search_history_service.dart
// （SharedPreferences 持久化最近 10 条、时间倒序、重复移到最前、超限截断）。
package com.suiting.car.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** search_history_service.dart add 的纯逻辑：去重、置顶、截断 10。 */
fun mergeSearchHistory(history: List<String>, keyword: String, maxRecords: Int = 10): List<String> {
    val trimmed = keyword.trim()
    if (trimmed.isEmpty()) return history.take(maxRecords)
    val next = history.toMutableList()
    next.remove(trimmed)
    next.add(0, trimmed)
    return next.take(maxRecords)
}

class SearchHistoryStore(context: Context) {
    private val prefs =
        context.getSharedPreferences("suiting_search", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun history(): List<String> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            val list: List<String> = gson.fromJson(raw, type) ?: emptyList()
            list.take(MAX_RECORDS)
        }.getOrDefault(emptyList())
    }

    fun add(keyword: String): List<String> {
        val next = mergeSearchHistory(history(), keyword, MAX_RECORDS)
        prefs.edit().putString(KEY, gson.toJson(next)).apply()
        return next
    }

    fun remove(keyword: String): List<String> {
        val next = history().toMutableList().apply { remove(keyword) }
        prefs.edit().putString(KEY, gson.toJson(next)).apply()
        return next
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "search_history"
        const val MAX_RECORDS = 10
    }
}
