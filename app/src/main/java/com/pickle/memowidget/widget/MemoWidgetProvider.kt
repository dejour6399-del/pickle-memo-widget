package com.pickle.memowidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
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
        when (intent.action) {
            ACTION_TOGGLE_DONE -> {
                val memoId = intent.getStringExtra(EXTRA_MEMO_ID) ?: return
                MemoRepository(context).toggleDone(memoId)
                refreshAllWidgets(context)
            }
            ACTION_CYCLE_CATEGORY -> {
                MemoRepository(context).cycleWidgetFilterCategory()
                refreshAllWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_DONE = "com.pickle.memowidget.ACTION_TOGGLE_DONE"
        const val ACTION_CYCLE_CATEGORY = "com.pickle.memowidget.ACTION_CYCLE_CATEGORY"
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
            val repo = MemoRepository(context)
            val currentFilter = repo.getWidgetFilterCategory()
            val views = RemoteViews(context.packageName, R.layout.widget_memo)

            views.setTextViewText(R.id.widget_category_header, "$currentFilter ▾")
            val cycleIntent = Intent(context, MemoWidgetProvider::class.java).apply {
                action = ACTION_CYCLE_CATEGORY
            }
            val cyclePending = PendingIntent.getBroadcast(
                context, 10, cycleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_category_header, cyclePending)

            val quickInputIntent = Intent(context, QuickInputActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (currentFilter != MemoRepository.FILTER_ALL) {
                    putExtra(QuickInputActivity.EXTRA_INITIAL_CATEGORY, currentFilter)
                }
            }
            val quickInputPending = PendingIntent.getActivity(
                context, 11, quickInputIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_add, quickInputPending)
            views.setOnClickPendingIntent(R.id.widget_empty_view, quickInputPending)

            val serviceIntent = Intent(context, MemoWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_memo_list, serviceIntent)
            views.setEmptyView(R.id.widget_memo_list, R.id.widget_empty_view)

            val toggleTemplate = Intent(context, MemoWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_DONE
            }
            val togglePending = PendingIntent.getBroadcast(
                context, 12, toggleTemplate,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_memo_list, togglePending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
