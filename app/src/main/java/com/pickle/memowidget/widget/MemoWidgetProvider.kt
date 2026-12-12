package com.pickle.memowidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.pickle.memowidget.MainActivity
import com.pickle.memowidget.QuickInputActivity
import com.pickle.memowidget.R
import com.pickle.memowidget.data.MemoRepository

class MemoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_DONE) {
            val memoId = intent.getStringExtra(EXTRA_MEMO_ID) ?: return
            MemoRepository(context).toggleDone(memoId)
            refreshAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_DONE = "com.pickle.memowidget.ACTION_TOGGLE_DONE"
        const val EXTRA_MEMO_ID = "extra_memo_id"

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MemoWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_memo_list)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_memo)

            // 헤더 제목 클릭 -> 앱(날짜별 모아보기) 열기
            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, openAppPending)

            // + 버튼 또는 빈 영역 클릭 -> 빠른 입력 팝업 열기
            val quickInputIntent = Intent(context, QuickInputActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val quickInputPending = PendingIntent.getActivity(
                context, 1, quickInputIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_add, quickInputPending)
            views.setOnClickPendingIntent(R.id.widget_empty_view, quickInputPending)

            // 리스트 어댑터 연결
            val serviceIntent = Intent(context, MemoWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_memo_list, serviceIntent)
            views.setEmptyView(R.id.widget_memo_list, R.id.widget_empty_view)

            // 리스트 항목 클릭 시 완료 토글 브로드캐스트 템플릿
            val toggleTemplate = Intent(context, MemoWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_DONE
            }
            val togglePending = PendingIntent.getBroadcast(
                context, 2, toggleTemplate,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_memo_list, togglePending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
