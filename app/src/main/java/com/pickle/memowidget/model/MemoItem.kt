package com.pickle.memowidget.model

import android.content.Context
import android.content.res.Configuration
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

data class SubItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isDone: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("text", text)
        put("isDone", isDone)
    }

    companion object {
        fun fromJson(obj: JSONObject): SubItem = SubItem(
            id = obj.optString("id", UUID.randomUUID().toString()),
            text = obj.optString("text", ""),
            isDone = obj.optBoolean("isDone", false)
        )
    }
}

data class WidgetConfig(
    val category: String = "전체",
    val pinImportant: Boolean = true,
    val showCompleted: Boolean = false,
    val bgEnabled: Boolean = true,
    val opacityPercent: Int = 55,
    val themeMode: String = THEME_DARK
) {
    fun isDarkTheme(context: Context): Boolean {
        return when (themeMode) {
            THEME_LIGHT -> false
            THEME_DARK -> true
            else -> {
                val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun themeLabel(): String {
        return when (themeMode) {
            THEME_LIGHT -> "라이트"
            THEME_DARK -> "다크"
            else -> "폰 설정 따름"
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("category", category)
        put("pinImportant", pinImportant)
        put("showCompleted", showCompleted)
        put("bgEnabled", bgEnabled)
        put("opacityPercent", opacityPercent.coerceIn(0, 100))
        put("themeMode", themeMode)
    }

    companion object {
        const val THEME_SYSTEM = "SYSTEM"
        const val THEME_LIGHT = "LIGHT"
        const val THEME_DARK = "DARK"

        fun fromJson(obj: JSONObject): WidgetConfig = WidgetConfig(
            category = obj.optString("category", "전체").ifBlank { "전체" },
            pinImportant = obj.optBoolean("pinImportant", true),
            showCompleted = obj.optBoolean("showCompleted", false),
            bgEnabled = obj.optBoolean("bgEnabled", true),
            opacityPercent = obj.optInt("opacityPercent", 55).coerceIn(0, 100),
            themeMode = obj.optString("themeMode", THEME_DARK).ifBlank { THEME_DARK }
        )
    }
}

data class MemoItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val dateIso: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val createdAtIso: String = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    val category: String = "할 일",
    val isStarred: Boolean = false,
    val isDone: Boolean = false,
    val subItems: List<SubItem> = emptyList(),
    val photoPaths: List<String> = emptyList(),
    val isSyncedToNotion: Boolean = false,
    val notionPageId: String? = null
) {
    fun formattedDisplayDate(): String {
        return try {
            val d = LocalDate.parse(dateIso, DateTimeFormatter.ISO_LOCAL_DATE)
            d.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일"))
        } catch (e: Exception) {
            dateIso
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("content", content)
        put("dateIso", dateIso)
        put("createdAtIso", createdAtIso)
        put("category", category)
        put("isStarred", isStarred)
        put("isDone", isDone)
        put("subItems", JSONArray().apply { subItems.forEach { put(it.toJson()) } })
        put("photoPaths", JSONArray().apply { photoPaths.forEach { put(it) } })
        put("isSyncedToNotion", isSyncedToNotion)
        put("notionPageId", notionPageId ?: "")
    }

    companion object {
        fun fromJson(obj: JSONObject): MemoItem {
            val fallbackDate = obj.optString("createdAtIso", "").take(10)
                .ifBlank { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }

            val subs = mutableListOf<SubItem>()
            val subArr = obj.optJSONArray("subItems")
            if (subArr != null) {
                for (i in 0 until subArr.length()) {
                    subs.add(SubItem.fromJson(subArr.getJSONObject(i)))
                }
            }

            val photos = mutableListOf<String>()
            val photoArr = obj.optJSONArray("photoPaths")
            if (photoArr != null) {
                for (i in 0 until photoArr.length()) {
                    val path = photoArr.optString(i)
                    if (path.isNotBlank()) photos.add(path)
                }
            }

            return MemoItem(
                id = obj.optString("id", UUID.randomUUID().toString()),
                content = obj.optString("content", ""),
                dateIso = obj.optString("dateIso", fallbackDate).ifBlank { fallbackDate },
                createdAtIso = obj.optString(
                    "createdAtIso",
                    ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                ),
                category = obj.optString("category", "할 일").ifBlank { "할 일" },
                isStarred = obj.optBoolean("isStarred", false),
                isDone = obj.optBoolean("isDone", false),
                subItems = subs,
                photoPaths = photos,
                isSyncedToNotion = obj.optBoolean("isSyncedToNotion", false),
                notionPageId = obj.optString("notionPageId", "").ifBlank { null }
            )
        }
    }
}
