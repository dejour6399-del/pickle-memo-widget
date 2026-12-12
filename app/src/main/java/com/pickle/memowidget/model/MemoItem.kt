package com.pickle.memowidget.model

import org.json.JSONObject
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class MemoCategory(val label: String) {
    UNCLASSIFIED("미분류"),
    TODO("할 일"),
    IDEA("아이디어");

    companion object {
        fun fromLabel(label: String): MemoCategory {
            return entries.firstOrNull { it.label == label } ?: UNCLASSIFIED
        }
    }
}

data class MemoItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val createdAtIso: String = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    val category: MemoCategory = MemoCategory.UNCLASSIFIED,
    val isDone: Boolean = false,
    val isSyncedToNotion: Boolean = false,
    val notionPageId: String? = null
) {
    fun formattedShortDate(): String {
        return try {
            val dt = ZonedDateTime.parse(createdAtIso)
            dt.format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
        } catch (e: Exception) {
            createdAtIso.take(16)
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("content", content)
        put("createdAtIso", createdAtIso)
        put("category", category.label)
        put("isDone", isDone)
        put("isSyncedToNotion", isSyncedToNotion)
        put("notionPageId", notionPageId ?: "")
    }

    companion object {
        fun fromJson(obj: JSONObject): MemoItem = MemoItem(
            id = obj.optString("id", UUID.randomUUID().toString()),
            content = obj.optString("content", ""),
            createdAtIso = obj.optString("createdAtIso", ""),
            category = MemoCategory.fromLabel(obj.optString("category", "미분류")),
            isDone = obj.optBoolean("isDone", false),
            isSyncedToNotion = obj.optBoolean("isSyncedToNotion", false),
            notionPageId = obj.optString("notionPageId", "").ifBlank { null }
        )
    }
}
