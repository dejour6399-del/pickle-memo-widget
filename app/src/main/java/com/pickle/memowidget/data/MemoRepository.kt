package com.pickle.memowidget.data

import android.content.Context
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.SubItem
import com.pickle.memowidget.model.WidgetConfig
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MemoRepository(context: Context) {

    private val prefs = context.getSharedPreferences("pickle_memo_prefs", Context.MODE_PRIVATE)

    fun getCategories(): List<String> {
        val raw = prefs.getString(KEY_CATEGORIES, null)
        if (raw.isNullOrBlank()) {
            return DEFAULT_CATEGORIES
        }
        val arr = JSONArray(raw)
        val result = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val name = arr.optString(i).trim()
            if (name.isNotEmpty() && !result.contains(name)) {
                result.add(name)
            }
        }
        return if (result.isEmpty()) DEFAULT_CATEGORIES else result
    }

    fun addCategory(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || clean == FILTER_ALL) return false
        val current = getCategories().toMutableList()
        if (current.contains(clean)) return false
        current.add(clean)
        val arr = JSONArray()
        current.forEach { arr.put(it) }
        prefs.edit().putString(KEY_CATEGORIES, arr.toString()).apply()
        return true
    }

    fun getWidgetConfig(widgetId: Int): WidgetConfig {
        val raw = prefs.getString(KEY_WIDGET_CONFIG_PREFIX + widgetId, null)
            ?: return WidgetConfig()
        return try {
            val parsed = WidgetConfig.fromJson(JSONObject(raw))
            val validCats = listOf(FILTER_ALL) + getCategories()
            if (validCats.contains(parsed.category)) parsed else parsed.copy(category = FILTER_ALL)
        } catch (e: Exception) {
            WidgetConfig()
        }
    }

    fun saveWidgetConfig(widgetId: Int, config: WidgetConfig) {
        prefs.edit()
            .putString(KEY_WIDGET_CONFIG_PREFIX + widgetId, config.toJson().toString())
            .apply()
    }

    fun cycleWidgetCategory(widgetId: Int): WidgetConfig {
        val options = listOf(FILTER_ALL) + getCategories()
        val current = getWidgetConfig(widgetId)
        val nextIdx = (options.indexOf(current.category) + 1) % options.size
        val updated = current.copy(category = options[nextIdx])
        saveWidgetConfig(widgetId, updated)
        return updated
    }

    fun getLastSelectedCategory(): String {
        val saved = prefs.getString(KEY_LAST_CATEGORY, null)
        val cats = getCategories()
        return if (saved != null && cats.contains(saved)) saved else cats.first()
    }

    fun setLastSelectedCategory(category: String) {
        prefs.edit().putString(KEY_LAST_CATEGORY, category).apply()
    }

    fun getAllMemos(): List<MemoItem> {
        val raw = prefs.getString(KEY_MEMOS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<MemoItem>()
        for (i in 0 until arr.length()) {
            list.add(MemoItem.fromJson(arr.getJSONObject(i)))
        }
        return list.sortedWith(
            compareBy<MemoItem> { it.isDone }
                .thenByDescending { it.isStarred }
                .thenByDescending { it.createdAtIso }
        )
    }

    fun getMemosForWidget(config: WidgetConfig): List<MemoItem> {
        val filtered = getAllMemos().filter { item ->
            val catMatch = config.category == FILTER_ALL || item.category == config.category
            val doneMatch = config.showCompleted || !item.isDone
            catMatch && doneMatch
        }
        return if (config.pinImportant) {
            filtered.sortedWith(
                compareBy<MemoItem> { it.isDone }
                    .thenByDescending { it.isStarred }
                    .thenByDescending { it.createdAtIso }
            )
        } else {
            filtered.sortedWith(
                compareBy<MemoItem> { it.isDone }
                    .thenByDescending { it.createdAtIso }
            )
        }
    }

    fun countByCategory(category: String): Int {
        return getAllMemos().count { it.category == category && !it.isDone }
    }

    fun addMemo(
        content: String,
        category: String,
        dateIso: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
        isStarred: Boolean = false,
        subItems: List<SubItem> = emptyList(),
        photoPaths: List<String> = emptyList()
    ): MemoItem {
        val newItem = MemoItem(
            content = content.trim(),
            dateIso = dateIso,
            category = category,
            isStarred = isStarred,
            subItems = subItems,
            photoPaths = photoPaths
        )
        val current = getAllMemos().toMutableList()
        current.add(0, newItem)
        saveAll(current)
        setLastSelectedCategory(category)
        return newItem
    }

    fun toggleDone(id: String): MemoItem? {
        val current = getAllMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx == -1) return null
        val updated = current[idx].copy(isDone = !current[idx].isDone)
        current[idx] = updated
        saveAll(current)
        return updated
    }

    fun markSynced(id: String, notionPageId: String) {
        val current = getAllMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx != -1) {
            current[idx] = current[idx].copy(isSyncedToNotion = true, notionPageId = notionPageId)
            saveAll(current)
        }
    }

    fun getNotionToken(): String = prefs.getString(KEY_NOTION_TOKEN, "") ?: ""
    fun getNotionDatabaseId(): String = prefs.getString(KEY_NOTION_DB_ID, "") ?: ""

    fun saveNotionConfig(token: String, databaseId: String) {
        prefs.edit()
            .putString(KEY_NOTION_TOKEN, token.trim())
            .putString(KEY_NOTION_DB_ID, databaseId.trim())
            .apply()
    }

    private fun saveAll(list: List<MemoItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_MEMOS, arr.toString()).apply()
    }

    companion object {
        const val FILTER_ALL = "전체"
        val DEFAULT_CATEGORIES = listOf("할 일", "아이디어", "미분류")
        private const val KEY_MEMOS = "memos_json"
        private const val KEY_CATEGORIES = "categories_json"
        private const val KEY_WIDGET_CONFIG_PREFIX = "widget_config_"
        private const val KEY_LAST_CATEGORY = "last_selected_category"
        private const val KEY_NOTION_TOKEN = "notion_token"
        private const val KEY_NOTION_DB_ID = "notion_database_id"
    }
}
