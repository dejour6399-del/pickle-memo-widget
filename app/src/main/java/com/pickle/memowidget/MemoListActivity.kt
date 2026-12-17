package com.pickle.memowidget

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.AccountVault
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.ui.ClayUi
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

    private lateinit var imgHeaderIcon: ImageView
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

        imgHeaderIcon = findViewById(R.id.img_list_header_icon)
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
            com.pickle.memowidget.ui.ClayUi.showConfirm(
                this,
                "선택한 메모 삭제",
                "${selectedIds.size}개의 메모를 삭제할까요?",
                "삭제"
            ) {
                repo.deleteMemos(selectedIds.toSet())
                MemoWidgetProvider.refreshAllWidgets(this)
                exitSelectionMode()
                renderList()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.pickle.memowidget.ui.ClayUi.applyActivityTheme(this)
        renderList()
    }

    private fun showMoreMenu(anchor: View) {
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items.add((if (selectionMode) "선택 취소" else "선택") to {
            if (selectionMode) exitSelectionMode() else enterSelectionMode()
        })
        items.add("정렬" to { showSortDialog() })
        if (mode != MODE_COMPLETED) {
            items.add((if (showCompleted) "완료된 메모 숨기기" else "완료된 메모 표시") to {
                showCompleted = !showCompleted
                renderList()
            })
        }
        if (mode == MODE_CATEGORY && categoryName != null) {
            items.add("카테고리 프로필 편집" to {
                val intent = Intent(this, CategoryEditActivity::class.java).apply {
                    putExtra(CategoryEditActivity.EXTRA_EDIT_CATEGORY_NAME, categoryName)
                }
                startActivity(intent)
            })
        }
        com.pickle.memowidget.ui.ClayUi.showMenu(this, anchor, "목록 도구", items)
    }

    private fun showSortDialog() {
        val options = arrayOf(
            "날짜 (오름차순)",
            "날짜 (내림차순)",
            "수정 날짜 (최신순)",
            "제목 (가나다순)"
        )
        com.pickle.memowidget.ui.ClayUi.showChoice(this, "정렬", options) { which ->
            when (which) {
                0 -> { sortField = SORT_DATE; sortAsc = true }
                1 -> { sortField = SORT_DATE; sortAsc = false }
                2 -> { sortField = SORT_UPDATED; sortAsc = false }
                3 -> { sortField = SORT_TITLE; sortAsc = true }
            }
            renderList()
        }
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
            // 완료됨 화면은 모든 카테고리(계정 포함)의 완료 항목을 보여줍니다.
            // (계정 항목은 카드에서 잠금 표시만 되고 내용은 PIN 확인 후 열립니다.)
            MODE_COMPLETED -> all.filter { it.isDone }
            MODE_CATEGORY -> all.filter { it.category == categoryName }
            else -> visible
        }
        if (mode == MODE_COMPLETED && sortField == SORT_DATE) {
            return base.sortedByDescending { it.completedAtIso ?: it.updatedAtIso }
        }
        return when (sortField) {
            SORT_TITLE -> if (sortAsc) base.sortedBy { it.content } else base.sortedByDescending { it.content }
            SORT_UPDATED -> base.sortedByDescending { it.updatedAtIso }
            else -> if (sortAsc) base.sortedBy { it.dateIso.ifBlank { "9999-99-99" } }
            else base.sortedByDescending { it.dateIso }
        }
    }

    private fun renderList() {
        val tMode = ClayUi.mode(this)
        val density = resources.displayMetrics.density
        val muted = Color.parseColor(ClayUi.mutedHex(tMode))
        val completedTab = mode == MODE_COMPLETED

        txtHeaderTitle.text = if (selectionMode) "${selectedIds.size}개 선택됨" else screenTitle
        val headerIconKey = when {
            mode == MODE_CATEGORY && !categoryName.isNullOrBlank() ->
                repo.getCategoryProfile(categoryName!!).iconKey
            mode == MODE_TODAY -> "time"
            mode == MODE_UPCOMING -> "schedule"
            mode == MODE_IMPORTANT -> "important"
            mode == MODE_COMPLETED -> "milestone"
            else -> "goals"
        }
        imgHeaderIcon.setImageResource(CategoryProfile.iconResFor(headerIconKey, tMode))
        if (tMode == "sorbet") {
            imgHeaderIcon.background = null
            imgHeaderIcon.setPadding(0, 0, 0, 0)
        } else {
            imgHeaderIcon.background = ClayUi.clayCircle(density, tMode)
            val pad = (4 * density).toInt()
            imgHeaderIcon.setPadding(pad, pad, pad, pad)
        }
        imgHeaderIcon.clearColorFilter()
        barQuickAdd.visibility = if (selectionMode || completedTab) View.GONE else View.VISIBLE
        barDeleteSelected.visibility = if (selectionMode) View.VISIBLE else View.GONE
        txtDeleteSelected.text = if (selectedIds.isEmpty()) "삭제할 항목을 선택하세요" else "${selectedIds.size}개 삭제"

        containerList.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val items = filteredMemos()

        val active = items.filter { !it.isDone }
        val completed = items.filter { it.isDone }

        if (completedTab) {
            // 완료됨 화면: 토글과 무관하게 완료 항목을 그대로 보여줍니다.
            completed.forEach { memo ->
                containerList.addView(buildCard(inflater, memo))
            }
        } else {
            active.forEach { memo ->
                containerList.addView(buildCard(inflater, memo))
            }

            if (completed.isNotEmpty()) {
                val toggleBtn = TextView(this).apply {
                    text = if (showCompleted) "완료된 메모 ${completed.size}개 숨기기 ▴" else "완료된 메모 ${completed.size}개 보기 ▾"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(muted)
                    gravity = Gravity.CENTER
                    background = ClayUi.clayPillButton(density, tMode, primary = false)
                    setPadding((16 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (11 * density).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (14 * density).toInt()
                        bottomMargin = (10 * density).toInt()
                    }
                    setOnClickListener {
                        showCompleted = !showCompleted
                        renderList()
                    }
                }
                containerList.addView(toggleBtn)

                if (showCompleted) {
                    completed.forEach { memo ->
                        containerList.addView(buildCard(inflater, memo))
                    }
                }
            }
        }

        if (containerList.childCount == 0) {
            val empty = TextView(this).apply {
                text = if (completedTab) "완료된 메모가 없습니다." else "표시할 메모가 없습니다."
                setTextColor(muted)
                textSize = 14f
                setPadding(16, 64, 16, 64)
                gravity = Gravity.CENTER
            }
            containerList.addView(empty)
        }
    }

    private fun buildCard(inflater: LayoutInflater, memo: MemoItem): View {
        val tMode = ClayUi.mode(this)
        val density = resources.displayMetrics.density
        val ink = Color.parseColor(ClayUi.inkHex(tMode))
        val muted = Color.parseColor(ClayUi.mutedHex(tMode))
        val lockedAccount = memo.category == AccountVault.ACCOUNT_CATEGORY &&
            !AccountVault.isSessionUnlocked

        val view = inflater.inflate(R.layout.item_memo_card, containerList, false)
        view.background = ClayUi.pillowCard(density, tMode, 24f)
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

        val conflictPrefix = if (memo.hasConflict && !lockedAccount) "⚠️ [충돌] " else ""
        txtTitle.text = when {
            lockedAccount -> "계정 메모 (잠금)"
            memo.isStarred -> "${conflictPrefix}${memo.content} ★"
            else -> "${conflictPrefix}${memo.content}"
        }
        txtTitle.setTextColor(if (memo.isDone) muted else ink)
        txtTitle.paintFlags = if (memo.isDone) {
            txtTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            txtTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }

        if (memo.isDone) {
            val whenText = memo.formattedCompletedDate().ifBlank { "완료됨" }
            txtDate.text = "${memo.category} · $whenText"
            txtDate.setTextColor(muted)
            txtDate.visibility = View.VISIBLE
        } else {
            txtDate.visibility = View.GONE
        }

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

        if (memo.isDone && !selectionMode) {
            val contentColumn = subContainer.parent as? LinearLayout
            if (contentColumn != null) {
                val actionRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (10 * density).toInt()
                    }
                }

                val btnRestore = TextView(this).apply {
                    text = "복원"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = ClayUi.clayPillButton(density, tMode, primary = true)
                    setPadding((18 * density).toInt(), (8 * density).toInt(), (18 * density).toInt(), (9 * density).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = (8 * density).toInt()
                    }
                    setOnClickListener {
                        repo.toggleDone(memo.id)
                        MemoWidgetProvider.refreshAllWidgets(this@MemoListActivity)
                        Toast.makeText(this@MemoListActivity, "할 일로 복원했어요.", Toast.LENGTH_SHORT).show()
                        renderList()
                    }
                }

                val btnTrash = TextView(this).apply {
                    text = "휴지통"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(muted)
                    gravity = Gravity.CENTER
                    background = ClayUi.clayPillButton(density, tMode, primary = false)
                    setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (9 * density).toInt())
                    setOnClickListener {
                        repo.deleteMemos(setOf(memo.id))
                        MemoWidgetProvider.refreshAllWidgets(this@MemoListActivity)
                        Toast.makeText(this@MemoListActivity, "휴지통으로 이동했어요.", Toast.LENGTH_SHORT).show()
                        renderList()
                    }
                }

                actionRow.addView(btnRestore)
                actionRow.addView(btnTrash)
                contentColumn.addView(actionRow)
            }
        }

        imgCheck.setOnClickListener {
            if (selectionMode) {
                toggleSelection(memo.id)
            } else {
                val updated = repo.toggleDone(memo.id)
                MemoWidgetProvider.refreshAllWidgets(this)
                if (updated != null) {
                    Toast.makeText(
                        this,
                        if (updated.isDone) "완료됨으로 이동했어요." else "할 일로 복원했어요.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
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
