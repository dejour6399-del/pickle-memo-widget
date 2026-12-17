package com.pickle.memowidget.data

import com.pickle.memowidget.model.MemoItem

/**
 * 대시보드 숫자와 목록 화면이 같은 규칙을 쓰도록 한 곳에 모은 필터.
 * 숫자 = forMode(...) 중 미완료 개수, 완료됨 숫자 = 완료 항목 개수.
 */
object MemoFilters {
    const val TODAY = "today"
    const val UPCOMING = "upcoming"
    const val IMPORTANT = "important"
    const val ALL = "all"
    const val NO_ALARM = "no_alarm"
    const val COMPLETED = "completed"
    const val CATEGORY = "category"

    /** 삭제되지 않은 메모(all) 중 그 화면에 속하는 메모. 완료 여부는 거르지 않는다. */
    fun forMode(all: List<MemoItem>, mode: String, today: String, category: String? = null): List<MemoItem> {
        val live = all.filter { !it.isDeleted }
        // 오늘·예정·중요·전체에는 계정 카테고리를 넣지 않는다 (계정은 자기 카테고리·완료됨에서만).
        val visible = live.filter { it.category != AccountVault.ACCOUNT_CATEGORY }
        return when (mode) {
            TODAY -> visible.filter { it.dateIso == today }
            UPCOMING -> visible.filter { it.dateIso.isNotBlank() && it.dateIso > today }
            IMPORTANT -> visible.filter { it.isStarred }
            NO_ALARM -> visible.filter { it.dateIso.isBlank() }
            COMPLETED -> live.filter { it.isDone }
            CATEGORY -> live.filter { it.category == category }
            else -> visible
        }
    }

    /** 대시보드에 보이는 숫자. 완료됨 칸은 완료 개수, 나머지는 미완료 개수. */
    fun dashboardCount(all: List<MemoItem>, mode: String, today: String, category: String? = null): Int {
        val items = forMode(all, mode, today, category)
        return if (mode == COMPLETED) items.size else items.count { !it.isDone }
    }
}
