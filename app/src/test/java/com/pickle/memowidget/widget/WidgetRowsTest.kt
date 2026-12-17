package com.pickle.memowidget.widget

import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.WidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WidgetRowsTest {
    private val today = LocalDate.of(2026, 12, 17)
    private fun m(t: String, date: String = "", time: String = "", star: Boolean = false, done: Boolean = false, created: String = "2026-12-01T00:00:00+09:00") =
        MemoItem(content = t, dateIso = date, timeText = time, isStarred = star, isDone = done, createdAtIso = created)

    private val memos = listOf(
        m("새것", created = "2026-12-10T00:00:00+09:00"),
        m("헌것", created = "2026-11-01T00:00:00+09:00"),
        m("중요", star = true),
        m("내일 9시", "2026-12-18", "오전 9:00"),
        m("오늘 오후", "2026-12-17", "오후 3:00"),
        m("오늘 오전", "2026-12-17", "오전 8:00"),
        m("날짜만", "2026-12-17"),
        m("다음주", "2026-12-21", "오전 10:00"),
        m("어제", "2026-12-16", "오전 10:00"),
        m("끝", done = true)
    )

    private fun names(c: WidgetConfig) = WidgetRows.build(memos, c, today).map {
        when (it) { is WidgetRow.Header -> "#${it.title}"; is WidgetRow.Divider -> "—"; is WidgetRow.Item -> it.memo.content }
    }

    @Test fun samsungStyleGroups() {
        assertEquals(
            listOf("중요", "#지난 알림", "어제", "#오늘", "오늘 오전", "오늘 오후", "#이번 주", "내일 9시", "#예정", "다음주", "#알림 없음", "새것", "날짜만", "헌것"),
            names(WidgetConfig(sortMode = WidgetConfig.SORT_ALARM_ASC, pinImportant = true))
        )
    }

    @Test fun completedAndNoPin() {
        val r = names(WidgetConfig(pinImportant = false, showCompleted = true))
        assertEquals(listOf("#완료됨", "끝"), r.takeLast(2))
        assertEquals("#지난 알림", r.first())
        assertEquals(10, r.count { !it.startsWith("#") && it != "—" })
    }

    @Test fun onlyChosenSections() {
        val c = WidgetConfig(pinImportant = true, hiddenSections = setOf("지난 알림", "오늘", "예정"))
        assertEquals(listOf("중요", "#이번 주", "내일 9시", "#알림 없음", "새것", "날짜만", "헌것"), names(c))
    }

    @Test fun noAlarmOnlyPickedCategories() {
        val list = memos + MemoItem(content = "계정메모", category = "계정") + MemoItem(content = "자동화메모", category = "자동화")
        val r = WidgetRows.build(list, WidgetConfig(noAlarmCategories = setOf("계정", "자동화")), today)
        val i = r.indexOfFirst { it is WidgetRow.Header && it.title == "알림 없음" }
        assertEquals(setOf("계정메모", "자동화메모"), r.drop(i + 1).map { (it as WidgetRow.Item).memo.content }.toSet())
    }

    @Test fun descendingAndCreated() {
        assertEquals("#예정", names(WidgetConfig(sortMode = WidgetConfig.SORT_ALARM_DESC, pinImportant = false)).first())
        assertEquals(listOf("중요", "—", "새것"), names(WidgetConfig(sortMode = WidgetConfig.SORT_CREATED)).take(3))
    }
}
