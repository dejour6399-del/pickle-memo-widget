package com.pickle.memowidget.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pickle.memowidget.MemoDetailActivity
import com.pickle.memowidget.R
import com.pickle.memowidget.data.AccountVault
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.MemoItem

/** 알람 시각에 알림을 띄우고, 재부팅·앱 업데이트·시간 변경 뒤에는 알람을 다시 건다. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = MemoRepository(context)
        if (intent.action == ACTION_ALARM) {
            val id = intent.data?.schemeSpecificPart ?: return
            val memo = repo.getMemoById(id) ?: return
            if (!memo.isDone) show(context, memo)
        } else {
            repo.resyncAlarms()
            // 앱 업데이트·재부팅 뒤 위젯이 빈 채로 남지 않게 다시 그린다.
            com.pickle.memowidget.widget.MemoWidgetProvider.refreshAllWidgets(context)
        }
    }

    private fun show(context: Context, memo: MemoItem) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "메모 알람", NotificationManager.IMPORTANCE_HIGH)
        )
        // 계정 메모는 제목만. 내용은 알림에 절대 넣지 않는다.
        val body = if (memo.category == AccountVault.ACCOUNT_CATEGORY) "🔒 내용은 앱에서 PIN으로 확인"
        else memo.subItems.joinToString("\n") { it.text }.ifBlank { memo.formattedDisplayDate() }

        val open = PendingIntent.getActivity(
            context, memo.id.hashCode(),
            Intent(context, MemoDetailActivity::class.java)
                .putExtra(MemoDetailActivity.EXTRA_MEMO_ID, memo.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        nm.notify(
            memo.id.hashCode(),
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_category_bell)
                .setContentTitle(memo.content)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }

    companion object {
        const val ACTION_ALARM = "com.pickle.memowidget.ACTION_ALARM"
        private const val CHANNEL = "memo_alarm"
    }
}
