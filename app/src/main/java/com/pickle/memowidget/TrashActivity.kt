package com.pickle.memowidget

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.widget.MemoWidgetProvider

class TrashActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private lateinit var containerTrash: LinearLayout
    private lateinit var btnEmptyTrash: TextView
    private lateinit var txtEmptyState: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_trash)
        repo = MemoRepository(this)
        containerTrash = findViewById(R.id.container_trash_items)
        btnEmptyTrash = findViewById(R.id.btn_empty_trash)
        txtEmptyState = findViewById(R.id.txt_trash_empty)

        findViewById<View>(R.id.btn_trash_back).setOnClickListener { finish() }

        btnEmptyTrash.setOnClickListener {
            if (repo.countTrashed() == 0) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("휴지통 비우기")
                .setMessage("휴지통의 모든 메모를 영구 삭제할까요? 삭제 후에는 복원할 수 없어요.")
                .setPositiveButton("비우기") { _, _ ->
                    repo.emptyTrash()
                    Toast.makeText(this, "휴지통을 비웠어요.", Toast.LENGTH_SHORT).show()
                    renderTrash()
                }
                .setNegativeButton("취소", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        renderTrash()
    }

    private fun renderTrash() {
        containerTrash.removeAllViews()
        val items = repo.getTrashedMemos()
        btnEmptyTrash.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        txtEmptyState.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE

        val inflater = LayoutInflater.from(this)
        items.forEach { memo ->
            val card = inflater.inflate(R.layout.item_trash_memo, containerTrash, false)
            card.findViewById<TextView>(R.id.txt_trash_title).text = memo.content
            val delDate = (memo.deletedAtIso ?: memo.updatedAtIso).take(10)
            card.findViewById<TextView>(R.id.txt_trash_meta).text = "${memo.category} · 삭제일 $delDate"

            card.findViewById<View>(R.id.btn_trash_restore).setOnClickListener {
                repo.restoreMemo(memo.id)
                MemoWidgetProvider.refreshAllWidgets(this)
                Toast.makeText(this, "메모를 복원했어요.", Toast.LENGTH_SHORT).show()
                renderTrash()
            }

            card.findViewById<View>(R.id.btn_trash_purge).setOnClickListener {
                repo.permanentlyDeleteMemo(memo.id)
                Toast.makeText(this, "영구 삭제했어요.", Toast.LENGTH_SHORT).show()
                renderTrash()
            }

            containerTrash.addView(card)
        }
    }
}
