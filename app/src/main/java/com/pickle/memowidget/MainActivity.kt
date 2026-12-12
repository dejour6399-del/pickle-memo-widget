package com.pickle.memowidget

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private lateinit var adapter: MemoTimelineAdapter
    private lateinit var txtEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repo = MemoRepository(this)
        txtEmpty = findViewById(R.id.txt_main_empty)

        val recycler = findViewById<RecyclerView>(R.id.recycler_memos)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = MemoTimelineAdapter { item ->
            repo.toggleDone(item.id)
            MemoWidgetProvider.refreshAllWidgets(this)
            reloadList()
        }
        recycler.adapter = adapter

        findViewById<Button>(R.id.btn_main_add).setOnClickListener {
            startActivity(Intent(this, QuickInputActivity::class.java))
        }

        findViewById<Button>(R.id.btn_main_sync).setOnClickListener {
            syncPendingToNotion()
        }

        findViewById<Button>(R.id.btn_main_settings).setOnClickListener {
            showNotionSettingsDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        reloadList()
    }

    private fun reloadList() {
        val items = repo.getAllMemos()
        adapter.submitList(items)
        txtEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun syncPendingToNotion() {
        val token = repo.getNotionToken()
        val dbId = repo.getNotionDatabaseId()
        if (token.isBlank() || dbId.isBlank()) {
            Toast.makeText(this, "먼저 노션 설정을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            showNotionSettingsDialog()
            return
        }

        val pending = repo.getAllMemos().filter { !it.isSyncedToNotion }
        if (pending.isEmpty()) {
            Toast.makeText(this, "모든 메모가 이미 동기화되었습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            var successCount = 0
            pending.forEach { memo ->
                NotionClient.createMemoPage(token, dbId, memo).onSuccess { pageId ->
                    repo.markSynced(memo.id, pageId)
                    successCount++
                }
            }
            MemoWidgetProvider.refreshAllWidgets(this@MainActivity)
            reloadList()
            Toast.makeText(
                this@MainActivity,
                "${successCount}/${pending.size}건 노션 동기화 완료",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showNotionSettingsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val editToken = EditText(this).apply {
            hint = "Notion Integration Token (secret_...)"
            setText(repo.getNotionToken())
        }
        val editDbId = EditText(this).apply {
            hint = "Notion Database ID (32자리)"
            setText(repo.getNotionDatabaseId())
        }
        container.addView(editToken)
        container.addView(editDbId)

        AlertDialog.Builder(this)
            .setTitle("노션 연동 설정")
            .setView(container)
            .setPositiveButton("저장") { _, _ ->
                repo.saveNotionConfig(editToken.text.toString(), editDbId.text.toString())
                Toast.makeText(this, "설정이 저장되었습니다.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("취소", null)
            .show()
    }
}

private class MemoTimelineAdapter(
    private val onItemClick: (MemoItem) -> Unit
) : RecyclerView.Adapter<MemoTimelineAdapter.VH>() {

    private var items: List<MemoItem> = emptyList()

    fun submitList(newItems: List<MemoItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val txtTitle: TextView = view.findViewById(R.id.txt_timeline_content)
        val txtMeta: TextView = view.findViewById(R.id.txt_timeline_meta)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_timeline_memo, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val check = if (item.isDone) "● " else "○ "
        val badges = buildString {
            if (item.isStarred) append(" ★")
            if (item.subItems.isNotEmpty()) append(" ☑${item.subItems.size}")
            if (item.photoPaths.isNotEmpty()) append(" 📷${item.photoPaths.size}")
        }
        holder.txtTitle.text = check + item.content + badges
        val syncText = if (item.isSyncedToNotion) "노션✓" else "로컬"
        holder.txtMeta.text = "${item.formattedDisplayDate()} · ${item.category} · $syncText"
        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount(): Int = items.size
}
