package com.pickle.memowidget.alarm

import com.pickle.memowidget.model.MemoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AlarmTimeTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun ms(t: String) = LocalDateTime.parse(t).atZone(zone).toInstant().toEpochMilli()
    private val now = ms("2026-12-17T08:00:00")
    private val memo = MemoItem(content = "병원", dateIso = "2026-12-17", timeText = "오전 9:00")
    private fun at(m: MemoItem) = AlarmTime.triggerAt(m, now, zone)

    @Test fun parsesKoreanTime() {
        assertEquals(ms("2026-12-17T09:00:00"), at(memo))
        assertEquals(ms("2026-12-17T21:05:00"), at(memo.copy(timeText = "오후 9:05")))
        assertEquals(ms("2026-12-17T12:30:00"), at(memo.copy(timeText = "오후 12:30")))
        assertEquals(ms("2026-12-18T00:10:00"), at(memo.copy(dateIso = "2026-12-18", timeText = "오전 12:10")))
    }

    @Test fun editMovesAlarm() {
        assertEquals(ms("2026-12-20T09:00:00"), at(memo.copy(dateIso = "2026-12-20")))
    }

    @Test fun noAlarmWhenDoneDeletedPastOrIncomplete() {
        assertNull(at(memo.copy(isDone = true)))
        assertNull(at(memo.copy(isDeleted = true)))
        assertNull(at(memo.copy(timeText = "오전 7:00")))
        assertNull(at(memo.copy(timeText = "")))
        assertNull(at(memo.copy(dateIso = "")))
        assertNull(at(memo.copy(timeText = "25시")))
    }
}
