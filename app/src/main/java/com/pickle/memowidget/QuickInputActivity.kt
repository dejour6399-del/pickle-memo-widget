package com.pickle.memowidget

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.chip.ChipGroup
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.model.MemoCategory
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class QuickInputActivity : AppCompatActivity() {

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_input)

        val editMemo = findViewById<EditText>(R.id.edit_quick_memo)
        val chipGroup = findViewById<ChipGroup>(R.id.chip_group_category)
        val btnSave = findViewById<Button>(R.id.btn_quick_save)
        val btnCancel = findViewById<Button>(R.id.btn_quick_cancel)

        editMemo.requestFocus()

        fun submitMemo() {
            val text = editMemo.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(this, "메모를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                return
            }

            val category = when (chipGroup.checkedChipId) {
                R.id.chip_todo -> MemoCategory.TODO
                R.id.chip_idea -> MemoCategory.IDEA
                else -> MemoCategory.UNCLASSIFIED
            }

            val repo = MemoRepository(this)
            val saved = repo.addMemo(text, category)
            MemoWidgetProvider.refreshAllWidgets(this)

            // 백그라운드에서 노션 전송 시도
            val token = repo.getNotionToken()
            val dbId = repo.getNotionDatabaseId()
            if (token.isNotBlank() && dbId.isNotBlank()) {
                bgScope.launch {
                    val result = NotionClient.createMemoPage(token, dbId, saved)
                    result.onSuccess { pageId ->
                        repo.markSynced(saved.id, pageId)
                        MemoWidgetProvider.refreshAllWidgets(applicationContext)
                    }
                }
            }

            Toast.makeText(this, "저장 완료", Toast.LENGTH_SHORT).show()
            finish()
        }

        btnSave.setOnClickListener { submitMemo() }
        btnCancel.setOnClickListener { finish() }

        editMemo.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitMemo()
                true
            } else {
                false
            }
        }
    }
}
