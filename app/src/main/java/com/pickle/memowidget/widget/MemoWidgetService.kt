package com.pickle.memowidget.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.pickle.memowidget.R
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.WidgetConfig

class MemoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        return MemoRemoteViewsFactory(applicationContext, widgetId)
    }
}

private class MemoRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<MemoItem> = emptyList()
    private var config: WidgetConfig = WidgetConfig()

    override fun onCreate() { loadData() }
    override fun onDataSetChanged() { loadData() }

    private fun loadData() {
        val repo = MemoRepository(context)
        config = repo.getWidgetConfig(appWidgetId)
        items = repo.getMemosForWidget(config).filter { it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }.take(30)
    }

    override fun onDestroy() { items = emptyList() }
    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val item = items[position]
        val isDark = config.isDarkTheme(context)
        val rv = RemoteViews(context.packageName, R.layout.widget_item_memo)

        val circleRes = when {
            item.isDone -> R.drawable.ic_circle_checked
            isDark -> R.drawable.ic_circle_unchecked
            else -> R.drawable.ic_circle_unchecked_dark
        }
        rv.setImageViewResource(R.id.item_check_circle, circleRes)

        val isAccountLocked = item.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY
        val suffix = buildString {
            // no lock icon on widget
            if (item.isStarred) append(" ★")
            if (!isAccountLocked && item.subItems.isNotEmpty()) append(" ☑${item.subItems.size}")
            if (!isAccountLocked && item.photoPaths.isNotEmpty()) append(" 📷")
        }
        rv.setTextViewText(R.id.item_content, item.content + suffix)

        val textColor = when {
            item.isDone && isDark -> Color.parseColor("#88FFFFFF")
            item.isDone && !isDark -> Color.parseColor("#88111111")
            isDark -> Color.WHITE
            else -> Color.parseColor("#4A342A")
        }
        rv.setTextColor(R.id.item_content, textColor)

        val flags = if (item.isDone) {
            Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
        } else {
            Paint.ANTI_ALIAS_FLAG
        }
        rv.setInt(R.id.item_content, "setPaintFlags", flags)

        val fillInIntent = Intent().apply {
            putExtra(MemoWidgetProvider.EXTRA_MEMO_ID, item.id)
        }
        rv.setOnClickFillInIntent(R.id.item_root, fillInIntent)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
