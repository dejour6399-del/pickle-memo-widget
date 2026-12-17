package com.pickle.memowidget.widget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.os.Bundle
import com.pickle.memowidget.data.MemoRepository

/** 위젯 머리(카테고리 이름)를 누르면 뜨는 카테고리 목록. 고르면 그 위젯에만 저장. */
class WidgetCategoryPickerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val repo = MemoRepository(this)
        val config = repo.getWidgetConfig(widgetId)
        // 계정 카테고리는 위젯 선택지에서 뺀다 (홈 화면 노출 금지)
        val names = listOf(MemoRepository.FILTER_ALL) +
            repo.getCategories().filter { it != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }
        val labels = names.map { if (it == MemoRepository.FILTER_ALL) "전체 리마인더" else it }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("카테고리")
            .setSingleChoiceItems(labels, names.indexOf(config.category).coerceAtLeast(0)) { dlg, which ->
                repo.saveWidgetConfig(widgetId, config.copy(category = names[which]))
                MemoWidgetProvider.refreshWidget(this, widgetId)
                dlg.dismiss()
            }
            .setNegativeButton("취소", null)
            .setOnDismissListener { finish() }
            .show()
    }
}
