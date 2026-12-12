package com.pickle.memowidget.data

import android.content.Context
import com.pickle.memowidget.model.MemoCategory
import com.pickle.memowidget.model.MemoItem
import org.json.JSONArray

class MemoRepository(context: Context) {

    private val prefs = context.getSharedPreferences("pickle_memo_prefs", Context.MODE_PRIVATE)

    fun getAllMemos(): List<MemoItem> {
        val raw = prefs.getString(KEY_MEMOS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<MemoItem>()
        for (i in 0 until arr.length()) {
            list.add(MemoItem.fromJson(arr.getJSONObject(i)))
        }
        return list.sortedByDescending { it.createdAtIso }
    }

    fun addMemo(content: String, category: MemoCategory): MemoItem {
        val newItem = MemoItem(content = content.trim(), category = category)
        val current = getAllMemos().toMutableList()
        current.add(0, newItem)
        saveAll(current)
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
        private const val KEY_MEMOS = "memos_json"
        private const val KEY_NOTION_TOKEN = "notion_token"
        private const val KEY_NOTION_DB_ID = "notion_database_id"
    }
}
