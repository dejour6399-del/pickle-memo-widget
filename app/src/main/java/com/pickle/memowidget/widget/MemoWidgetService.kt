package com.pickle.memowidget.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.pickle.memowidget.R
import com.pickle.memowidget.data.AccountVault
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.WidgetConfig
import java.time.LocalDate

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

    private var rows: List<WidgetRow> = emptyList()
    private var config: WidgetConfig = WidgetConfig()

    override fun onCreate() { loadData() }
    override fun onDataSetChanged() { loadData() }

    private fun loadData() {
        val repo = MemoRepository(context)
        config = repo.getWidgetConfig(appWidgetId)
        // 계정 메모도 제목만 보인다 (내용은 위젯에 그리지 않음)
        // 보안 규칙: 계정 카테고리 메모는 홈 위젯에 그리지 않는다 (잠금이 풀려 있어도 노출 금지)
        val memos = repo.getMemosForWidget(config)
            .filter { it.category != AccountVault.ACCOUNT_CATEGORY }
        rows = WidgetRows.build(memos, config, LocalDate.now()).take(60)
    }

    override fun onDestroy() { rows = emptyList() }
    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val isDark = config.isDarkTheme(context)
        val ink = if (isDark) Color.WHITE else Color.parseColor("#262626")
        val line = if (isDark) Color.parseColor("#33FFFFFF") else Color.parseColor("#26000000")
        return when (val row = rows.getOrNull(position)) {
            is WidgetRow.Header -> RemoteViews(context.packageName, R.layout.widget_item_section).apply {
                setViewVisibility(R.id.section_divider, if (row.divider) View.VISIBLE else View.GONE)
                setInt(R.id.section_divider, "setBackgroundColor", line)
                setTextViewText(R.id.section_title, row.title)
                setTextColor(R.id.section_title, ink)
            }
            is WidgetRow.Divider -> RemoteViews(context.packageName, R.layout.widget_item_section).apply {
                setInt(R.id.section_divider, "setBackgroundColor", line)
                setViewVisibility(R.id.section_title, View.GONE)
            }
            is WidgetRow.Item -> itemView(row.memo, isDark, ink)
            null -> RemoteViews(context.packageName, R.layout.widget_item_section)
        }
    }

    private fun itemView(item: MemoItem, isDark: Boolean, ink: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_item_memo)
        rv.setImageViewResource(
            R.id.item_check_circle,
            when {
                item.isDone -> R.drawable.ic_circle_checked
                isDark -> R.drawable.ic_circle_unchecked
                else -> R.drawable.ic_circle_unchecked_dark
            }
        )
        // 줄긋기·별 색은 글자 꾸밈(span)으로 넣는다. 글자 그리기 설정(paint flags)을 덮어쓰면 글자가 흐려진다.
        val text = SpannableStringBuilder(item.content.replace('\n', ' '))
        if (item.isDone) text.setSpan(StrikethroughSpan(), 0, text.length, 0)
        if (item.isStarred) {
            val start = text.length
            text.append("  ★")
            text.setSpan(ForegroundColorSpan(Color.parseColor("#FFC107")), start, text.length, 0)
        }
        rv.setTextViewText(R.id.item_content, text)
        val textColor = if (item.isDone) (ink and 0x00FFFFFF) or (0x88 shl 24) else ink
        rv.setTextColor(R.id.item_content, textColor)
        // 사진 첨부 표시는 이모지 대신 글자 옆 라인 아이콘(ic_widget_photo)으로 그린다.
        // 색은 글자와 같은 ink, 완료 항목은 글자와 같은 0x88 불투명도를 쓴다.
        val hasPhoto = item.photoPaths.isNotEmpty() && item.category != AccountVault.ACCOUNT_CATEGORY
        rv.setViewVisibility(R.id.item_photo_icon, if (hasPhoto) View.VISIBLE else View.GONE)
        if (hasPhoto) {
            rv.setInt(R.id.item_photo_icon, "setColorFilter", ink)
            rv.setInt(R.id.item_photo_icon, "setImageAlpha", if (item.isDone) 0x88 else 0xFF)
        }
        // 동그라미 = 완료, 글자·사진 아이콘 = 메모 열기
        rv.setOnClickFillInIntent(R.id.item_check_circle, Intent().putExtra(MemoWidgetProvider.EXTRA_MEMO_ID, item.id))
        val openIntent = Intent()
            .putExtra(MemoWidgetProvider.EXTRA_MEMO_ID, item.id)
            .putExtra(WidgetItemClickActivity.EXTRA_OPEN, true)
        rv.setOnClickFillInIntent(R.id.item_content, openIntent)
        rv.setOnClickFillInIntent(R.id.item_photo_icon, openIntent)
        val firstUrl = com.pickle.memowidget.ui.LinkHelper.extractFirstUrl(item)
        if (firstUrl != null) {
            rv.setViewVisibility(R.id.item_link_btn, View.VISIBLE)
            rv.setInt(
                R.id.item_link_btn,
                "setColorFilter",
                if (isDark) Color.parseColor("#60A5FA") else Color.parseColor("#2563EB")
            )
            rv.setOnClickFillInIntent(
                R.id.item_link_btn,
                Intent()
                    .putExtra(MemoWidgetProvider.EXTRA_MEMO_ID, item.id)
                    .putExtra(WidgetItemClickActivity.EXTRA_OPEN_URL, firstUrl)
            )
        } else {
            rv.setViewVisibility(R.id.item_link_btn, View.GONE)
        }
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 2
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = false
}
