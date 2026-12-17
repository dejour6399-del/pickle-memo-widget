package com.pickle.memowidget.data

import com.pickle.memowidget.model.MemoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 대시보드 숫자 = 목록 화면의 미완료 개수, 완료됨 목록은 항상 완료 항목 전부. */
class MemoFiltersTest {

    private val today = "2026-12-17"
    private val tomorrow = "2026-12-18"
    private val yesterday = "2026-12-16"
    private val account = AccountVault.ACCOUNT_CATEGORY

    private fun memo(
        title: String, date: String = "", category: String = "할 일",
        star: Boolean = false, done: Boolean = false, deleted: Boolean = false
    ) = MemoItem(
        content = title, dateIso = date, category = category,
        isStarred = star, isDone = done, isDeleted = deleted
    )

    private val sample = listOf(
        memo("오늘 할 일", today),
        memo("오늘 끝낸 일", today, done = true),
        memo("오늘 중요", today, star = true),
        memo("내일 일", tomorrow),
        memo("내일 끝낸 일", tomorrow, done = true),
        memo("어제 일", yesterday),
        memo("날짜 없음"),
        memo("중요 끝냄", star = true, done = true),
        memo("장보기", category = "쇼핑"),
        memo("장보기 끝", category = "쇼핑", done = true),
        memo("은행 계정", today, category = account, star = true),
        memo("메일 계정 끝", category = account, done = true),
        memo("휴지통 오늘", today, deleted = true),
        memo("휴지통 완료", done = true, deleted = true)
    )

    /** 목록 화면이 실제로 그리는 것: 미완료 카드 + (완료 표시 시) 완료 카드 */
    private fun listShown(mode: String, category: String? = null) =
        MemoFilters.forMode(sample, mode, today, category)

    @Test
    fun dashboardNumbersMatchListActiveCounts() {
        val modes = listOf(MemoFilters.TODAY, MemoFilters.UPCOMING, MemoFilters.IMPORTANT, MemoFilters.ALL)
        for (mode in modes) {
            val active = listShown(mode).count { !it.isDone }
            assertEquals("숫자 불일치: $mode", active, MemoFilters.dashboardCount(sample, mode, today))
        }
        for (cat in listOf("할 일", "쇼핑", account)) {
            val active = listShown(MemoFilters.CATEGORY, cat).count { !it.isDone }
            assertEquals("숫자 불일치: $cat", active, MemoFilters.dashboardCount(sample, MemoFilters.CATEGORY, today, cat))
        }
    }

    @Test
    fun expectedNumbers() {
        fun n(mode: String, cat: String? = null) = MemoFilters.dashboardCount(sample, mode, today, cat)
        assertEquals(2, n(MemoFilters.TODAY))        // 오늘 할 일, 오늘 중요 (계정·휴지통 제외)
        assertEquals(1, n(MemoFilters.UPCOMING))     // 내일 일
        assertEquals(1, n(MemoFilters.IMPORTANT))    // 오늘 중요
        assertEquals(6, n(MemoFilters.ALL))          // 계정 제외 미완료 6개
        assertEquals(5, n(MemoFilters.COMPLETED))    // 완료 5개 (계정 포함, 휴지통 제외)
        assertEquals(1, n(MemoFilters.CATEGORY, "쇼핑"))
        assertEquals(1, n(MemoFilters.CATEGORY, account))
    }

    @Test
    fun completedListAlwaysShowsEveryCompletedItem() {
        val shown = listShown(MemoFilters.COMPLETED)
        assertEquals(MemoFilters.dashboardCount(sample, MemoFilters.COMPLETED, today), shown.size)
        assertTrue(shown.all { it.isDone && !it.isDeleted })
        assertEquals(sample.count { it.isDone && !it.isDeleted }, shown.size)
        assertTrue("계정 완료 항목도 완료됨에 보여야 함", shown.any { it.category == account })
    }

    @Test
    fun completedSplitAddsUp() {
        // 목록에서 '완료된 메모 표시'를 켰을 때 상단 "미완료 N · 완료 M" 이 목록과 같은지
        for (mode in listOf(MemoFilters.TODAY, MemoFilters.UPCOMING, MemoFilters.IMPORTANT, MemoFilters.ALL)) {
            val items = listShown(mode)
            val active = items.count { !it.isDone }
            val done = items.count { it.isDone }
            assertEquals(items.size, active + done)
            assertEquals(MemoFilters.dashboardCount(sample, mode, today), active)
        }
    }

    @Test
    fun trashNeverCounted() {
        val all = MemoFilters.forMode(sample, MemoFilters.ALL, today) + listShown(MemoFilters.COMPLETED)
        assertTrue(all.none { it.isDeleted })
    }

    @Test
    fun emptyListIsZero() {
        for (mode in listOf(MemoFilters.TODAY, MemoFilters.UPCOMING, MemoFilters.IMPORTANT, MemoFilters.ALL, MemoFilters.COMPLETED)) {
            assertEquals(0, MemoFilters.dashboardCount(emptyList(), mode, today))
        }
    }
}
