package com.pickle.memowidget.data

import android.content.Context
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.SubItem
import com.pickle.memowidget.model.WidgetConfig
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class MemoRepository(context: Context) {

    private val prefs = context.getSharedPreferences("pickle_memo_prefs", Context.MODE_PRIVATE)

    // ---------- 카테고리 프로필 ----------

    fun getCategoryProfiles(): List<CategoryProfile> {
        val raw = prefs.getString(KEY_CATEGORY_PROFILES, null)
        if (!raw.isNullOrBlank()) {
            val arr = JSONArray(raw)
            val list = mutableListOf<CategoryProfile>()
            for (i in 0 until arr.length()) {
                list.add(CategoryProfile.fromJson(arr.getJSONObject(i)))
            }
            if (list.isNotEmpty()) return list
        }
        return DEFAULT_PROFILES
    }

    fun getCategories(): List<String> = getCategoryProfiles().map { it.name }

    fun getCategoryProfile(name: String): CategoryProfile {
        return getCategoryProfiles().firstOrNull { it.name == name }
            ?: CategoryProfile(name = name, colorHex = "#6CB4FF", iconKey = "bell")
    }

    fun addCategory(name: String, colorHex: String = "#6CB4FF", iconKey: String = "bell"): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || clean == FILTER_ALL) return false
        val current = getCategoryProfiles().toMutableList()
        if (current.any { it.name == clean }) return false
        current.add(CategoryProfile(clean, colorHex, iconKey))
        saveProfiles(current)
        return true
    }

    fun updateCategoryProfile(oldName: String, newProfile: CategoryProfile): Boolean {
        val cleanNew = newProfile.name.trim()
        if (cleanNew.isEmpty() || cleanNew == FILTER_ALL) return false
        val current = getCategoryProfiles().toMutableList()
        val idx = current.indexOfFirst { it.name == oldName }
        if (idx == -1) return false
        if (oldName != cleanNew && current.any { it.name == cleanNew }) return false

        current[idx] = newProfile.copy(name = cleanNew)
        saveProfiles(current)

        if (oldName != cleanNew) {
            val updatedMemos = getAllMemos().map {
                if (it.category == oldName) it.copy(category = cleanNew) else it
            }
            saveAll(updatedMemos)
        }
        return true
    }

    private fun saveProfiles(list: List<CategoryProfile>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_CATEGORY_PROFILES, arr.toString()).apply()
    }

    // ---------- 위젯 설정 ----------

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

    // ---------- 메모 CRUD ----------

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
                .thenByDescending { it.updatedAtIso }
        )
    }

    fun getMemoById(id: String): MemoItem? = getAllMemos().firstOrNull { it.id == id }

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

    fun countByCategory(category: String): Int =
        getAllMemos().count { it.category == category && !it.isDone }

    fun countToday(): Int {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        return getAllMemos().count { !it.isDone && it.dateIso == today }
    }

    fun countUpcoming(): Int {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        return getAllMemos().count { !it.isDone && it.dateIso.isNotBlank() && it.dateIso > today }
    }

    fun countImportant(): Int = getAllMemos().count { !it.isDone && it.isStarred }
    fun countActiveAll(): Int = getAllMemos().count { !it.isDone }
    fun countCompleted(): Int = getAllMemos().count { it.isDone }

    fun addMemo(
        content: String,
        category: String,
        dateIso: String,
        timeText: String = "",
        repeatRule: String = "반복 안 함",
        isStarred: Boolean = false,
        subItems: List<SubItem> = emptyList(),
        photoPaths: List<String> = emptyList()
    ): MemoItem {
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val newItem = MemoItem(
            content = content.trim(),
            dateIso = dateIso,
            timeText = timeText,
            repeatRule = repeatRule,
            createdAtIso = nowIso,
            updatedAtIso = nowIso,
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

    fun updateMemo(updated: MemoItem): MemoItem {
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val finalItem = updated.copy(updatedAtIso = nowIso)
        val current = getAllMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx != -1) {
            current[idx] = finalItem
            saveAll(current)
        }
        return finalItem
    }

    fun toggleDone(id: String): MemoItem? {
        val current = getAllMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx == -1) return null
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val nextDone = !current[idx].isDone
        val updated = current[idx].copy(
            isDone = nextDone,
            completedAtIso = if (nextDone) nowIso else null,
            updatedAtIso = nowIso
        )
        current[idx] = updated
        saveAll(current)
        return updated
    }

    fun deleteMemos(ids: Set<String>) {
        val remaining = getAllMemos().filterNot { ids.contains(it.id) }
        saveAll(remaining)
    }

    fun markSynced(id: String, notionPageId: String) {
        val current = getAllMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx != -1) {
            current[idx] = current[idx].copy(isSyncedToNotion = true, notionPageId = notionPageId)
            saveAll(current)
        }
    }

    // ---------- 최근 검색어 ----------

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) list.add(s)
        }
        return list
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val current = getRecentSearches().filterNot { it == clean }.toMutableList()
        current.add(0, clean)
        saveRecentSearches(current.take(12))
    }

    fun removeRecentSearch(query: String) {
        saveRecentSearches(getRecentSearches().filterNot { it == query })
    }

    fun clearRecentSearches() {
        saveRecentSearches(emptyList())
    }

    private fun saveRecentSearches(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, arr.toString()).apply()
    }

    // ---------- 노션 설정 ----------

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
        val DEFAULT_PROFILES = listOf(
            CategoryProfile("할 일", "#6CB4FF", "bell"),
            CategoryProfile("아이디어", "#9A7DFF", "bulb"),
            CategoryProfile("미분류", "#52D6C7", "list")
        )
        private const val KEY_MEMOS = "memos_json"
        private const val KEY_CATEGORY_PROFILES = "category_profiles_v2_json"
        private const val KEY_WIDGET_CONFIG_PREFIX = "widget_config_"
        private const val KEY_LAST_CATEGORY = "last_selected_category"
        private const val KEY_RECENT_SEARCHES = "recent_searches_json"
        private const val KEY_NOTION_TOKEN = "notion_token"
        private const val KEY_NOTION_DB_ID = "notion_database_id"
    }
}
