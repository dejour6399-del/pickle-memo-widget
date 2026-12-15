package com.pickle.memowidget

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MemoListActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private var mode: String = MODE_ALL
    private var categoryName: String? = null
    private var screenTitle: String = "전체"

    private var showCompleted: Boolean = false
    private var sortField: String = SORT_DATE
    private var sortAsc: Boolean = false

    private var selectionMode: Boolean = false
    private val selectedIds = mutableSetOf<String>()

    private lateinit var txtHeaderTitle: TextView
    private lateinit var containerList: LinearLayout
    private lateinit var barQuickAdd: View
    private lateinit var barDeleteSelected: View
    private lateinit var txtDeleteSelected: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_memo_list)

        repo = MemoRepository(this)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_ALL
        categoryName = intent.getStringExtra(EXTRA_CATEGORY)
        screenTitle = intent.getStringExtra(EXTRA_TITLE) ?: (categoryName ?: "전체")
        if (mode == MODE_COMPLETED) showCompleted = true

        txtHeaderTitle = findViewById(R.id.txt_list_title)
        containerList = findViewById(R.id.container_list_items)
        barQuickAdd = findViewById(R.id.bar_list_quick_add)
        barDeleteSelected = findViewById(R.id.bar_delete_selected)
        txtDeleteSelected = findViewById(R.id.txt_delete_selected)

        findViewById<View>(R.id.btn_list_back).setOnClickListener {
            if (selectionMode) {
                exitSelectionMode()
            } else {
                finish()
            }
        }

        findViewById<View>(R.id.btn_list_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }

        findViewById<View>(R.id.btn_list_more).setOnClickListener { anchor ->
            showMoreMenu(anchor)
        }

        barQuickAdd.setOnClickListener {
            val i = Intent(this, QuickInputActivity::class.java).apply {
                if (categoryName != null) {
                    putExtra(QuickInputActivity.EXTRA_INITIAL_CATEGORY, categoryName)
                }
            }
            startActivity(i)
        }

        barDeleteSelected.setOnClickListener {
            if (selectedIds.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("선택한 메모 삭제")
                .setMessage("${selectedIds.size}개의 메모를 삭제할까요?")
                .setPositiveButton("삭제") { _, _ ->
                    repo.deleteMemos(selectedIds.toSet())
                    MemoWidgetProvider.refreshAllWidgets(this)
                    exitSelectionMode()
                    renderList()
                }
                .setNegativeButton("취소", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        renderList()
    }

    private fun showMoreMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.add(0, 1, 0, if (selectionMode) "선택 취소" else "선택")
        menu.menu.add(0, 2, 1, "정렬")
        if (mode != MODE_COMPLETED) {
            menu.menu.add(0, 3, 2, if (showCompleted) "완료된 메모 숨기기" else "완료된 메모 표시")
        }
        if (mode == MODE_CATEGORY && categoryName != null) {
            menu.menu.add(0, 4, 3, "카테고리 프로필 편집")
        }
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    if (selectionMode) exitSelectionMode() else enterSelectionMode()
                }
                2 -> showSortDialog()
                3 -> {
                    showCompleted = !showCompleted
                    renderList()
                }
                4 -> {
                    val i = Intent(this, CategoryEditActivity::class.java).apply {
                        putExtra(CategoryEditActivity.EXTRA_EDIT_CATEGORY_NAME, categoryName)
                    }
                    startActivity(i)
                }
            }
            true
        }
        menu.show()
    }

    private fun showSortDialog() {
        val options = arrayOf(
            "날짜 (오름차순)",
            "날짜 (내림차순)",
            "수정 날짜 (최신순)",
            "제목 (가나다순)"
        )
        AlertDialog.Builder(this)
            .setTitle("정렬")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { sortField = SORT_DATE; sortAsc = true }
                    1 -> { sortField = SORT_DATE; sortAsc = false }
                    2 -> { sortField = SORT_UPDATED; sortAsc = false }
                    3 -> { sortField = SORT_TITLE; sortAsc = true }
                }
                renderList()
            }
            .show()
    }

    private fun enterSelectionMode() {
        selectionMode = true
        selectedIds.clear()
        renderList()
    }

    private fun exitSelectionMode() {
        selectionMode = false
        selectedIds.clear()
        renderList()
    }

    private fun filteredMemos(): List<MemoItem> {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val all = repo.getAllMemos()
        val visible = all.filter { it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }
        val base = when (mode) {
            MODE_TODAY -> visible.filter { it.dateIso == today }
            MODE_UPCOMING -> visible.filter { it.dateIso.isNotBlank() && it.dateIso > today }
            MODE_IMPORTANT -> visible.filter { it.isStarred }
            MODE_COMPLETED -> visible.filter { it.isDone }
            MODE_CATEGORY -> all.filter { it.category == categoryName }
            else -> visible
        }
        return when (sortField) {
            SORT_TITLE -> if (sortAsc) base.sortedBy { it.content } else base.sortedByDescending { it.content }
            SORT_UPDATED -> base.sortedByDescending { it.updatedAtIso }
            else -> if (sortAsc) base.sortedBy { it.dateIso.ifBlank { "9999-99-99" } }
            else base.sortedByDescending { it.dateIso }
        }
    }

    private fun renderList() {
        txtHeaderTitle.text = if (selectionMode) "${selectedIds.size}개 선택됨" else screenTitle
        barQuickAdd.visibility = if (selectionMode) View.GONE else View.VISIBLE
        barDeleteSelected.visibility = if (selectionMode) View.VISIBLE else View.GONE
        txtDeleteSelected.text = if (selectedIds.isEmpty()) "삭제할 항목을 선택하세요" else "${selectedIds.size}개 삭제"

        containerList.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val items = filteredMemos()

        val active = items.filter { !it.isDone }
        val completed = items.filter { it.isDone }

        if (mode != MODE_COMPLETED) {
            active.forEach { memo ->
                containerList.addView(buildCard(inflater, memo))
            }
        }

        if (showCompleted && completed.isNotEmpty()) {
            val sectionHeader = TextView(this).apply {
                text = "완료됨"
                textSize = 13f
                setTextColor(Color.parseColor("#6E7178"))
                setPadding(12, 28, 12, 10)
            }
            containerList.addView(sectionHeader)
            completed.forEach { memo ->
                containerList.addView(buildCard(inflater, memo))
            }
        }

        if (containerList.childCount == 0) {
            val empty = TextView(this).apply {
                text = "표시할 메모가 없습니다."
                setTextColor(Color.parseColor("#8B7366"))
                textSize = 14f
                setPadding(16, 64, 16, 64)
                gravity = android.view.Gravity.CENTER
            }
            containerList.addView(empty)
        }
    }

    private fun buildCard(inflater: LayoutInflater, memo: MemoItem): View {
        val view = inflater.inflate(R.layout.item_memo_card, containerList, false)
        val imgCheck = view.findViewById<ImageView>(R.id.img_card_check)
        val txtTitle = view.findViewById<TextView>(R.id.txt_card_title)
        val txtDate = view.findViewById<TextView>(R.id.txt_card_date)
        val subContainer = view.findViewById<LinearLayout>(R.id.container_card_subitems)
        val imgThumb = view.findViewById<ImageView>(R.id.img_card_thumb)

        if (selectionMode) {
            val isSel = selectedIds.contains(memo.id)
            imgCheck.setImageResource(if (isSel) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked)
        } else {
            imgCheck.setImageResource(if (memo.isDone) R.drawable.ic_sub_checked else R.drawable.ic_sub_unchecked)
        }

        txtTitle.text = if (memo.isStarred) "${memo.content} ★" else memo.content
        txtTitle.setTextColor(Color.parseColor(if (memo.isDone) "#8B7366" else "#4A342A"))

        txtDate.visibility = View.GONE

        subContainer.removeAllViews()
        if (memo.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && !com.pickle.memowidget.data.AccountVault.isSessionUnlocked) {
            subContainer.visibility = View.VISIBLE
            subContainer.addView(TextView(this).apply {
                text = "잠금됨 (눌러서 확인)"
                textSize = 12f
                setTextColor(Color.parseColor("#8B7366"))
                setPadding(0, 4, 0, 2)
            })
        } else if (memo.subItems.isNotEmpty()) {
            val vault = com.pickle.memowidget.data.AccountVault(this)
            subContainer.visibility = View.VISIBLE
            memo.subItems.take(3).forEach { sub ->
                val displaySub = if (memo.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) vault.decryptText(sub.text) else sub.text
                val tv = TextView(this).apply {
                    text = (if (sub.isDone) "✔ " else "○ ") + displaySub
                    textSize = 13f
                    setTextColor(Color.parseColor(if (sub.isDone) "#9A9CA2" else "#44474E"))
                    setPadding(0, 4, 0, 2)
                }
                subContainer.addView(tv)
            }
        } else {
            subContainer.visibility = View.GONE
        }

        val firstPhoto = memo.photoPaths.firstOrNull()
        if (!firstPhoto.isNullOrBlank()) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = BitmapFactory.decodeFile(firstPhoto, opts)
            if (bmp != null) {
                imgThumb.visibility = View.VISIBLE
                imgThumb.setImageBitmap(bmp)
            } else {
                imgThumb.visibility = View.GONE
            }
        } else {
            imgThumb.visibility = View.GONE
        }

        imgCheck.setOnClickListener {
            if (selectionMode) {
                toggleSelection(memo.id)
            } else {
                repo.toggleDone(memo.id)
                MemoWidgetProvider.refreshAllWidgets(this)
                renderList()
            }
        }

        view.setOnClickListener {
            if (selectionMode) {
                toggleSelection(memo.id)
            } else {
                val i = Intent(this, MemoDetailActivity::class.java).apply {
                    putExtra(MemoDetailActivity.EXTRA_MEMO_ID, memo.id)
                }
                startActivity(i)
            }
        }

        view.setOnLongClickListener {
            if (!selectionMode) {
                enterSelectionMode()
                toggleSelection(memo.id)
                true
            } else {
                false
            }
        }

        return view
    }

    private fun toggleSelection(id: String) {
        if (selectedIds.contains(id)) selectedIds.remove(id) else selectedIds.add(id)
        renderList()
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CATEGORY = "extra_category"

        const val MODE_TODAY = "today"
        const val MODE_UPCOMING = "upcoming"
        const val MODE_IMPORTANT = "important"
        const val MODE_ALL = "all"
        const val MODE_COMPLETED = "completed"
        const val MODE_CATEGORY = "category"

        private const val SORT_DATE = "date"
        private const val SORT_UPDATED = "updated"
        private const val SORT_TITLE = "title"
    }
}
