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
        val density = resources.displayMetrics.density
        val input = com.pickle.memowidget.ui.ClayUi.styleInput(
            android.widget.EditText(this).apply {
                hint = "숫자 4자리"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                filters = arrayOf(android.text.InputFilter.LengthFilter(4))
                gravity = android.view.Gravity.CENTER
                textSize = 18f
            },
            density,
            currentThemeMode()
        )
        val dlgTitle = if (vault.isPinSet()) "잠금 해제" else "PIN 설정"
        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = dlgTitle,
            bodyView = input,
            confirmText = "확인"
        ) { dlg ->
            val pin = input.text.toString().trim()
            val ok = if (vault.isPinSet()) vault.verifyPin(pin) else vault.setPin(pin)
            if (ok) {
                dlg.dismiss()
                onUnlocked()
            } else {
                Toast.makeText(this, "PIN이 일치하지 않아요.", Toast.LENGTH_SHORT).show()
            }
        }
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
        val ink = Color.parseColor(com.pickle.memowidget.ui.ClayUi.inkHex(mode))
        val muted = Color.parseColor(com.pickle.memowidget.ui.ClayUi.mutedHex(mode))
        val trashCount = repo.countTrashed()
        val trashLabel = if (trashCount > 0) "휴지통 ($trashCount)" else "휴지통"
        val nextThemeLabel = when (mode) {
            "clay" -> "테마 전환 (→ Sunset Sorbet)"
            "sorbet" -> "테마 전환 (→ 클래식)"
            else -> "테마 전환 (→ Soft Clay)"
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * density).toInt()
            setPadding(p, p, p, (14 * density).toInt())
            background = com.pickle.memowidget.ui.ClayUi.pillowCard(density, mode, 28f)
            elevation = 14f * density
        }

        val popup = android.widget.PopupWindow(
            container,
            (256 * density).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = 16f * density
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((6 * density).toInt(), 0, (6 * density).toInt(), (10 * density).toInt())
        }
        header.addView(TextView(this).apply {
            text = "더보기 도구"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ink)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "닫기"
            textSize = 13f
            setTextColor(muted)
            setOnClickListener { popup.dismiss() }
        })
        container.addView(header)

        fun addPillItem(label: String, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                textSize = 13.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(ink)
                background = com.pickle.memowidget.ui.ClayUi.clayPillButton(density, mode, primary = false)
                setPadding((16 * density).toInt(), (11 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (7 * density).toInt() }
                setOnClickListener {
                    popup.dismiss()
                    onClick()
                }
            }
            container.addView(tv)
        }

        addPillItem("지금 동기화") { syncPendingToNotion() }
        addPillItem("Gem's 업무 Drive 동기화") { syncAllGemWorkToDrive() }
        addPillItem("테마 전환") { cycleDashboardTheme() }
        addPillItem("카테고리 추가") { startActivity(Intent(this, CategoryEditActivity::class.java)) }
        addPillItem("메모 일괄 가져오기") { showBulkImportDialog() }
        addPillItem("JSON 백업 내보내기") { exportBackupViaShare() }
        addPillItem("JSON 백업 복원") { showRestoreBackupDialog() }
        addPillItem(trashLabel) { startActivity(Intent(this, TrashActivity::class.java)) }
        addPillItem("계정 잠금 PIN (4자리)") { showAccountPinDialog() }
        addPillItem("노션 연동 설정") { showNotionSettingsDialog() }
        addPillItem("Drive 연동 설정 (Gem's 업무)") { showDriveSettingsDialog() }

        popup.showAsDropDown(anchor, (-210 * density).toInt(), (8 * density).toInt())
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

    private fun makeThemedCardDrawable(): android.graphics.drawable.Drawable =
        com.pickle.memowidget.ui.ClayUi.pillowCard(resources.displayMetrics.density, currentThemeMode(), 26f)

    private fun applyDashboardTheme() {
        val mode = getSharedPreferences("pickle_theme_prefs", MODE_PRIVATE).getString("theme", "clay") ?: "clay"
        val (bgHex, cardHex, strokeHex, titleHex, dateHex) = when (mode) {
            "sorbet" -> arrayOf("#FDE8D2", "#FFF8EE", "#F2C9A4", "#5A3320", "#8C583E")
            "classic" -> arrayOf("#F2F2F4", "#FFFFFF", "#E5E7EB", "#111111", "#6B7280")
            else -> arrayOf("#F7F0E7", "#FCF7F0", "#EDE2D5", "#4A342A", "#8B7366")
        }
        val density = resources.displayMetrics.density
        val radius = (if (mode == "classic") 20f else 24f) * density
        if (mode == "sorbet") {
            findViewById<View>(R.id.dash_root)?.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#FDE8D2"), Color.parseColor("#FAD4B4"))
            )
            window.statusBarColor = Color.parseColor("#FDE8D2")
        } else {
            findViewById<View>(R.id.dash_root)?.setBackgroundColor(Color.parseColor(bgHex))
            window.statusBarColor = Color.parseColor(bgHex)
        }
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
            findViewById<View>(cid)?.apply {
                background = com.pickle.memowidget.ui.ClayUi.pillowCard(density, mode, 26f)
                elevation = 5f * density
            }
        }
        findViewById<View>(R.id.btn_dash_search)?.apply {
            background = com.pickle.memowidget.ui.ClayUi.clayCircle(density, mode)
            elevation = 4f * density
        }
        findViewById<View>(R.id.btn_dash_more)?.apply {
            background = com.pickle.memowidget.ui.ClayUi.clayCircle(density, mode)
            elevation = 4f * density
        }
        findViewById<View>(R.id.bar_quick_add)?.apply {
            background = com.pickle.memowidget.ui.ClayUi.cleanPill(density, mode)
            elevation = 0f
        }
        findViewById<ImageView>(R.id.img_quick_add_plus)?.apply {
            // 핵심: 메인 + 버튼은 테마와 무관하게 파스텔 핑크 FAB(bg_fab + ic_plus)을 유지한다.
            setBackgroundResource(R.drawable.bg_fab)
            setImageResource(R.drawable.ic_plus)
            clearColorFilter()
            setPadding((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
            elevation = 0f
        }

        val imgToday = findViewById<ImageView>(R.id.img_sum_today)
        val imgUpcoming = findViewById<ImageView>(R.id.img_sum_upcoming)
        val imgImportant = findViewById<ImageView>(R.id.img_sum_important)
        val imgAll = findViewById<ImageView>(R.id.img_sum_all)
        val imgCompleted = findViewById<ImageView>(R.id.img_sum_completed)

        val sumImgs = listOf(imgToday, imgUpcoming, imgImportant, imgAll, imgCompleted)
        val pOrb = (5 * density).toInt()
        when (mode) {
            "sorbet" -> {
                sumImgs.forEach { it?.apply { background = null; setPadding(0, 0, 0, 0); clearColorFilter() } }
                imgToday?.setImageResource(R.drawable.ic_sorbet_sun)
                imgUpcoming?.setImageResource(R.drawable.ic_sorbet_calendar)
                imgImportant?.setImageResource(R.drawable.ic_sorbet_star)
                imgAll?.setImageResource(R.drawable.ic_sorbet_citrus)
                imgCompleted?.setImageResource(R.drawable.ic_sorbet_ribbon)
            }
            "classic" -> {
                sumImgs.forEach { it?.apply { background = com.pickle.memowidget.ui.ClayUi.clayCircle(density, mode); setPadding(pOrb, pOrb, pOrb, pOrb) } }
                imgToday?.apply { setImageResource(R.drawable.ic_calendar); setColorFilter(Color.parseColor("#3B7BF6")) }
                imgUpcoming?.apply { setImageResource(R.drawable.ic_time); setColorFilter(Color.parseColor("#E85C7A")) }
                imgImportant?.apply { setImageResource(R.drawable.ic_star_filled); clearColorFilter() }
                imgAll?.apply { setImageResource(R.drawable.ic_cat_list); setColorFilter(Color.parseColor("#5F6368")) }
                imgCompleted?.apply { setImageResource(R.drawable.ic_checklist_circle); setColorFilter(Color.parseColor("#52C48A")) }
            }
            else -> {
                sumImgs.forEach { it?.apply { background = com.pickle.memowidget.ui.ClayUi.clayCircle(density, mode); setPadding(pOrb, pOrb, pOrb, pOrb); clearColorFilter() } }
                imgToday?.setImageResource(R.drawable.ic_pastel_time)
                imgUpcoming?.setImageResource(R.drawable.ic_pastel_schedule)
                imgImportant?.setImageResource(R.drawable.ic_pastel_important)
                imgAll?.setImageResource(R.drawable.ic_pastel_goals)
                imgCompleted?.setImageResource(R.drawable.ic_pastel_milestone)
            }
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

                    val tMode = currentThemeMode()
                    icon.setImageResource(CategoryProfile.iconResFor(profile.iconKey, tMode))
                    if (tMode == "sorbet") {
                        icon.background = null
                        icon.setPadding(0, 0, 0, 0)
                    } else {
                        icon.background = com.pickle.memowidget.ui.ClayUi.clayCircle(density, tMode)
                        val pOrb = (5 * density).toInt()
                        icon.setPadding(pOrb, pOrb, pOrb, pOrb)
                    }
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
        val density = resources.displayMetrics.density
        val input = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "숫자 4자리"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                filters = arrayOf(android.text.InputFilter.LengthFilter(4))
                gravity = android.view.Gravity.CENTER
                textSize = 18f
            },
            density,
            currentThemeMode()
        )
        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = if (vault.isPinSet()) "계정 잠금 PIN 변경" else "계정 잠금 PIN 설정",
            subtitle = "계정 메모는 휴대폰 내부에 암호화 저장되며 노션 동기화에서 제외됩니다.",
            bodyView = input,
            confirmText = "저장"
        ) { dlg ->
            val pin = input.text.toString().trim()
            if (vault.setPin(pin)) {
                dlg.dismiss()
                Toast.makeText(this, "4자리 PIN을 저장했어요.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "숫자 4자리를 정확히 입력해 주세요.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showBulkImportDialog() {
        val density = resources.displayMetrics.density
        val mode = currentThemeMode()
        val cats = repo.getCategories()
        var chosenCat = cats.firstOrNull() ?: "할 일"
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val catLabel = TextView(this).apply {
            text = "저장할 카테고리: $chosenCat (눌러서 변경)"
            setTextColor(Color.parseColor(com.pickle.memowidget.ui.ClayUi.accentHex(mode)))
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(4, 0, 4, (10 * density).toInt())
            setOnClickListener {
                com.pickle.memowidget.ui.ClayUi.showChoice(
                    this@MainActivity,
                    "카테고리 선택",
                    cats.toTypedArray(),
                    cats.indexOf(chosenCat)
                ) { which ->
                    chosenCat = cats[which]
                    text = "저장할 카테고리: $chosenCat (눌러서 변경)"
                }
            }
        }
        val input = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "한 줄에 메모 1개씩 붙여넣으세요\n(- 로 시작하는 줄은 하위 체크리스트)"
                minLines = 5
                textSize = 13.5f
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
            }, density, mode
        )
        container.addView(catLabel)
        container.addView(input)

        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = "메모 일괄 가져오기",
            bodyView = container,
            confirmText = "가져오기"
        ) { dlg ->
            val added = repo.bulkImportLines(input.text.toString(), chosenCat)
            MemoWidgetProvider.refreshAllWidgets(this)
            refreshDashboard()
            dlg.dismiss()
            Toast.makeText(this, "${added}개 메모를 가져왔어요.", Toast.LENGTH_SHORT).show()
        }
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
        val density = resources.displayMetrics.density
        val input = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "백업해 둔 JSON 텍스트를 붙여넣으세요"
                minLines = 5
                textSize = 13.5f
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
            }, density, currentThemeMode()
        )
        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = "JSON 백업 복원",
            bodyView = input,
            confirmText = "복원"
        ) { dlg ->
            try {
                val added = repo.importBackupJson(input.text.toString())
                MemoWidgetProvider.refreshAllWidgets(this)
                refreshDashboard()
                dlg.dismiss()
                Toast.makeText(this, "${added}개 메모를 복원했어요.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "올바른 JSON 형식이 아니에요.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun syncPendingToNotion() {
        val token = repo.getNotionToken()
        val dsId = NotionClient.resolveDataSourceId(repo.getNotionDatabaseId())
        if (token.isBlank() || dsId.isBlank()) {
            Toast.makeText(this, "먼저 노션 설정을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            showNotionSettingsDialog()
            return
        }

        val syncEligible = repo.getAllMemos().filter {
            it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY &&
                it.category != MemoRepository.GEM_WORK_CATEGORY
        }
        if (syncEligible.isEmpty()) {
            Toast.makeText(this, "모든 메모가 이미 동기화되었습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            var pushedCount = 0
            var pulledCount = 0
            var conflictCount = 0

            val syncedWithId = syncEligible.filter { !it.notionPageId.isNullOrBlank() }
            val needPushIds = mutableSetOf<String>()
            syncedWithId.forEach { memo ->
                NotionClient.pullMemoUpdate(token, memo).onSuccess { pullRes ->
                    when {
                        pullRes.conflictDetected -> {
                            repo.markConflict(memo.id, true)
                            conflictCount++
                        }
                        pullRes.updatedFromRemote -> {
                            repo.applyPulledMemo(pullRes.memo)
                            pulledCount++
                        }
                        pullRes.needsPush -> {
                            needPushIds.add(memo.id)
                        }
                    }
                }
            }

            val pushTargets = repo.getAllMemos().filter {
                it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY &&
                    it.category != MemoRepository.GEM_WORK_CATEGORY &&
                    !it.hasConflict &&
                    (!it.isSyncedToNotion || needPushIds.contains(it.id))
            }
            pushTargets.forEach { memo ->
                NotionClient.upsertMemoPage(token, dsId, memo).onSuccess { syncRes ->
                    repo.markSynced(
                        id = memo.id,
                        notionPageId = syncRes.pageId,
                        notionLastEditedTime = syncRes.lastEditedTime,
                        brand = syncRes.classification.brand,
                        taskType = syncRes.classification.taskType,
                        contentHash = syncRes.contentHash
                    )
                    pushedCount++
                }
            }

            MemoWidgetProvider.refreshAllWidgets(this@MainActivity)
            refreshDashboard()
            val msg = buildString {
                append("노션 동기화 완료 · 전송 ${pushedCount}건 · 반영 ${pulledCount}건")
                if (conflictCount > 0) append(" · 충돌 ${conflictCount}건")
            }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showNotionSettingsDialog() {
        val density = resources.displayMetrics.density
        val mode = currentThemeMode()
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val editToken = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "Notion Integration Token (secret_...)"
                setText(repo.getNotionToken())
                textSize = 14f
                isSingleLine = true
            }, density, mode
        )
        val editDbId = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "Notion Database ID (32자리)"
                setText(repo.getNotionDatabaseId())
                textSize = 14f
                isSingleLine = true
            }, density, mode
        )
        container.addView(editToken)
        container.addView(editDbId, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * density).toInt() })

        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = "노션 연동 설정",
            bodyView = container,
            confirmText = "저장"
        ) { dlg ->
            repo.saveNotionConfig(editToken.text.toString(), editDbId.text.toString())
            dlg.dismiss()
            Toast.makeText(this, "설정이 저장되었습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncAllGemWorkToDrive() {
        if (repo.getDriveWebhookUrl().isBlank() || repo.getDriveWebhookSecret().isBlank()) {
            Toast.makeText(this, "먼저 Drive 연동 설정을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            showDriveSettingsDialog()
            return
        }
        lifecycleScope.launch {
            com.pickle.memowidget.data.DriveSyncManager.syncAllGemWorkNow(this@MainActivity)
                .onSuccess { count ->
                    Toast.makeText(this@MainActivity, "Gem's 업무 ${count}건 Drive 동기화 완료", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(this@MainActivity, "Drive 동기화 실패: ${err.message}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun showDriveSettingsDialog() {
        val density = resources.displayMetrics.density
        val mode = currentThemeMode()
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val editUrl = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "GAS Web App URL (https://script.google.com/macros/s/.../exec)"
                setText(repo.getDriveWebhookUrl())
                textSize = 13f
                isSingleLine = true
            }, density, mode
        )
        val editSecret = com.pickle.memowidget.ui.ClayUi.styleInput(
            EditText(this).apply {
                hint = "Webhook Secret Token"
                setText(repo.getDriveWebhookSecret())
                textSize = 14f
                isSingleLine = true
            }, density, mode
        )
        container.addView(editUrl)
        container.addView(editSecret, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * density).toInt() })

        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = "Drive 연동 설정 (Gem's 업무)",
            bodyView = container,
            confirmText = "저장 후 테스트"
        ) { dlg ->
            val url = editUrl.text.toString().trim()
            val secret = editSecret.text.toString().trim()
            repo.saveDriveWebhookConfig(url, secret)
            dlg.dismiss()
            lifecycleScope.launch {
                com.pickle.memowidget.data.DriveWebhookClient.testConnection(url, secret)
                    .onSuccess { msg ->
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        com.pickle.memowidget.data.DriveSyncManager.syncPendingAsync(this@MainActivity)
                    }
                    .onFailure { err ->
                        Toast.makeText(this@MainActivity, "저장됨 · 연결 확인 실패: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }
}
