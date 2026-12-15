package com.pickle.memowidget

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository

    private lateinit var txtCountToday: TextView
    private lateinit var txtCountUpcoming: TextView
    private lateinit var txtCountImportant: TextView
    private lateinit var txtCountAll: TextView
    private lateinit var txtCountCompleted: TextView
    private lateinit var containerCategoryCards: LinearLayout
    private lateinit var containerRecentMemos: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repo = MemoRepository(this)

        txtCountToday = findViewById(R.id.txt_count_today)
        txtCountUpcoming = findViewById(R.id.txt_count_upcoming)
        txtCountImportant = findViewById(R.id.txt_count_important)
        txtCountAll = findViewById(R.id.txt_count_all)
        txtCountCompleted = findViewById(R.id.txt_count_completed)
        containerCategoryCards = findViewById(R.id.container_category_cards)
        containerRecentMemos = findViewById(R.id.container_recent_memos)

        findViewById<View>(R.id.card_summary_today).setOnClickListener {
            openList(MemoListActivity.MODE_TODAY, "오늘")
        }
        findViewById<View>(R.id.card_summary_upcoming).setOnClickListener {
            openList(MemoListActivity.MODE_UPCOMING, "예정")
        }
        findViewById<View>(R.id.card_summary_important).setOnClickListener {
            openList(MemoListActivity.MODE_IMPORTANT, "중요")
        }
        findViewById<View>(R.id.card_summary_all).setOnClickListener {
            openList(MemoListActivity.MODE_ALL, "전체")
        }
        findViewById<View>(R.id.card_summary_completed).setOnClickListener {
            openList(MemoListActivity.MODE_COMPLETED, "완료됨")
        }

        findViewById<View>(R.id.btn_dash_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }

        findViewById<View>(R.id.btn_dash_more).setOnClickListener { anchor ->
            val menu = PopupMenu(this, anchor)
            val trashCount = repo.countTrashed()
            val trashLabel = if (trashCount > 0) "휴지통 ($trashCount)" else "휴지통"
            menu.menu.add(0, 1, 0, "지금 동기화")
            menu.menu.add(0, 3, 1, "카테고리 추가")
            menu.menu.add(0, 5, 2, "메모 일괄 가져오기")
            menu.menu.add(0, 6, 3, "JSON 백업 내보내기")
            menu.menu.add(0, 7, 4, "JSON 백업 복원")
            menu.menu.add(0, 4, 5, trashLabel)
            menu.menu.add(0, 8, 6, "계정 잠금 PIN (4자리)")
            menu.menu.add(0, 2, 7, "설정 (노션 연동)")
            menu.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> syncPendingToNotion()
                    2 -> showNotionSettingsDialog()
                    3 -> startActivity(Intent(this, CategoryEditActivity::class.java))
                    4 -> startActivity(Intent(this, TrashActivity::class.java))
                    5 -> showBulkImportDialog()
                    6 -> exportBackupViaShare()
                    7 -> showRestoreBackupDialog()
                    8 -> showAccountPinDialog()
                }
                true
            }
            menu.show()
        }

        findViewById<View>(R.id.bar_quick_add).setOnClickListener {
            startActivity(Intent(this, QuickInputActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDashboard()
    }

    private fun promptAccountUnlock(onUnlocked: () -> Unit) {
        val vault = com.pickle.memowidget.data.AccountVault(this)
        val input = android.widget.EditText(this).apply {
            hint = "숫자 4자리"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(android.text.InputFilter.LengthFilter(4))
            setPadding(48, 24, 48, 12)
        }
        val dlgTitle = if (vault.isPinSet()) "잠금 해제" else "PIN 설정"
        AlertDialog.Builder(this)
            .setTitle(dlgTitle)
            .setView(input)
            .setPositiveButton("확인") { _, _ ->
                val pin = input.text.toString().trim()
                val ok = if (vault.isPinSet()) vault.verifyPin(pin) else vault.setPin(pin)
                if (ok) {
                    onUnlocked()
                } else {
                    Toast.makeText(this, "PIN이 일치하지 않아요.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun openList(mode: String, title: String, categoryName: String? = null) {
        val intent = Intent(this, MemoListActivity::class.java).apply {
            putExtra(MemoListActivity.EXTRA_MODE, mode)
            putExtra(MemoListActivity.EXTRA_TITLE, title)
            if (categoryName != null) {
                putExtra(MemoListActivity.EXTRA_CATEGORY, categoryName)
            }
        }
        startActivity(intent)
    }

    private fun refreshDashboard() {
        findViewById<TextView>(R.id.txt_dash_date)?.text =
            java.text.SimpleDateFormat("M월 d일 (E)", java.util.Locale.KOREAN).format(java.util.Date())
        txtCountToday.text = repo.countToday().toString()
        txtCountUpcoming.text = repo.countUpcoming().toString()
        txtCountImportant.text = repo.countImportant().toString()
        txtCountAll.text = repo.countActiveAll().toString()
        txtCountCompleted.text = repo.countCompleted().toString()

        renderCategoryCards()
        renderRecentMemos()
    }

    private fun renderCategoryCards() {
        containerCategoryCards.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density
        val gap = (10 * density).toInt()
        val profiles = repo.getCategoryProfiles()
        var idx = 0
        while (idx < profiles.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = gap }
            }
            for (col in 0 until 2) {
                if (idx + col < profiles.size) {
                    val profile = profiles[idx + col]
                    val card = inflater.inflate(R.layout.item_dashboard_category_card, row, false)
                    card.layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply {
                        if (col == 0) marginEnd = gap / 2 else marginStart = gap / 2
                    }
                    val icon = card.findViewById<ImageView>(R.id.img_dash_cat_icon)
                    val name = card.findViewById<TextView>(R.id.txt_dash_cat_name)
                    val count = card.findViewById<TextView>(R.id.txt_dash_cat_count)

                    icon.setImageResource(CategoryProfile.iconResFor(profile.iconKey))
                    icon.clearColorFilter()
                    name.text = profile.name
                    count.text = repo.countByCategory(profile.name).toString()

                    card.setOnClickListener {
                        if (profile.name == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && !com.pickle.memowidget.data.AccountVault.isSessionUnlocked) {
                            promptAccountUnlock {
                                openList(MemoListActivity.MODE_CATEGORY, profile.name, profile.name)
                            }
                        } else {
                            openList(MemoListActivity.MODE_CATEGORY, profile.name, profile.name)
                        }
                    }
                    row.addView(card)
                } else {
                    val spacer = View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = gap / 2 }
                    }
                    row.addView(spacer)
                }
            }
            containerCategoryCards.addView(row)
            idx += 2
        }
    }

    private fun renderRecentMemos() {
        containerRecentMemos.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val activeMemos = repo.getAllMemos().filter { !it.isDone }.take(15)

        if (activeMemos.isEmpty()) {
            val empty = TextView(this).apply {
                text = "아래 '메모 추가'를 눌러 첫 메모를 적어보세요."
                setTextColor(Color.parseColor("#8B7366"))
                textSize = 14f
                setPadding(16, 48, 16, 48)
                gravity = android.view.Gravity.CENTER
            }
            containerRecentMemos.addView(empty)
            return
        }

        activeMemos.forEach { memo ->
            val card = buildMemoCardView(inflater, memo)
            containerRecentMemos.addView(card)
        }
    }

    private fun buildMemoCardView(inflater: LayoutInflater, memo: MemoItem): View {
        val view = inflater.inflate(R.layout.item_memo_card, containerRecentMemos, false)
        val imgCheck = view.findViewById<ImageView>(R.id.img_card_check)
        val txtTitle = view.findViewById<TextView>(R.id.txt_card_title)
        val txtDate = view.findViewById<TextView>(R.id.txt_card_date)
        val subContainer = view.findViewById<LinearLayout>(R.id.container_card_subitems)
        val imgThumb = view.findViewById<ImageView>(R.id.img_card_thumb)

        imgCheck.setImageResource(if (memo.isDone) R.drawable.ic_sub_checked else R.drawable.ic_sub_unchecked)
        txtTitle.text = if (memo.isStarred) "${memo.content} ★" else memo.content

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
            repo.toggleDone(memo.id)
            MemoWidgetProvider.refreshAllWidgets(this)
            refreshDashboard()
        }

        view.setOnClickListener {
            val i = Intent(this, MemoDetailActivity::class.java).apply {
                putExtra(MemoDetailActivity.EXTRA_MEMO_ID, memo.id)
            }
            startActivity(i)
        }

        return view
    }

    private fun showAccountPinDialog() {
        val vault = com.pickle.memowidget.data.AccountVault(this)
        val input = EditText(this).apply {
            hint = "숫자 4자리 입력"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(android.text.InputFilter.LengthFilter(4))
            setPadding(48, 24, 48, 12)
        }
        AlertDialog.Builder(this)
            .setTitle(if (vault.isPinSet()) "계정 잠금 PIN 변경" else "계정 잠금 PIN 설정")
            .setMessage("계정 카테고리 메모를 열 때 사용할 숫자 4자리를 입력하세요.\n(계정 메모는 AES 암호화되며 노션 동기화에서 자동 제외됩니다.)")
            .setView(input)
            .setPositiveButton("저장") { _, _ ->
                val pin = input.text.toString().trim()
                if (vault.setPin(pin)) {
                    Toast.makeText(this, "4자리 PIN을 저장했어요.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "숫자 4자리를 정확히 입력해 주세요.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun showBulkImportDialog() {
        val cats = repo.getCategories()
        var chosenCat = cats.firstOrNull() ?: "할 일"
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val catLabel = TextView(this).apply {
            text = "저장할 카테고리: $chosenCat (눌러서 변경)"
            setTextColor(Color.parseColor("#D48487"))
            textSize = 14f
            setPadding(0, 0, 0, 20)
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("카테고리 선택")
                    .setItems(cats.toTypedArray()) { _, which ->
                        chosenCat = cats[which]
                        text = "저장할 카테고리: $chosenCat (눌러서 변경)"
                    }
                    .show()
            }
        }
        val input = EditText(this).apply {
            hint = "한 줄에 메모 1개씩 붙여넣으세요\n(- 로 시작하는 줄은 하위 체크리스트)"
            minLines = 6
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
        }
        container.addView(catLabel)
        container.addView(input)

        AlertDialog.Builder(this)
            .setTitle("메모 일괄 가져오기")
            .setView(container)
            .setPositiveButton("가져오기") { _, _ ->
                val count = repo.bulkImportLines(input.text.toString(), chosenCat)
                if (count > 0) {
                    MemoWidgetProvider.refreshAllWidgets(this)
                    refreshDashboard()
                    Toast.makeText(this, "${count}개 메모를 가져왔어요.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "가져올 내용이 없어요.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun exportBackupViaShare() {
        val json = repo.exportBackupJson()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MY TODO 백업 JSON")
            putExtra(Intent.EXTRA_TEXT, json)
        }
        startActivity(Intent.createChooser(intent, "백업 JSON 공유/저장"))
    }

    private fun showRestoreBackupDialog() {
        val input = EditText(this).apply {
            hint = "백업해 둔 JSON 텍스트를 붙여넣으세요"
            minLines = 6
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setPadding(48, 24, 48, 12)
        }
        AlertDialog.Builder(this)
            .setTitle("JSON 백업 복원")
            .setView(input)
            .setPositiveButton("복원") { _, _ ->
                try {
                    val added = repo.importBackupJson(input.text.toString())
                    MemoWidgetProvider.refreshAllWidgets(this)
                    refreshDashboard()
                    Toast.makeText(this, "${added}개 메모를 복원했어요.", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "올바른 JSON 형식이 아니에요.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun syncPendingToNotion() {
        val token = repo.getNotionToken()
        val dbId = repo.getNotionDatabaseId()
        if (token.isBlank() || dbId.isBlank()) {
            Toast.makeText(this, "먼저 노션 설정을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            showNotionSettingsDialog()
            return
        }

        val pending = repo.getAllMemos().filter { !it.isSyncedToNotion && it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }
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
