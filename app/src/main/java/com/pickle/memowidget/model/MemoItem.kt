package com.pickle.memowidget.model

import android.content.Context
import android.content.res.Configuration
import com.pickle.memowidget.R
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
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
    val iconKey: String = "gif_4490_check_box_empty"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("colorHex", colorHex)
        put("iconKey", iconKey)
    }

    companion object {
        val PALETTE = listOf(
            "#F47B7B", "#EE9B49", "#F8CF47", "#B2DC72",
            "#75B2F8", "#57D2C6", "#DF8CD8", "#9987F6"
        )

        // 업로드된 35종 Lordicon GIF 아이콘 키
        val ICON_KEYS = listOf(
            "gif_1103_confetti",
            "gif_1140_warning_triangle",
            "gif_12_layers",
            "gif_120_folder",
            "gif_146_cart",
            "gif_153_bar_chart_vertical_grow",
            "gif_18_location_pin",
            "gif_188_microphone",
            "gif_19_magnifier",
            "gif_237_star",
            "gif_261_emoji_smile",
            "gif_27_globe",
            "gif_2815_ghost",
            "gif_3090_mail_open_document",
            "gif_35_pencil",
            "gif_364_calendar_dots",
            "gif_367_info_circle",
            "gif_392_credit_card_back",
            "gif_400_bookmark",
            "gif_4014_calculator_simple",
            "gif_4073_email",
            "gif_409_wrench",
            "gif_4092_book",
            "gif_4094_arrow_trending_up",
            "gif_4489_check_circle_empty",
            "gif_4490_check_box_empty",
            "gif_45_clock",
            "gif_4566_house_medical",
            "gif_478_desktop",
            "gif_54_image_mountain",
            "gif_56_file_text",
            "gif_61_camera",
            "gif_63_home",
            "gif_64_wifi",
            "gif_94_lock"
        )

        fun gifRawResFor(key: String): Int? = when (key) {
            "gif_1103_confetti" -> R.raw.gif_1103_confetti
            "gif_1140_warning_triangle" -> R.raw.gif_1140_warning_triangle
            "gif_12_layers" -> R.raw.gif_12_layers
            "gif_120_folder" -> R.raw.gif_120_folder
            "gif_146_cart" -> R.raw.gif_146_cart
            "gif_153_bar_chart_vertical_grow" -> R.raw.gif_153_bar_chart_vertical_grow
            "gif_18_location_pin" -> R.raw.gif_18_location_pin
            "gif_188_microphone" -> R.raw.gif_188_microphone
            "gif_19_magnifier" -> R.raw.gif_19_magnifier
            "gif_237_star" -> R.raw.gif_237_star
            "gif_261_emoji_smile" -> R.raw.gif_261_emoji_smile
            "gif_27_globe" -> R.raw.gif_27_globe
            "gif_2815_ghost" -> R.raw.gif_2815_ghost
            "gif_3090_mail_open_document" -> R.raw.gif_3090_mail_open_document
            "gif_35_pencil" -> R.raw.gif_35_pencil
            "gif_364_calendar_dots" -> R.raw.gif_364_calendar_dots
            "gif_367_info_circle" -> R.raw.gif_367_info_circle
            "gif_392_credit_card_back" -> R.raw.gif_392_credit_card_back
            "gif_400_bookmark" -> R.raw.gif_400_bookmark
            "gif_4014_calculator_simple" -> R.raw.gif_4014_calculator_simple
            "gif_4073_email" -> R.raw.gif_4073_email
            "gif_409_wrench" -> R.raw.gif_409_wrench
            "gif_4092_book" -> R.raw.gif_4092_book
            "gif_4094_arrow_trending_up" -> R.raw.gif_4094_arrow_trending_up
            "gif_4489_check_circle_empty" -> R.raw.gif_4489_check_circle_empty
            "gif_4490_check_box_empty" -> R.raw.gif_4490_check_box_empty
            "gif_45_clock" -> R.raw.gif_45_clock
            "gif_4566_house_medical" -> R.raw.gif_4566_house_medical
            "gif_478_desktop" -> R.raw.gif_478_desktop
            "gif_54_image_mountain" -> R.raw.gif_54_image_mountain
            "gif_56_file_text" -> R.raw.gif_56_file_text
            "gif_61_camera" -> R.raw.gif_61_camera
            "gif_63_home" -> R.raw.gif_63_home
            "gif_64_wifi" -> R.raw.gif_64_wifi
            "gif_94_lock" -> R.raw.gif_94_lock
            // 기존 저장된 아이콘 키도 새 Lordicon GIF로 자동 연결
            "notes", "list", "checklist" -> R.raw.gif_56_file_text
            "todo", "bell", "reminder", "phone" -> R.raw.gif_4490_check_box_empty
            "ideas", "bulb", "bubble", "mindset" -> R.raw.gif_4094_arrow_trending_up
            "work", "envelope", "deepwork", "wrench" -> R.raw.gif_409_wrench
            "schedule", "calendar", "plan" -> R.raw.gif_364_calendar_dots
            "time", "clock" -> R.raw.gif_45_clock
            "study", "book", "journal" -> R.raw.gif_4092_book
            "pen" -> R.raw.gif_35_pencil
            "rest", "sun", "home", "flower" -> R.raw.gif_63_home
            "memories", "camera" -> R.raw.gif_61_camera
            "cart" -> R.raw.gif_146_cart
            "star" -> R.raw.gif_237_star
            "lock" -> R.raw.gif_94_lock
            "bolt", "goals", "milestone", "growth", "focus", "ribbon" -> R.raw.gif_4094_arrow_trending_up
            "break", "citrus", "food", "juice", "paw", "selflove", "heart" -> R.raw.gif_261_emoji_smile
            "celebrate", "gift", "music", "vinyl" -> R.raw.gif_1103_confetti
            "car", "plane", "travel", "hibiscus" -> R.raw.gif_27_globe
            "important" -> R.raw.gif_237_star
            "people" -> R.raw.gif_261_emoji_smile
            "shopping" -> R.raw.gif_146_cart
            "num1", "num2", "num3", "num4", "num5", "num6", "num7", "num8", "num9", "num10" -> R.raw.gif_12_layers
            else -> null
        }

        // 예전 키(파스텔·샤벳 시절)도 그대로 읽히도록 모두 새 아이콘으로 연결한다.
        fun iconResFor(key: String): Int = when (key) {
            "notes", "list", "checklist" -> R.drawable.ic_cat_list
            "todo", "bell", "reminder", "phone" -> R.drawable.ic_category_bell
            "ideas", "bulb", "bubble", "mindset" -> R.drawable.ic_cat_bulb
            "work", "envelope", "deepwork", "wrench" -> R.drawable.ic_cat_wrench
            "schedule", "calendar", "plan" -> R.drawable.ic_calendar
            "time", "clock" -> R.drawable.ic_cat_clock
            "goals", "milestone", "bolt", "ribbon", "growth", "focus", "music", "vinyl" -> R.drawable.ic_cat_bolt
            "study", "book", "journal" -> R.drawable.ic_cat_book
            "pen" -> R.drawable.ic_cat_pen
            "break", "juice", "food", "citrus" -> R.drawable.ic_cat_food
            "selflove", "heart" -> R.drawable.ic_cat_heart
            "rest", "sun", "home", "flower" -> R.drawable.ic_cat_home
            "paw" -> R.drawable.ic_cat_paw
            "people" -> R.drawable.ic_cat_people
            "travel", "plane", "hibiscus" -> R.drawable.ic_cat_plane
            "car" -> R.drawable.ic_cat_car
            "memories", "camera" -> R.drawable.ic_camera
            "celebrate", "gift" -> R.drawable.ic_cat_gift
            "shopping", "cart" -> R.drawable.ic_cat_cart
            "important", "star" -> R.drawable.ic_star_filled
            "num1" -> R.drawable.ic_cat_num1
            "num2" -> R.drawable.ic_cat_num2
            "num3" -> R.drawable.ic_cat_num3
            "num4" -> R.drawable.ic_cat_num4
            "num5" -> R.drawable.ic_cat_num5
            "num6" -> R.drawable.ic_cat_num6
            "num7" -> R.drawable.ic_cat_num7
            "num8" -> R.drawable.ic_cat_num8
            "num9" -> R.drawable.ic_cat_num9
            "num10" -> R.drawable.ic_cat_num10
            else -> R.drawable.ic_cat_list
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
    val opacityPercent: Int = DEFAULT_OPACITY,
    val themeMode: String = THEME_DARK,
    val sortMode: String = SORT_ALARM_ASC,
    /** 위젯에서 숨길 묶음 이름 (지난 알림·오늘·이번 주·예정·알림 없음). 중요는 pinImportant 로 정한다. */
    val hiddenSections: Set<String> = emptySet(),
    /** '알림 없음' 묶음에 보일 카테고리. 비어 있으면 모두. */
    val noAlarmCategories: Set<String> = emptySet()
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
        put("sortMode", sortMode)
        put("hiddenSections", JSONArray(hiddenSections.toList()))
        put("noAlarmCategories", JSONArray(noAlarmCategories.toList()))
    }

    companion object {
        const val THEME_SYSTEM = "SYSTEM"
        const val THEME_LIGHT = "LIGHT"
        const val THEME_DARK = "DARK"
        const val SORT_ALARM_ASC = "ALARM_ASC"
        const val SORT_ALARM_DESC = "ALARM_DESC"
        const val SORT_CREATED = "CREATED"
        const val DEFAULT_OPACITY = 70
        val SECTIONS = listOf("지난 알림", "오늘", "이번 주", "예정", "알림 없음")

        fun sortLabel(mode: String): String = when (mode) {
            SORT_ALARM_DESC -> "알림 시간 (내림차순)"
            SORT_CREATED -> "만든 날짜 (최신순)"
            else -> "알림 시간 (오름차순)"
        }

        fun fromJson(obj: JSONObject): WidgetConfig = WidgetConfig(
            category = obj.optString("category", "전체").ifBlank { "전체" },
            pinImportant = obj.optBoolean("pinImportant", true),
            showCompleted = obj.optBoolean("showCompleted", false),
            bgEnabled = obj.optBoolean("bgEnabled", true),
            opacityPercent = obj.optInt("opacityPercent", DEFAULT_OPACITY).coerceIn(0, 100),
            themeMode = obj.optString("themeMode", THEME_DARK).ifBlank { THEME_DARK },
            sortMode = obj.optString("sortMode", SORT_ALARM_ASC).ifBlank { SORT_ALARM_ASC },
            hiddenSections = obj.optJSONArray("hiddenSections")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
            noAlarmCategories = obj.optJSONArray("noAlarmCategories")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
        )
    }
}

