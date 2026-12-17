package com.pickle.memowidget.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.pickle.memowidget.model.MemoItem

/** 저장된 메모 전체를 보고 알람을 다시 맞춘다. 저장할 때와 재부팅 뒤에 부른다. */
object AlarmScheduler {
    private const val PREFS = "pickle_alarm_prefs"
    private const val KEY_IDS = "scheduled_ids"

    fun sync(context: Context, memos: List<MemoItem>) {
        val am = context.getSystemService(AlarmManager::class.java)
        val nm = context.getSystemService(NotificationManager::class.java)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()

        // 예전 예약은 모두 취소하고 지금 상태대로 다시 건다 (수정·삭제·완료가 한 번에 반영된다).
        old.forEach { am.cancel(pending(context, it)) }
        val live = memos.filter { !it.isDone && !it.isDeleted }.map { it.id }.toSet()
        (old + memos.map { it.id }).filter { it !in live }.forEach { nm.cancel(it.hashCode()) }

        val now = System.currentTimeMillis()
        val scheduled = mutableSetOf<String>()
        for (memo in memos) {
            val at = AlarmTime.triggerAt(memo, now) ?: continue
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, memo.id))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, memo.id))
            scheduled += memo.id
        }
        prefs.edit().putStringSet(KEY_IDS, scheduled).apply()
    }

    private fun pending(context: Context, id: String): PendingIntent = PendingIntent.getBroadcast(
        context, id.hashCode(),
        Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_ALARM)
            .setData(Uri.parse("pickle-alarm:$id")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
