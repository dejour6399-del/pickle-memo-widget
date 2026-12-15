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

        findViewById<TextView>(R.id.txt_dash_title)?.setOnClickListener {
            cycleDashboardTheme()
        }

        findViewById<View>(R.id.btn_dash_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }

        findViewById<View>(R.id.btn_dash_more).setOnClickListener { anchor ->
            showThemedDashboardMenu(anchor)
        }

        findViewById<View>(R.id.bar_quick_add).setOnClickListener {
            startActivity(Intent(this, QuickInputActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        com.pickle.memowidget.data.AccountVault.isSessionUnlocked = false
        applyDashboardTheme()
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

    private fun showThemedDashboardMenu(anchor: View) {
        val density = resources.displayMetrics.density
        val mode = currentThemeMode()
        val (bgHex, strokeHex, textHex, divHex) = when (mode) {
            "sorbet" -> arrayOf("#FFF6E9", "#F2D5B8", "#5A3320", "#F3DEC8")
            "classic" -> arrayOf("#FFFFFF", "#E5E7EB", "#111111", "#F0F1F4")
            else -> arrayOf("#FCF7F0", "#E6D8C9", "#4A342A", "#EFE5DA")
        }
        val trashCount = repo.countTrashed()
        val trashLabel = if (trashCount > 0) "휴지통 ($trashCount)" else "휴지통"

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padV = (10 * density).toInt()
            setPadding(0, padV, 0, padV)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 24f * density
                setColor(Color.parseColor(bgHex))
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
            }
            elevation = 12f * density
        }

        val popup = android.widget.PopupWindow(
            container,
            (220 * density).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = 14f * density
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }

        fun addMenuItem(label: String, bold: Boolean = false, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                textSize = 14.5f
                setTextColor(Color.parseColor(textHex))
                if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((20 * density).toInt(), (12 * density).toInt(), (20 * density).toInt(), (12 * density).toInt())
                setOnClickListener {
                    popup.dismiss()
                    onClick()
                }
            }
            container.addView(tv)
        }

        fun addDivider() {
            val div = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (1 * density).toInt().coerceAtLeast(1)
                ).apply {
                    topMargin = (4 * density).toInt()
                    bottomMargin = (4 * density).toInt()
                }
                setBackgroundColor(Color.parseColor(divHex))
            }
            container.addView(div)
        }

        addMenuItem("지금 동기화", bold = true) { syncPendingToNotion() }
        addDivider()
        addMenuItem("카테고리 추가") { startActivity(Intent(this, CategoryEditActivity::class.java)) }
        addMenuItem("메모 일괄 가져오기") { showBulkImportDialog() }
        addMenuItem("JSON 백업 내보내기") { exportBackupViaShare() }
        addMenuItem("JSON 백업 복원") { showRestoreBackupDialog() }
        addDivider()
        addMenuItem(trashLabel) { startActivity(Intent(this, TrashActivity::class.java)) }
        addMenuItem("계정 잠금 PIN (4자리)") { showAccountPinDialog() }
        addMenuItem("테마 바꾸기") { cycleDashboardTheme() }
        addMenuItem("설정 (노션 연동)") { showNotionSettingsDialog() }

        popup.showAsDropDown(anchor, (-176 * density).toInt(), (6 * density).toInt())
    }

    private fun cycleDashboardTheme() {
        val prefs = getSharedPreferences("pickle_theme_prefs", MODE_PRIVATE)
        val next = when (prefs.getString("theme", "clay")) {
            "clay" -> "sorbet"
            "sorbet" -> "classic"
            else -> "clay"
        }
        prefs.edit().putString("theme", next).apply()
        applyDashboardTheme()
        refreshDashboard()
        val label = when (next) {
            "sorbet" -> "Sunset Sorbet 테마"
            "classic" -> "클래식 테마"
            else -> "Soft Clay 테마"
        }
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
    }

    private fun currentThemeMode(): String =
        getSharedPreferences("pickle_theme_prefs", MODE_PRIVATE).getString("theme", "clay") ?: "clay"

    private fun makeThemedCardDrawable(): android.graphics.drawable.GradientDrawable {
        val mode = currentThemeMode()
        val (cardHex, strokeHex) = when (mode) {
            "sorbet" -> "#FFF6E9" to "#F2D5B8"
            "classic" -> "#FFFFFF" to "#E5E7EB"
            else -> "#FCF7F0" to "#EDE2D5"
        }
        val density = resources.displayMetrics.density
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = (if (mode == "classic") 20f else 24f) * density
            setColor(Color.parseColor(cardHex))
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun applyDashboardTheme() {
        val mode = getSharedPreferences("pickle_theme_prefs", MODE_PRIVATE).getString("theme", "clay") ?: "clay"
        val (bgHex, cardHex, strokeHex, titleHex, dateHex) = when (mode) {
            "sorbet" -> arrayOf("#FCEAD9", "#FFF6E9", "#F2D5B8", "#5A3320", "#8C583E")
            "classic" -> arrayOf("#F2F2F4", "#FFFFFF", "#E5E7EB", "#111111", "#6B7280")
            else -> arrayOf("#F7F0E7", "#FCF7F0", "#EDE2D5", "#4A342A", "#8B7366")
        }
        val density = resources.displayMetrics.density
        val radius = (if (mode == "classic") 20f else 24f) * density
        findViewById<View>(R.id.dash_root)?.setBackgroundColor(Color.parseColor(bgHex))
        findViewById<TextView>(R.id.txt_dash_title)?.setTextColor(Color.parseColor(titleHex))
        findViewById<TextView>(R.id.txt_dash_date)?.setTextColor(Color.parseColor(dateHex))

        val cardIds = intArrayOf(
            R.id.card_summary_today,
            R.id.card_summary_upcoming,
            R.id.card_summary_important,
            R.id.card_summary_all,
            R.id.card_summary_completed
        )
        cardIds.forEach { cid ->
            findViewById<View>(cid)?.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = radius
                setColor(Color.parseColor(cardHex))
                setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
            }
        }
        findViewById<View>(R.id.bar_quick_add)?.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 28f * density
            setColor(Color.parseColor(cardHex))
            setStroke((1 * density).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
        }
        val accentHex = when (mode) {
            "sorbet" -> "#EB7342"
            "classic" -> "#3B7BF6"
            else -> "#D48487"
        }
        findViewById<ImageView>(R.id.img_quick_add_plus)?.apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor(accentHex))
            }
            setColorFilter(Color.WHITE)
        }

        val imgToday = findViewById<ImageView>(R.id.img_sum_today)
        val imgUpcoming = findViewById<ImageView>(R.id.img_sum_upcoming)
        val imgImportant = findViewById<ImageView>(R.id.img_sum_important)
        val imgAll = findViewById<ImageView>(R.id.img_sum_all)
        val imgCompleted = findViewById<ImageView>(R.id.img_sum_completed)

        if (mode == "classic") {
            imgToday?.apply { setImageResource(R.drawable.ic_calendar); setColorFilter(Color.parseColor("#3B71F3")) }
            imgUpcoming?.apply { setImageResource(R.drawable.ic_time); setColorFilter(Color.parseColor("#E85C7A")) }
            imgImportant?.apply { setImageResource(R.drawable.ic_star_filled); clearColorFilter() }
            imgAll?.apply { setImageResource(R.drawable.ic_cat_list); setColorFilter(Color.parseColor("#5F6368")) }
            imgCompleted?.apply { setImageResource(R.drawable.ic_checklist_circle); setColorFilter(Color.parseColor("#52C48A")) }
        } else {
            imgToday?.apply { setImageResource(R.drawable.ic_pastel_time); clearColorFilter() }
            imgUpcoming?.apply { setImageResource(R.drawable.ic_pastel_schedule); clearColorFilter() }
            imgImportant?.apply { setImageResource(R.drawable.ic_pastel_important); clearColorFilter() }
            imgAll?.apply { setImageResource(R.drawable.ic_pastel_goals); clearColorFilter() }
            imgCompleted?.apply { setImageResource(R.drawable.ic_pastel_milestone); clearColorFilter() }
        }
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
                    card.background = makeThemedCardDrawable()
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
        val activeMemos = repo.getAllMemos().filter { !it.isDone && it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }.take(15)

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
        view.background = makeThemedCardDrawable()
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
