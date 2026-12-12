package com.pickle.memowidget.widget

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.pickle.memowidget.R
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.MemoItem

class MemoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return MemoRemoteViewsFactory(applicationContext)
    }
}

private class MemoRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<MemoItem> = emptyList()

    override fun onCreate() {
        loadData()
    }

    override fun onDataSetChanged() {
        loadData()
    }

    private fun loadData() {
        items = MemoRepository(context).getAllMemos().take(20)
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val item = items[position]
        val rv = RemoteViews(context.packageName, R.layout.widget_item_memo)

        rv.setTextViewText(R.id.item_check_icon, if (item.isDone) "☑" else "☐")
        rv.setTextViewText(R.id.item_content, item.content)

        val flags = if (item.isDone) {
            Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
        } else {
            Paint.ANTI_ALIAS_FLAG
        }
        rv.setInt(R.id.item_content, "setPaintFlags", flags)

        val syncMark = if (item.isSyncedToNotion) " · 노션✓" else " · 로컬"
        rv.setTextViewText(
            R.id.item_meta,
            "${item.formattedShortDate()} · ${item.category.label}$syncMark"
        )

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
