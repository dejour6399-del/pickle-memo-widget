package com.pickle.memowidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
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
        when (intent.action) {
            ACTION_TOGGLE_DONE -> {
                val memoId = intent.getStringExtra(EXTRA_MEMO_ID) ?: return
                val repo = MemoRepository(context)
                val updated = repo.toggleDone(memoId, autoSyncDrive = false)
                refreshAllWidgets(context)
                if (updated?.category == MemoRepository.GEM_WORK_CATEGORY) {
                    val pendingResult = goAsync()
                    com.pickle.memowidget.data.DriveSyncManager.syncPendingAsync(
                        context.applicationContext
                    ) { _, _ ->
                        pendingResult.finish()
                    }
                }
            }
            ACTION_CYCLE_CATEGORY -> {
                val widgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    MemoRepository(context).cycleWidgetCategory(widgetId)
                    refreshWidget(context, widgetId)
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_DONE = "com.pickle.memowidget.ACTION_TOGGLE_DONE"
        const val ACTION_CYCLE_CATEGORY = "com.pickle.memowidget.ACTION_CYCLE_CATEGORY"
        const val EXTRA_MEMO_ID = "extra_memo_id"

        /** 삼성 리마인더처럼 슬라이더 가운데(50)에서도 글자가 또렷하게 배경을 진하게 깐다. 0이면 완전히 투명. */
        fun backgroundAlpha(opacityPercent: Int): Int {
            val s = opacityPercent.coerceIn(0, 100) / 100f
            return ((1 - (1 - s) * (1 - s)) * 255).toInt()
        }

        fun headerText(category: String): CharSequence {
            val name = if (category == MemoRepository.FILTER_ALL) "전체 리마인더" else category
            return android.text.SpannableStringBuilder("$name  ▼").apply {
                setSpan(android.text.style.RelativeSizeSpan(0.6f), name.length, length, 0)
            }
        }

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MemoWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_memo_list)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        fun refreshWidget(context: Context, widgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            manager.notifyAppWidgetViewDataChanged(intArrayOf(widgetId), R.id.widget_memo_list)
            updateWidget(context, manager, widgetId)
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val repo = MemoRepository(context)
            val config = repo.getWidgetConfig(appWidgetId)
            val isDark = config.isDarkTheme(context)
            val views = RemoteViews(context.packageName, R.layout.widget_memo)

            val bgColor = if (isDark) Color.BLACK else Color.parseColor("#DEDAD0")
            val bgAlpha = if (config.bgEnabled) backgroundAlpha(config.opacityPercent) else 0
            views.setInt(R.id.widget_bg_image, "setColorFilter", bgColor)
            views.setInt(R.id.widget_bg_image, "setImageAlpha", bgAlpha)

            val primaryTextColor = if (isDark) Color.WHITE else Color.parseColor("#262626")
            val secondaryTextColor = if (isDark) Color.parseColor("#CCFFFFFF") else Color.parseColor("#666666")
            val dividerColor = if (isDark) Color.parseColor("#33FFFFFF") else Color.parseColor("#26000000")

            views.setTextViewText(R.id.widget_category_header, headerText(config.category))
            views.setTextColor(R.id.widget_category_header, primaryTextColor)
            views.setTextColor(R.id.widget_empty_view, secondaryTextColor)
            views.setInt(R.id.widget_divider, "setBackgroundColor", dividerColor)

            val cycleIntent = Intent(context, WidgetCategoryPickerActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                data = Uri.parse("pickle-widget:$appWidgetId")
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val cyclePending = PendingIntent.getActivity(
                context, 1000 + appWidgetId, cycleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_category_header, cyclePending)

            views.setInt(R.id.widget_btn_add, "setColorFilter", primaryTextColor)
            views.setInt(R.id.widget_btn_camera, "setColorFilter", primaryTextColor)
            views.setImageViewResource(
                R.id.widget_btn_voice,
                if (isDark) R.drawable.ic_voice_rec_light else R.drawable.ic_voice_rec
            )

            fun buildQuickPending(requestBase: Int, mode: String): PendingIntent {
                val i = Intent(context, QuickInputActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    data = Uri.parse("pickle-quick:$mode:$appWidgetId")
                    putExtra(QuickInputActivity.EXTRA_LAUNCH_MODE, mode)
                    if (config.category != MemoRepository.FILTER_ALL) {
                        putExtra(QuickInputActivity.EXTRA_INITIAL_CATEGORY, config.category)
                    }
                }
                return PendingIntent.getActivity(
                    context, requestBase + appWidgetId, i,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            views.setOnClickPendingIntent(
                R.id.widget_btn_add,
                buildQuickPending(2000, QuickInputActivity.LAUNCH_MODE_CHECK)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_camera,
                buildQuickPending(2100, QuickInputActivity.LAUNCH_MODE_PHOTO)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_voice,
                buildQuickPending(2200, QuickInputActivity.LAUNCH_MODE_VOICE)
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context, 4000 + appWidgetId, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_bg_image, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_content_container, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_header_spacer, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_empty_view, openAppPending)

            val serviceIntent = Intent(context, MemoWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_memo_list, serviceIntent)
            views.setEmptyView(R.id.widget_memo_list, R.id.widget_empty_view)

            val toggleTemplate = Intent(context, WidgetItemClickActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
            }
            val togglePending = PendingIntent.getActivity(
                context, 3000 + appWidgetId, toggleTemplate,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_memo_list, togglePending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
