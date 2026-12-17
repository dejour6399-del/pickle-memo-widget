package com.pickle.memowidget.data

import android.content.Context
import com.pickle.memowidget.alarm.AlarmScheduler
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

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("pickle_memo_prefs", Context.MODE_PRIVATE)

    // ---------- 카테고리 프로필 ----------

    fun getCategoryProfiles(): List<CategoryProfile> {
        val raw = prefs.getString(KEY_CATEGORY_PROFILES, null)
        if (!raw.isNullOrBlank()) {
            val arr = JSONArray(raw)
            val list = mutableListOf<CategoryProfile>()
            for (i in 0 until arr.length()) {
                list.add(CategoryProfile.fromJson(arr.getJSONObject(i)))
            }
            if (list.isNotEmpty()) {
                var changed = false
                if (list.none { it.name == AccountVault.ACCOUNT_CATEGORY }) {
                    list.add(CategoryProfile(AccountVault.ACCOUNT_CATEGORY, "#75B2F8", "gif_94_lock"))
                    changed = true
                }
                if (list.none { it.name == GEM_WORK_CATEGORY }) {
                    list.add(CategoryProfile(GEM_WORK_CATEGORY, "#57D2C6", "gif_409_wrench"))
                    changed = true
                }
                if (changed) saveProfiles(list)
                return list
            }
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
            val updatedMemos = getRawMemos().map {
                if (it.category == oldName) it.copy(category = cleanNew) else it
            }
            saveAll(updatedMemos)
        }
        return true
    }

    /** 순서 바꾸기: delta -1 = 위로, +1 = 아래로 */
    fun moveCategory(name: String, delta: Int) {
        val list = getCategoryProfiles().toMutableList()
        val i = list.indexOfFirst { it.name == name }; val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i)); saveProfiles(list)
    }

    /** 메모가 하나도 없는 카테고리만 삭제 (계정·Gem's 업무는 보호). 지웠으면 true */
    fun deleteCategory(name: String): Boolean {
        if (name == AccountVault.ACCOUNT_CATEGORY || name == GEM_WORK_CATEGORY) return false
        if (getAllMemos().any { it.category == name }) return false
        saveProfiles(getCategoryProfiles().filter { it.name != name }); return true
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
        val options = listOf(FILTER_ALL) + getCategories().filter { it != AccountVault.ACCOUNT_CATEGORY }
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

    private fun getRawMemos(): List<MemoItem> {
        val raw = prefs.getString(KEY_MEMOS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<MemoItem>()
        for (i in 0 until arr.length()) {
            list.add(MemoItem.fromJson(arr.getJSONObject(i)))
        }
        return list
    }

    fun getAllMemos(): List<MemoItem> {
        return getRawMemos().filter { !it.isDeleted }.sortedWith(
            compareBy<MemoItem> { it.isDone }
                .thenByDescending { it.isStarred }
                .thenByDescending { it.updatedAtIso }
        )
    }

    fun getTrashedMemos(): List<MemoItem> {
        return getRawMemos().filter { it.isDeleted }
            .sortedByDescending { it.deletedAtIso ?: it.updatedAtIso }
    }

    fun countTrashed(): Int = getRawMemos().count { it.isDeleted }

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

    // 숫자는 목록 화면과 같은 MemoFilters 규칙으로 센다 (어긋나지 않게 한 곳에서 계산).
    private fun todayIso(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    private fun count(mode: String, category: String? = null): Int =
        MemoFilters.dashboardCount(getAllMemos(), mode, todayIso(), category)

    fun countByCategory(category: String): Int = count(MemoFilters.CATEGORY, category)
    fun countToday(): Int = count(MemoFilters.TODAY)
    fun countUpcoming(): Int = count(MemoFilters.UPCOMING)
    fun countImportant(): Int = count(MemoFilters.IMPORTANT)
    fun countActiveAll(): Int = count(MemoFilters.ALL)
    fun countNoAlarm(): Int = count(MemoFilters.NO_ALARM)
    fun countCompleted(): Int = count(MemoFilters.COMPLETED)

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
        val baseItem = MemoItem(
            content = content.trim(),
            dateIso = dateIso,
            timeText = timeText,
            repeatRule = repeatRule,
            createdAtIso = nowIso,
            updatedAtIso = nowIso,
            category = category,
            source = MemoItem.SOURCE_MY_TODO,
            isStarred = isStarred,
            subItems = subItems,
            photoPaths = photoPaths,
            isDriveDirty = (category == GEM_WORK_CATEGORY)
        )
        // 노션 라우팅 분류(브랜드·직업 유형)를 함께 기록한다. 계정 카테고리는 분류하지 않는다.
        val classified = NotionClient.classifyMemo(baseItem)
        val newItem = baseItem.copy(
            brand = classified.brand,
            taskType = classified.taskType,
            contentHash = baseItem.computeContentHash()
        )
        val current = getRawMemos().toMutableList()
        current.add(0, newItem)
        saveAll(current)
        setLastSelectedCategory(category)
        if (category == GEM_WORK_CATEGORY) {
            DriveSyncManager.syncPendingAsync(appContext)
        }
        return newItem
    }

    fun updateMemo(updated: MemoItem): MemoItem {
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val current = getRawMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx == -1) return updated

        val old = current[idx]
        val wasGem = old.category == GEM_WORK_CATEGORY
        val isGem = updated.category == GEM_WORK_CATEGORY
        val classified = NotionClient.classifyMemo(updated)
        val finalItem = updated.copy(
            brand = classified.brand,
            taskType = classified.taskType,
            contentHash = updated.computeContentHash(),
            updatedAtIso = nowIso,
            isDriveDirty = if (isGem) true else false,
            isSyncedToNotion = false
        )
        current[idx] = finalItem
        saveAll(current)

        if (wasGem && !isGem) {
            addPendingDriveDeleteId(finalItem.id)
        }
        if (wasGem || isGem) {
            DriveSyncManager.syncPendingAsync(appContext)
        }
        return finalItem
    }

    fun toggleDone(id: String, autoSyncDrive: Boolean = true): MemoItem? {
        val current = getRawMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx == -1) return null
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val nextDone = !current[idx].isDone
        val isGem = current[idx].category == GEM_WORK_CATEGORY
        val updated = current[idx].copy(
            isDone = nextDone,
            completedAtIso = if (nextDone) nowIso else null,
            updatedAtIso = nowIso,
            isSyncedToNotion = false,
            isDriveDirty = if (isGem) true else current[idx].isDriveDirty
        )
        current[idx] = updated
        saveAll(current)
        if (isGem && autoSyncDrive) {
            DriveSyncManager.syncPendingAsync(appContext)
        }
        return updated
    }

    fun deleteMemos(ids: Set<String>) {
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        var touchedGem = false
        val updated = getRawMemos().map {
            if (ids.contains(it.id)) {
                val isGem = it.category == GEM_WORK_CATEGORY
                if (isGem) touchedGem = true
                it.copy(
                    isDeleted = true,
                    deletedAtIso = nowIso,
                    updatedAtIso = nowIso,
                    isDriveDirty = if (isGem) true else it.isDriveDirty
                )
            } else it
        }
        saveAll(updated)
        if (touchedGem) DriveSyncManager.syncPendingAsync(appContext)
    }

    fun restoreMemo(id: String) {
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        var touchedGem = false
        val updated = getRawMemos().map {
            if (it.id == id) {
                val isGem = it.category == GEM_WORK_CATEGORY
                if (isGem) touchedGem = true
                it.copy(
                    isDeleted = false,
                    deletedAtIso = null,
                    updatedAtIso = nowIso,
                    isDriveDirty = if (isGem) true else it.isDriveDirty
                )
            } else it
        }
        saveAll(updated)
        if (touchedGem) DriveSyncManager.syncPendingAsync(appContext)
    }

    fun permanentlyDeleteMemo(id: String) {
        val raw = getRawMemos()
        val target = raw.firstOrNull { it.id == id }
        saveAll(raw.filterNot { it.id == id })
        if (target?.category == GEM_WORK_CATEGORY) {
            addPendingDriveDeleteId(id)
            DriveSyncManager.syncPendingAsync(appContext)
        }
    }

    fun emptyTrash() {
        val raw = getRawMemos()
        val gemIds = raw.filter { it.isDeleted && it.category == GEM_WORK_CATEGORY }.map { it.id }
        saveAll(raw.filterNot { it.isDeleted })
        if (gemIds.isNotEmpty()) {
            gemIds.forEach { addPendingDriveDeleteId(it) }
            DriveSyncManager.syncPendingAsync(appContext)
        }
    }

    fun bulkImportLines(rawText: String, category: String): Int {
        val lines = rawText.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return 0
        val existing = getRawMemos().toMutableList()
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val createdItems = mutableListOf<MemoItem>()
        for (line in lines) {
            val trimmed = line.trimStart()
            val isSub = (line.startsWith(" ") || line.startsWith("	") || trimmed.startsWith("- ") || trimmed.startsWith("• ") || trimmed.startsWith("* ")) && createdItems.isNotEmpty()
            if (isSub) {
                val subText = trimmed.removePrefix("- ").removePrefix("• ").removePrefix("* ").trim()
                if (subText.isNotEmpty()) {
                    val last = createdItems.removeAt(createdItems.lastIndex)
                    createdItems.add(last.copy(subItems = last.subItems + SubItem(text = subText)))
                }
            } else {
                val cleanTitle = trimmed.removePrefix("- ").removePrefix("• ").removePrefix("* ").trim()
                if (cleanTitle.isNotEmpty()) {
                    createdItems.add(
                        MemoItem(
                            content = cleanTitle,
                            dateIso = "",
                            createdAtIso = nowIso,
                            updatedAtIso = nowIso,
                            category = category,
                            isDriveDirty = (category == GEM_WORK_CATEGORY)
                        )
                    )
                }
            }
        }
        if (createdItems.isEmpty()) return 0
        existing.addAll(0, createdItems)
        saveAll(existing)
        if (category == GEM_WORK_CATEGORY) {
            DriveSyncManager.syncPendingAsync(appContext)
        }
        return createdItems.size
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        val catArr = JSONArray()
        // 보안 규칙: 계정 카테고리는 JSON 백업 내보내기에서 완전 제외
        getCategoryProfiles()
            .filter { it.name != AccountVault.ACCOUNT_CATEGORY }
            .forEach { catArr.put(it.toJson()) }
        root.put("categories", catArr)
        val memoArr = JSONArray()
        // 보안 규칙: 계정 카테고리는 JSON 백업 내보내기에서 완전 제외
        getRawMemos()
            .filter { it.category != AccountVault.ACCOUNT_CATEGORY }
            .forEach { memoArr.put(it.toJson()) }
        root.put("memos", memoArr)
        return root.toString(2)
    }

    fun importBackupJson(rawJson: String): Int {
        // 편집기·메모장이 붙이는 UTF-8 BOM(\uFEFF)을 먼저 떼어낸다.
        val cleaned = rawJson.trim().removePrefix("\uFEFF").trim()
        val root = JSONObject(cleaned)
        val catArr = root.optJSONArray("categories")
        if (catArr != null && catArr.length() > 0) {
            val existingCats = getCategoryProfiles().toMutableList()
            for (i in 0 until catArr.length()) {
                val c = CategoryProfile.fromJson(catArr.getJSONObject(i))
                if (c.name.isNotBlank() && existingCats.none { it.name == c.name }) {
                    existingCats.add(c)
                }
            }
            saveProfiles(existingCats)
        }
        val memoArr = root.optJSONArray("memos") ?: return 0
        val existingMemos = getRawMemos().toMutableList()
        val existingIds = existingMemos.map { it.id }.toMutableSet()
        var added = 0
        for (i in 0 until memoArr.length()) {
            val m = MemoItem.fromJson(memoArr.getJSONObject(i))
            if (m.content.isNotBlank() && !existingIds.contains(m.id)) {
                existingMemos.add(0, m)
                existingIds.add(m.id)
                added++
            }
        }
        if (added > 0) saveAll(existingMemos)
        return added
    }

    fun markSynced(
        id: String,
        notionPageId: String,
        notionLastEditedTime: String? = null,
        brand: String? = null,
        taskType: String? = null,
        contentHash: String? = null
    ) {
        val current = getRawMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx != -1) {
            val old = current[idx]
            current[idx] = old.copy(
                isSyncedToNotion = true,
                notionPageId = notionPageId,
                notionLastEditedTime = notionLastEditedTime ?: old.notionLastEditedTime,
                brand = brand ?: old.brand,
                taskType = taskType ?: old.taskType,
                contentHash = contentHash ?: old.contentHash,
                hasConflict = false
            )
            saveAll(current)
        }
    }

    /** 노션에서 가져온 원격 변경을 로컬에 반영한다. */
    fun applyPulledMemo(pulled: MemoItem) {
        val current = getRawMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == pulled.id }
        if (idx != -1) {
            current[idx] = pulled
            saveAll(current)
        }
    }

    fun markConflict(id: String, hasConflict: Boolean) {
        val current = getRawMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx != -1) {
            current[idx] = current[idx].copy(hasConflict = hasConflict)
            saveAll(current)
        }
    }

    // ---------- Gem's 업무 Drive 동기화 ----------

    fun getDriveWebhookUrl(): String = prefs.getString(KEY_DRIVE_WEBHOOK_URL, "") ?: ""
    fun getDriveWebhookSecret(): String = prefs.getString(KEY_DRIVE_WEBHOOK_SECRET, "") ?: ""

    fun saveDriveWebhookConfig(url: String, secret: String) {
        prefs.edit()
            .putString(KEY_DRIVE_WEBHOOK_URL, url.trim())
            .putString(KEY_DRIVE_WEBHOOK_SECRET, secret.trim())
            .apply()
    }

    fun getDirtyDriveMemos(): List<MemoItem> =
        getRawMemos().filter { it.category == GEM_WORK_CATEGORY && it.isDriveDirty }

    fun markDriveSynced(id: String) {
        val nowIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val current = getRawMemos().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx != -1) {
            current[idx] = current[idx].copy(isDriveDirty = false, driveSyncedAtIso = nowIso)
            saveAll(current)
        }
    }

    fun getPendingDriveDeleteIds(): Set<String> =
        prefs.getStringSet(KEY_DRIVE_PENDING_DELETES, emptySet())?.toSet() ?: emptySet()

    fun addPendingDriveDeleteId(id: String) {
        val next = getPendingDriveDeleteIds().toMutableSet().apply { add(id) }
        prefs.edit().putStringSet(KEY_DRIVE_PENDING_DELETES, next).apply()
    }

    fun removePendingDriveDeleteId(id: String) {
        val next = getPendingDriveDeleteIds().toMutableSet().apply { remove(id) }
        prefs.edit().putStringSet(KEY_DRIVE_PENDING_DELETES, next).apply()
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
        AlarmScheduler.sync(appContext, list)
    }

    fun resyncAlarms() = AlarmScheduler.sync(appContext, getRawMemos())

    companion object {
        const val FILTER_ALL = "전체"
        const val GEM_WORK_CATEGORY = "Gem's 업무"
        val DEFAULT_PROFILES = listOf(
            CategoryProfile("할 일", "#9987F6", "gif_4490_check_box_empty"),
            CategoryProfile("아이디어", "#F8CF47", "gif_4094_arrow_trending_up"),
            CategoryProfile(GEM_WORK_CATEGORY, "#57D2C6", "gif_409_wrench"),
            CategoryProfile("계정", "#75B2F8", "gif_94_lock"),
            CategoryProfile("미분류", "#F47B7B", "gif_56_file_text")
        )
        private const val KEY_MEMOS = "memos_json"
        private const val KEY_CATEGORY_PROFILES = "category_profiles_v2_json"
        private const val KEY_WIDGET_CONFIG_PREFIX = "widget_config_"
        private const val KEY_LAST_CATEGORY = "last_selected_category"
        private const val KEY_RECENT_SEARCHES = "recent_searches_json"
        private const val KEY_NOTION_TOKEN = "notion_token"
        private const val KEY_NOTION_DB_ID = "notion_database_id"
        private const val KEY_DRIVE_WEBHOOK_URL = "drive_webhook_url"
        private const val KEY_DRIVE_WEBHOOK_SECRET = "drive_webhook_secret"
        private const val KEY_DRIVE_PENDING_DELETES = "drive_pending_delete_ids"
    }
}
