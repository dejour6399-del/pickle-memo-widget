package com.pickle.memowidget.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.pickle.memowidget.MemoDetailActivity

/** 위젯 항목 클릭: 동그라미는 완료 처리, 글자는 메모 열기. (위젯 클릭에서 화면을 열려면 액티비티를 거쳐야 함) */
class WidgetItemClickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val openUrl = intent.getStringExtra(EXTRA_OPEN_URL)
        val memoId = intent.getStringExtra(MemoWidgetProvider.EXTRA_MEMO_ID)
        if (!openUrl.isNullOrBlank()) {
            com.pickle.memowidget.ui.LinkHelper.openUrl(this, openUrl)
        } else if (memoId != null) {
            if (intent.getBooleanExtra(EXTRA_OPEN, false)) {
                startActivity(Intent(this, MemoDetailActivity::class.java).putExtra(MemoDetailActivity.EXTRA_MEMO_ID, memoId))
            } else {
                sendBroadcast(Intent(this, MemoWidgetProvider::class.java)
                    .setAction(MemoWidgetProvider.ACTION_TOGGLE_DONE)
                    .putExtra(MemoWidgetProvider.EXTRA_MEMO_ID, memoId))
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_OPEN = "extra_open"
        const val EXTRA_OPEN_URL = "extra_open_url"
    }
}
