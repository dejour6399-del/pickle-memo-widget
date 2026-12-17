package com.pickle.memowidget.alarm

import com.pickle.memowidget.model.MemoItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** 메모가 알람을 울려야 하는 시각(밀리초). 완료·휴지통·날짜/시간 없음·지난 시각이면 null. */
object AlarmTime {
    private val TIME = Regex("""(오전|오후) (\d{1,2}):(\d{2})""")

    fun triggerAt(memo: MemoItem, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (memo.isDone || memo.isDeleted) return null
        val (amPm, h, m) = TIME.matchEntire(memo.timeText.trim())?.destructured ?: return null
        val at = runCatching {
            val hour = h.toInt() % 12 + if (amPm == "오후") 12 else 0
            LocalDate.parse(memo.dateIso).atTime(LocalTime.of(hour, m.toInt()))
                .atZone(zone).toInstant().toEpochMilli()
        }.getOrNull() ?: return null
        return at.takeIf { it > now }
    }
}