data class MemoItem(
    val id: String = UUID.randomUUID().toString(),
    val clientUuid: String = UUID.randomUUID().toString(),
    val content: String,
    val dateIso: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val timeText: String = "",
    val repeatRule: String = "반복 안 함",
    val createdAtIso: String = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    val updatedAtIso: String = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    val completedAtIso: String? = null,
    val category: String = "할 일",
    val brand: String = BRAND_COMMON,
    val taskType: String = TASK_TYPE_GENERAL,
    val source: String = SOURCE_MY_TODO,
    val isStarred: Boolean = false,
    val isDone: Boolean = false,
    val subItems: List<SubItem> = emptyList(),
    val photoPaths: List<String> = emptyList(),
    val isSyncedToNotion: Boolean = false,
    val notionPageId: String? = null,
    val notionLastEditedTime: String? = null,
    val hasConflict: Boolean = false,
    val contentHash: String = "",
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

    fun extractFirstUrl(): String? {
        val combined = content + " " + subItems.joinToString(" ") { it.text }
        val match = Regex("https?://[^\\s<>\"'\\)]+", RegexOption.IGNORE_CASE).find(combined)
        return match?.value?.trimEnd('.', ',', ';', ')', ']')
    }

    fun computeContentHash(): String {
        val normalizedContent = content.trim().lowercase().replace(Regex("\\s+"), " ")
        val urlPart = extractFirstUrl()?.lowercase() ?: ""
        val attachmentPart = photoPaths.sorted().joinToString("|") { path ->
            path.substringAfterLast('/').substringAfterLast('\\').lowercase()
        }
        val raw = "$normalizedContent|$urlPart|$attachmentPart"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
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
        put("clientUuid", clientUuid.ifBlank { id })
        put("content", content)
        put("dateIso", dateIso)
        put("timeText", timeText)
        put("repeatRule", repeatRule)
        put("createdAtIso", createdAtIso)
        put("updatedAtIso", updatedAtIso)
        put("completedAtIso", completedAtIso ?: "")
        put("category", category)
        put("brand", brand.ifBlank { BRAND_COMMON })
        put("taskType", taskType.ifBlank { TASK_TYPE_GENERAL })
        put("source", source.ifBlank { SOURCE_MY_TODO })
        put("isStarred", isStarred)
        put("isDone", isDone)
        put("subItems", JSONArray().apply { subItems.forEach { put(it.toJson()) } })
        put("photoPaths", JSONArray().apply { photoPaths.forEach { put(it) } })
        put("isSyncedToNotion", isSyncedToNotion)
        put("notionPageId", notionPageId ?: "")
        put("notionLastEditedTime", notionLastEditedTime ?: "")
        put("hasConflict", hasConflict)
        put("contentHash", contentHash.ifBlank { computeContentHash() })
        put("isDeleted", isDeleted)
        put("deletedAtIso", deletedAtIso ?: "")
        put("isDriveDirty", isDriveDirty)
        put("driveSyncedAtIso", driveSyncedAtIso ?: "")
    }

    companion object {
        const val BRAND_DEJOUR = "드쥬르"
        const val BRAND_YEONGIL = "영일"
        const val BRAND_COMMON = "공통"

        const val SOURCE_MY_TODO = "마이투두"
        const val SOURCE_IPHONE_PWA = "아이폰PWA"

        const val TASK_TYPE_GENERAL = "일반업무"
        const val TASK_TYPE_CONTENT_PLAN = "콘텐츠기획"
        const val TASK_TYPE_SITE_UPLOAD = "현장업로드"
        const val TASK_TYPE_REELS = "릴스"
        const val TASK_TYPE_BLOG = "블로그"
        const val TASK_TYPE_REVIEW = "리뷰"
        const val TASK_TYPE_CAROUSEL = "캐러셀"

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
            val id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() }
            val clientUuid = obj.optString("clientUuid", "")
                .ifBlank { obj.optString("client_uuid", "") }
                .ifBlank { id }
            val base = MemoItem(
                id = id,
                clientUuid = clientUuid,
                content = obj.optString("content", ""),
                dateIso = obj.optString("dateIso", ""),
                timeText = obj.optString("timeText", ""),
                repeatRule = obj.optString("repeatRule", "반복 안 함").ifBlank { "반복 안 함" },
                createdAtIso = created,
                updatedAtIso = obj.optString("updatedAtIso", created).ifBlank { created },
                completedAtIso = obj.optString("completedAtIso", "").ifBlank { null },
                category = obj.optString("category", "할 일").ifBlank { "할 일" },
                brand = obj.optString("brand", BRAND_COMMON).ifBlank { BRAND_COMMON },
                taskType = obj.optString("taskType", TASK_TYPE_GENERAL).ifBlank { TASK_TYPE_GENERAL },
                source = obj.optString("source", SOURCE_MY_TODO).ifBlank { SOURCE_MY_TODO },
                isStarred = obj.optBoolean("isStarred", false),
                isDone = obj.optBoolean("isDone", false),
                subItems = subs,
                photoPaths = photos,
                isSyncedToNotion = obj.optBoolean("isSyncedToNotion", false),
                notionPageId = obj.optString("notionPageId", "").ifBlank { null },
                notionLastEditedTime = obj.optString("notionLastEditedTime", "").ifBlank { null },
                hasConflict = obj.optBoolean("hasConflict", false),
                contentHash = obj.optString("contentHash", ""),
                isDeleted = obj.optBoolean("isDeleted", false),
                deletedAtIso = obj.optString("deletedAtIso", "").ifBlank { null },
                isDriveDirty = obj.optBoolean("isDriveDirty", false),
                driveSyncedAtIso = obj.optString("driveSyncedAtIso", "").ifBlank { null }
            )
            return if (base.contentHash.isBlank()) base.copy(contentHash = base.computeContentHash()) else base
        }
    }
}
