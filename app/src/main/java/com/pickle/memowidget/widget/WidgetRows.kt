package com.pickle.memowidget.widget

import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.WidgetConfig
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 위젯 한 줄: 묶음 제목이거나 메모. divider=true 면 위에 구분선을 긋는다. */
sealed class WidgetRow {
    data class Header(val title: String, val divider: Boolean) : WidgetRow()
    data class Divider(val unused: Unit = Unit) : WidgetRow()
    data class Item(val memo: MemoItem) : WidgetRow()
}

object WidgetRows {
    private val TIME = Regex("""(오전|오후) (\d{1,2}):(\d{2})""")

    /** 알림이 있는 메모의 정렬 키 "yyyy-MM-dd HH:mm", 없으면 null. */
    fun alarmKey(m: MemoItem): String? {
        if (m.dateIso.isBlank()) return null
        val (amPm, h, mm) = TIME.matchEntire(m.timeText.trim())?.destructured ?: return null
        val hour = h.toInt() % 12 + if (amPm == "오후") 12 else 0
        return "%s %02d:%s".format(m.dateIso, hour, mm)
    }

    private val BUCKETS = WidgetConfig.SECTIONS.dropLast(1)

    fun bucket(dateIso: String, today: LocalDate): String {
        val d = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return "예정"
        val sunday = today.plusDays((7 - today.dayOfWeek.value).toLong())
        return when {
            d.isBefore(today) -> "지난 알림"
            d == today -> "오늘"
            !d.isAfter(sunday) -> "이번 주"
            else -> "예정"
        }
    }

    fun dateLabel(dateIso: String, today: LocalDate): String {
        val d = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return dateIso
        return when (d) {
            today -> "오늘"
            today.plusDays(1) -> "내일"
            else -> d.format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN))
        }
    }

    fun build(memos: List<MemoItem>, config: WidgetConfig, today: LocalDate): List<WidgetRow> {
        val active = memos.filter { !it.isDone }
        val done = memos.filter { it.isDone }.sortedByDescending { it.completedAtIso ?: it.updatedAtIso }
        val pinned = if (config.pinImportant) active.filter { it.isStarred } else emptyList()
        val rest = active - pinned.toSet()

        val rows = mutableListOf<WidgetRow>()
        fun section(title: String?, items: List<MemoItem>) {
            if (items.isEmpty() || title in config.hiddenSections) return
            if (title != null) rows += WidgetRow.Header(title, divider = rows.isNotEmpty())
            else if (rows.isNotEmpty()) rows += WidgetRow.Divider()
            items.forEach { rows += WidgetRow.Item(it) }
        }

        section(null, pinned.sortedWith(order(config)))
        if (config.sortMode == WidgetConfig.SORT_CREATED) {
            section(if (rows.isEmpty()) null else "", rest.sortedByDescending { it.createdAtIso })
        } else {
            val (withAlarm, noAlarm) = rest.partition { alarmKey(it) != null }
            // 묶음: 지난 알림 → 오늘 → 이번 주(일요일까지) → 예정 → 알림 없음
            val byBucket = withAlarm.sortedWith(order(config)).groupBy { bucket(it.dateIso, today) }
            val buckets = if (config.sortMode == WidgetConfig.SORT_ALARM_DESC) BUCKETS.reversed() else BUCKETS
            buckets.forEach { b -> byBucket[b]?.let { section(b, it) } }
            val picked = config.noAlarmCategories
            section("알림 없음", noAlarm.filter { picked.isEmpty() || it.category in picked }.sortedByDescending { it.createdAtIso })
        }
        if (config.showCompleted) section("완료됨", done)
        // 제목이 빈 묶음(만든 날짜 정렬)은 구분선만 남긴다
        return rows.map { if (it is WidgetRow.Header && it.title.isEmpty()) WidgetRow.Divider() else it }
    }

    private fun order(config: WidgetConfig): Comparator<MemoItem> {
        val asc = compareBy<MemoItem, String?>(nullsLast()) { alarmKey(it) }.thenByDescending { it.createdAtIso }
        return when (config.sortMode) {
            WidgetConfig.SORT_ALARM_DESC -> compareByDescending<MemoItem, String?>(nullsFirst()) { alarmKey(it) }.thenByDescending { it.createdAtIso }
            WidgetConfig.SORT_CREATED -> compareByDescending { it.createdAtIso }
            else -> asc
        }
    }
}
