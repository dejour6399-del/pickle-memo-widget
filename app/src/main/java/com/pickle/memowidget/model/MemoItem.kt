package com.pickle.memowidget.model

import android.content.Context
import android.content.res.Configuration
import com.pickle.memowidget.R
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

data class CategoryProfile(
    val name: String,
    val colorHex: String = "#6CB4FF",
    val iconKey: String = "bell"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("colorHex", colorHex)
        put("iconKey", iconKey)
    }

    companion object {
        val PALETTE = listOf(
            "#DC9496", "#F0B089", "#E8C872", "#9BC19B",
            "#8FB8D8", "#E5A07D", "#DF9BB4", "#B4A3CF"
        )

        val ICON_KEYS = listOf(
            "notes", "todo", "ideas", "work", "schedule", "time",
            "goals", "reminder", "study", "plan", "focus", "growth",
            "milestone", "deepwork", "break", "mindset", "selflove", "rest",
            "journal", "travel", "memories", "celebrate", "shopping", "important"
        )

        val SORBET_ICON_KEYS = listOf(
            "book", "checklist", "bubble", "camera", "flower", "envelope",
            "phone", "music", "citrus", "juice", "hibiscus", "clock",
            "ribbon", "sun", "vinyl", "star", "heart", "calendar"
        )

        fun iconResFor(key: String, themeMode: String = "clay"): Int {
            if (themeMode == "sorbet") {
                return when (key) {
                    "book", "notes", "list", "study", "journal", "pen" -> R.drawable.ic_sorbet_book
                    "checklist", "todo", "bell" -> R.drawable.ic_sorbet_checklist
                    "bubble", "ideas", "bulb", "mindset" -> R.drawable.ic_sorbet_bubble
                    "camera", "memories" -> R.drawable.ic_sorbet_camera
                    "flower", "plan", "home", "growth" -> R.drawable.ic_sorbet_flower
                    "envelope", "work", "deepwork" -> R.drawable.ic_sorbet_envelope
                    "phone", "reminder" -> R.drawable.ic_sorbet_phone
                    "music", "focus" -> R.drawable.ic_sorbet_music
                    "citrus", "goals", "shopping", "cart", "food" -> R.drawable.ic_sorbet_citrus
                    "juice", "break" -> R.drawable.ic_sorbet_juice
                    "hibiscus", "travel", "plane", "car" -> R.drawable.ic_sorbet_hibiscus
                    "clock", "time" -> R.drawable.ic_sorbet_clock
                    "ribbon", "milestone", "celebrate", "gift", "bolt" -> R.drawable.ic_sorbet_ribbon
                    "sun", "rest" -> R.drawable.ic_sorbet_sun
                    "vinyl" -> R.drawable.ic_sorbet_vinyl
                    "star", "important" -> R.drawable.ic_sorbet_star
                    "heart", "selflove" -> R.drawable.ic_sorbet_heart
                    "calendar", "schedule" -> R.drawable.ic_sorbet_calendar
                    else -> R.drawable.ic_sorbet_book
                }
            }
            return when (key) {
                "notes", "list", "book" -> R.drawable.ic_pastel_notes
                "todo", "bell", "checklist" -> R.drawable.ic_pastel_todo
                "ideas", "bulb", "bubble" -> R.drawable.ic_pastel_ideas
                "work", "envelope" -> R.drawable.ic_pastel_work
                "schedule", "calendar" -> R.drawable.ic_pastel_schedule
                "time", "clock" -> R.drawable.ic_pastel_time
                "goals", "citrus" -> R.drawable.ic_pastel_goals
                "reminder", "phone" -> R.drawable.ic_pastel_reminder
                "study" -> R.drawable.ic_pastel_study
                "plan", "home", "flower" -> R.drawable.ic_pastel_plan
                "focus", "music", "vinyl" -> R.drawable.ic_pastel_focus
                "growth" -> R.drawable.ic_pastel_growth
                "milestone", "bolt", "ribbon" -> R.drawable.ic_pastel_milestone
                "deepwork", "wrench" -> R.drawable.ic_pastel_deepwork
                "break", "juice" -> R.drawable.ic_pastel_break
                "mindset", "people" -> R.drawable.ic_pastel_mindset
                "selflove", "heart" -> R.drawable.ic_pastel_selflove
                "rest", "paw", "sun" -> R.drawable.ic_pastel_rest
                "journal", "pen" -> R.drawable.ic_pastel_journal
                "travel", "plane", "car", "hibiscus" -> R.drawable.ic_pastel_travel
                "memories", "camera" -> R.drawable.ic_pastel_memories
                "celebrate", "gift" -> R.drawable.ic_pastel_celebrate
                "shopping", "cart", "food" -> R.drawable.ic_pastel_shopping
                "important", "star" -> R.drawable.ic_pastel_important
                else -> R.drawable.ic_pastel_notes
            }
        }

        fun fromJson(obj: JSONObject): CategoryProfile = CategoryProfile(
            name = obj.optString("name", "할 일").ifBlank { "할 일" },
            colorHex = obj.optString("colorHex", "#6CB4FF").ifBlank { "#6CB4FF" },
            iconKey = obj.optString("iconKey", "bell").ifBlank { "bell" }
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

    fun themeLabel(): String = when (themeMode) {
        THEME_LIGHT -> "라이트"
        THEME_DARK -> "다크"
        else -> "폰 설정 따름"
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
    val timeText: String = "",
    val repeatRule: String = "반복 안 함",
    val createdAtIso: String = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    val updatedAtIso: String = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    val completedAtIso: String? = null,
    val category: String = "할 일",
    val isStarred: Boolean = false,
    val isDone: Boolean = false,
    val subItems: List<SubItem> = emptyList(),
    val photoPaths: List<String> = emptyList(),
    val isSyncedToNotion: Boolean = false,
    val notionPageId: String? = null,
    val isDeleted: Boolean = false,
    val deletedAtIso: String? = null,
    val isDriveDirty: Boolean = false,
    val driveSyncedAtIso: String? = null
) {
    fun hasLink(): Boolean {
        val text = content + " " + subItems.joinToString(" ") { it.text }
        return text.contains("http://", ignoreCase = true) ||
            text.contains("https://", ignoreCase = true) ||
            text.contains("www.", ignoreCase = true)
    }

    fun formattedDisplayDate(): String {
        if (dateIso.isBlank()) return ""
        return try {
            val d = LocalDate.parse(dateIso, DateTimeFormatter.ISO_LOCAL_DATE)
            val base = d.format(DateTimeFormatter.ofPattern("M월 d일"))
            if (timeText.isNotBlank()) "$base, $timeText" else base
        } catch (e: Exception) {
            dateIso
        }
    }

    fun formattedCompletedDate(): String {
        val raw = completedAtIso ?: return ""
        return try {
            val dt = ZonedDateTime.parse(raw)
            dt.format(DateTimeFormatter.ofPattern("완료 날짜: M월 d일 a h:mm"))
        } catch (e: Exception) {
            "완료됨"
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("content", content)
        put("dateIso", dateIso)
        put("timeText", timeText)
        put("repeatRule", repeatRule)
        put("createdAtIso", createdAtIso)
        put("updatedAtIso", updatedAtIso)
        put("completedAtIso", completedAtIso ?: "")
        put("category", category)
        put("isStarred", isStarred)
        put("isDone", isDone)
        put("subItems", JSONArray().apply { subItems.forEach { put(it.toJson()) } })
        put("photoPaths", JSONArray().apply { photoPaths.forEach { put(it) } })
        put("isSyncedToNotion", isSyncedToNotion)
        put("notionPageId", notionPageId ?: "")
        put("isDeleted", isDeleted)
        put("deletedAtIso", deletedAtIso ?: "")
        put("isDriveDirty", isDriveDirty)
        put("driveSyncedAtIso", driveSyncedAtIso ?: "")
    }

    companion object {
        fun fromJson(obj: JSONObject): MemoItem {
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

            val created = obj.optString(
                "createdAtIso",
                ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            )
            return MemoItem(
                id = obj.optString("id", UUID.randomUUID().toString()),
                content = obj.optString("content", ""),
                dateIso = obj.optString("dateIso", ""),
                timeText = obj.optString("timeText", ""),
                repeatRule = obj.optString("repeatRule", "반복 안 함").ifBlank { "반복 안 함" },
                createdAtIso = created,
                updatedAtIso = obj.optString("updatedAtIso", created).ifBlank { created },
                completedAtIso = obj.optString("completedAtIso", "").ifBlank { null },
                category = obj.optString("category", "할 일").ifBlank { "할 일" },
                isStarred = obj.optBoolean("isStarred", false),
                isDone = obj.optBoolean("isDone", false),
                subItems = subs,
                photoPaths = photos,
                isSyncedToNotion = obj.optBoolean("isSyncedToNotion", false),
                notionPageId = obj.optString("notionPageId", "").ifBlank { null },
                isDeleted = obj.optBoolean("isDeleted", false),
                deletedAtIso = obj.optString("deletedAtIso", "").ifBlank { null },
                isDriveDirty = obj.optBoolean("isDriveDirty", false),
                driveSyncedAtIso = obj.optString("driveSyncedAtIso", "").ifBlank { null }
            )
        }
    }
}
