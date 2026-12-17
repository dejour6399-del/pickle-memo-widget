package com.pickle.memowidget

import com.pickle.memowidget.ui.DarkUi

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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            when (result.data?.getStringExtra(SettingsActivity.EXTRA_ACTION)) {
                SettingsActivity.ACTION_DRIVE_SYNC -> syncAllGemWorkToDrive()
                SettingsActivity.ACTION_DRIVE_SETTINGS -> showDriveSettingsDialog()
                SettingsActivity.ACTION_ACCOUNT_PIN -> showAccountPinDialog()
                SettingsActivity.ACTION_BULK_IMPORT -> showBulkImportDialog()
                SettingsActivity.ACTION_EXPORT_BACKUP -> exportBackupViaShare()
                SettingsActivity.ACTION_RESTORE_BACKUP -> showRestoreBackupDialog()
            }
        }
    }

    private lateinit var repo: MemoRepository

    private lateinit var txtCountToday: TextView
    private lateinit var txtCountUpcoming: TextView
    private lateinit var txtCountImportant: TextView
    private lateinit var txtCountAll: TextView
    private lateinit var txtCountNoAlarm: TextView
    private lateinit var txtCountCompleted: TextView
    private lateinit var containerCategoryCards: LinearLayout
    private lateinit var imgToggleCategories: ImageView
    private var categoriesExpanded: Boolean = true
    private lateinit var containerRecentMemos: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 알람 알림 권한 (안드로이드 13 이상). 이미 골랐으면 다시 뜨지 않는다.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        repo = MemoRepository(this)

        txtCountToday = findViewById(R.id.txt_count_today)
        txtCountUpcoming = findViewById(R.id.txt_count_upcoming)
        txtCountImportant = findViewById(R.id.txt_count_important)
        txtCountAll = findViewById(R.id.txt_count_all)
        txtCountNoAlarm = findViewById(R.id.txt_count_no_alarm)
        txtCountCompleted = findViewById(R.id.txt_count_completed)
        containerCategoryCards = findViewById(R.id.container_category_cards)
        imgToggleCategories = findViewById(R.id.img_toggle_categories)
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
        findViewById<View>(R.id.card_summary_no_alarm).setOnClickListener {
            openList(MemoListActivity.MODE_NO_ALARM, "알림 없음")
        }
        findViewById<View>(R.id.btn_toggle_categories).setOnClickListener {
            categoriesExpanded = !categoriesExpanded
            containerCategoryCards.visibility = if (categoriesExpanded) View.VISIBLE else View.GONE
            imgToggleCategories.rotation = if (categoriesExpanded) 0f else 180f
        }
        findViewById<View>(R.id.card_summary_completed).setOnClickListener {
            openList(MemoListActivity.MODE_COMPLETED, "완료됨")
        }

        findViewById<View>(R.id.btn_dash_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }

        findViewById<View>(R.id.btn_dash_more).setOnClickListener { anchor ->
            showDashboardMenu(anchor)
        }

        findViewById<View>(R.id.bar_quick_add).setOnClickListener {
            startActivity(Intent(this, QuickInputActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        // 대시보드로 돌아왔다 = 계정 카테고리를 나왔다 → 자동 잠금
        com.pickle.memowidget.data.AccountVault.lockSession()
        applyDashboardStyle()
        refreshDashboard()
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

    /** 카테고리 관리: 이름·색·아이콘 바꾸기, 순서, 삭제, 추가 */
    private fun showCategoryManager() {
        val names = repo.getCategories()
        val options = (names + "+ 카테고리 추가").toTypedArray()
        DarkUi.showChoice(this, "카테고리 관리", options) { which ->
            if (which == names.size) { startActivity(Intent(this, CategoryEditActivity::class.java)); return@showChoice }
            val name = names[which]
            DarkUi.showChoice(this, name, arrayOf("이름·색·아이콘 바꾸기", "위로 옮기기", "아래로 옮기기", "삭제")) { act ->
                when (act) {
                    0 -> startActivity(Intent(this, CategoryEditActivity::class.java)
                        .putExtra(CategoryEditActivity.EXTRA_EDIT_CATEGORY_NAME, name))
                    1, 2 -> { repo.moveCategory(name, if (act == 1) -1 else 1); refreshDashboard(); showCategoryManager() }
                    3 -> {
                        val ok = repo.deleteCategory(name)
                        android.widget.Toast.makeText(this,
                            if (ok) "'$name' 카테고리를 지웠어요" else "메모가 있거나 보호된 카테고리라 지울 수 없어요",
                            android.widget.Toast.LENGTH_SHORT).show()
                        refreshDashboard()
                    }
                }
            }
        }
    }

    private fun buildDrawerRow(
        label: String,
        count: Int,
        rawRes: Int?,
        fallbackRes: Int,
        colorHex: String,
        onClick: () -> Unit
    ): View {
        val d = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((10 * d).toInt(), (9 * d).toInt(), (10 * d).toInt(), (9 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (2 * d).toInt() }
            setOnClickListener {
                findViewById<View>(R.id.drawer_backdrop)?.visibility = View.GONE
                onClick()
            }
        }
        val iv = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()).apply {
                marginEnd = (12 * d).toInt()
            }
        }
        if (rawRes != null) {
            DarkUi.bindGifRawIcon(iv, rawRes, colorHex)
        } else {
            iv.setImageResource(fallbackRes)
            iv.setColorFilter(DarkUi.ink)
            iv.background = DarkUi.pastelCircle(Color.parseColor(colorHex), d)
            val pd = (6 * d).toInt()
            iv.setPadding(pd, pd, pd, pd)
        }
        val tvName = TextView(this).apply {
            text = label
            setTextColor(DarkUi.ink)
            textSize = 14.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvCount = TextView(this).apply {
            text = count.toString()
            setTextColor(DarkUi.muted)
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        row.addView(iv)
        row.addView(tvName)
        row.addView(tvCount)
        return row
    }

    /** 카테고리 드로어의 동작 행(노션 동기화·노션 설정)을 만든다. */
    private fun buildDrawerActionRow(label: String, onClick: () -> Unit): View {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(DarkUi.ink)
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (6 * d).toInt() }
            background = DarkUi.circle(DarkUi.cardHi)
            setOnClickListener {
                findViewById<View>(R.id.drawer_backdrop)?.visibility = View.GONE
                onClick()
            }
        }
    }

    private fun showDashboardMenu(@Suppress("UNUSED_PARAMETER") anchor: View) {
        val backdrop = findViewById<View>(R.id.drawer_backdrop) ?: return
        val sumBox = findViewById<LinearLayout>(R.id.drawer_summary_container) ?: return
        val catBox = findViewById<LinearLayout>(R.id.drawer_categories_container) ?: return

        sumBox.removeAllViews()
        sumBox.addView(buildDrawerRow("오늘", repo.countToday(), R.raw.gif_364_calendar_dots, R.drawable.ic_calendar, "#75B2F8") {
            openList(MemoListActivity.MODE_TODAY, "오늘")
        })
        sumBox.addView(buildDrawerRow("예정", repo.countUpcoming(), R.raw.gif_45_clock, R.drawable.ic_time, "#F47B7B") {
            openList(MemoListActivity.MODE_UPCOMING, "예정")
        })
        sumBox.addView(buildDrawerRow("중요", repo.countImportant(), R.raw.gif_237_star, R.drawable.ic_star_filled, "#F8CF47") {
            openList(MemoListActivity.MODE_IMPORTANT, "중요")
        })
        sumBox.addView(buildDrawerRow("전체", repo.countActiveAll(), R.raw.gif_12_layers, R.drawable.ic_cat_list, "#57D2C6") {
            openList(MemoListActivity.MODE_ALL, "전체")
        })
        sumBox.addView(buildDrawerRow("알림 없음", repo.countNoAlarm(), R.raw.gif_400_bookmark, R.drawable.ic_cat_list, "#A0A4AE") {
            openList(MemoListActivity.MODE_NO_ALARM, "알림 없음")
        })
        sumBox.addView(buildDrawerRow("완료됨", repo.countCompleted(), R.raw.gif_4489_check_circle_empty, R.drawable.ic_detail_done, "#B2DC72") {
            openList(MemoListActivity.MODE_COMPLETED, "완료됨")
        })

        catBox.removeAllViews()
        repo.getCategoryProfiles().forEach { profile ->
            val effectiveKey = if (profile.name == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && profile.iconKey == "bell") "gif_94_lock" else profile.iconKey
            val rawRes = CategoryProfile.gifRawResFor(effectiveKey)
            catBox.addView(buildDrawerRow(profile.name, repo.countByCategory(profile.name), rawRes, CategoryProfile.iconResFor(profile.iconKey), profile.colorHex) {
                if (profile.name == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && !com.pickle.memowidget.data.AccountVault.isSessionUnlocked) {
                    com.pickle.memowidget.ui.promptAccountUnlock(this) {
                        openList(MemoListActivity.MODE_CATEGORY, profile.name, profile.name)
                    }
                } else {
                    openList(MemoListActivity.MODE_CATEGORY, profile.name, profile.name)
                }
            })
        }

        // 노션 동기화·노션 설정은 드로어 안의 동작 행으로 유지한다.
        val actionBox = findViewById<LinearLayout>(R.id.drawer_actions_container)
        actionBox?.removeAllViews()
        actionBox?.addView(buildDrawerActionRow("노션 지금 동기화") { syncPendingToNotion() })
        actionBox?.addView(buildDrawerActionRow("노션 연동 설정") { showNotionSettingsDialog() })

        val openSettings = {
            backdrop.visibility = View.GONE
            settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
        }
        backdrop.setOnClickListener { backdrop.visibility = View.GONE }
        findViewById<View>(R.id.btn_drawer_settings)?.setOnClickListener { openSettings() }
        findViewById<View>(R.id.btn_drawer_settings_row)?.setOnClickListener { openSettings() }
        findViewById<ImageView>(R.id.img_drawer_settings_row)?.setColorFilter(DarkUi.accent)
        findViewById<View>(R.id.btn_drawer_manage_cats)?.setOnClickListener {
            backdrop.visibility = View.GONE
            showCategoryManager()
        }

        backdrop.visibility = View.VISIBLE
    }

    private fun applyDashboardStyle() {
        DarkUi.applyActivityTheme(this)
        val density = resources.displayMetrics.density
        listOf(
            R.id.card_summary_today, R.id.card_summary_upcoming, R.id.card_summary_important,
            R.id.card_summary_all, R.id.card_summary_no_alarm, R.id.card_summary_completed
        ).forEach { findViewById<View>(it)?.background = DarkUi.card(density) }
        // 요약 카드 아이콘: 파스텔 원형 배경 + Lordicon GIF
        listOf(
            R.id.img_sum_today to (R.raw.gif_364_calendar_dots to "#75B2F8"),
            R.id.img_sum_upcoming to (R.raw.gif_45_clock to "#F47B7B"),
            R.id.img_sum_important to (R.raw.gif_237_star to "#F8CF47"),
            R.id.img_sum_all to (R.raw.gif_12_layers to "#57D2C6"),
            R.id.img_sum_no_alarm to (R.raw.gif_400_bookmark to "#A0A4AE"),
            R.id.img_sum_completed to (R.raw.gif_4489_check_circle_empty to "#B2DC72")
        ).forEach { (id, pair) ->
            findViewById<ImageView>(id)?.let { iv ->
                DarkUi.bindGifRawIcon(iv, pair.first, pair.second)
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
        txtCountNoAlarm.text = repo.countNoAlarm().toString()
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
            for (col in 0 until 3) {
                if (idx + col < profiles.size) {
                    val profile = profiles[idx + col]
                    val card = inflater.inflate(R.layout.item_dashboard_category_card, row, false)
                    card.background = DarkUi.card(density)
                    card.layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply {
                        if (col > 0) marginStart = gap / 2
                        if (col < 2) marginEnd = gap / 2
                    }
                    val icon = card.findViewById<ImageView>(R.id.img_dash_cat_icon)
                    val name = card.findViewById<TextView>(R.id.txt_dash_cat_name)
                    val count = card.findViewById<TextView>(R.id.txt_dash_cat_count)

                    val effectiveKey = if (profile.name == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && profile.iconKey == "bell") "gif_94_lock" else profile.iconKey
                    DarkUi.bindCategoryIcon(icon, effectiveKey, profile.colorHex)
                    name.text = profile.name
                    count.text = repo.countByCategory(profile.name).toString()

                    card.setOnClickListener {
                        if (profile.name == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && !com.pickle.memowidget.data.AccountVault.isSessionUnlocked) {
                            com.pickle.memowidget.ui.promptAccountUnlock(this) {
                                openList(MemoListActivity.MODE_CATEGORY, profile.name, profile.name)
                            }
                        } else {
                            openList(MemoListActivity.MODE_CATEGORY, profile.name, profile.name)
                        }
                    }
                    // 길게 누르면 카테고리 이름·색·아이콘 편집
                    card.setOnLongClickListener {
                        startActivity(Intent(this, CategoryEditActivity::class.java)
                            .putExtra(CategoryEditActivity.EXTRA_EDIT_CATEGORY_NAME, profile.name))
                        true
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
            idx += 3
        }
    }

    private fun renderRecentMemos() {
        containerRecentMemos.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val activeMemos = repo.getAllMemos().filter { !it.isDone && it.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }.take(15)

        if (activeMemos.isEmpty()) {
            val empty = TextView(this).apply {
                text = "아래 '메모 추가'를 눌러 첫 메모를 적어보세요."
                setTextColor(com.pickle.memowidget.ui.DarkUi.muted)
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
        view.background = DarkUi.card(resources.displayMetrics.density)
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
                setTextColor(com.pickle.memowidget.ui.DarkUi.muted)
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
                    setTextColor((if (sub.isDone) com.pickle.memowidget.ui.DarkUi.ink3 else com.pickle.memowidget.ui.DarkUi.ink))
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
        val input = DarkUi.styleInput(EditText(this).apply {
                hint = "숫자 4자리"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                filters = arrayOf(android.text.InputFilter.LengthFilter(4))
                gravity = android.view.Gravity.CENTER
                textSize = 18f
            }, density)
        DarkUi.showModal(
            context = this,
            title = if (vault.isPinSet()) "계정 잠금 PIN 변경" else "계정 잠금 PIN 설정",
            subtitle = "4자리 비밀번호",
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
        val cats = repo.getCategories()
        var chosenCat = cats.firstOrNull() ?: "할 일"
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val catLabel = TextView(this).apply {
            text = "저장할 카테고리: $chosenCat (눌러서 변경)"
            setTextColor(DarkUi.accent)
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(4, 0, 4, (10 * density).toInt())
            setOnClickListener {
                DarkUi.showChoice(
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
        val input = DarkUi.styleInput(EditText(this).apply {
                hint = "한 줄에 메모 1개씩 붙여넣으세요\n(- 로 시작하는 줄은 하위 체크리스트)"
                minLines = 5
                textSize = 13.5f
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
            }, density)
        container.addView(catLabel)
        container.addView(input)

        DarkUi.showModal(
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
        val input = DarkUi.styleInput(EditText(this).apply {
                hint = "백업해 둔 JSON 텍스트를 붙여넣으세요"
                minLines = 5
                textSize = 13.5f
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
            }, density)
        DarkUi.showModal(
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
            Toast.makeText(this, "동기화할 메모가 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            var pushedCount = 0
            var pulledCount = 0
            var conflictCount = 0

            // 1) 이미 연결된 페이지는 노션 변경을 먼저 당겨온다 (양방향 동기화)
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

            // 2) 새 메모·바뀐 메모를 노션으로 올린다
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
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val editToken = DarkUi.styleInput(EditText(this).apply {
                hint = "Notion Integration Token (secret_...)"
                setText(repo.getNotionToken())
                textSize = 14f
                isSingleLine = true
            }, density)
        val editDbId = DarkUi.styleInput(EditText(this).apply {
                hint = "Notion Database ID (32자리)"
                setText(repo.getNotionDatabaseId())
                textSize = 14f
                isSingleLine = true
            }, density)
        container.addView(editToken)
        container.addView(editDbId, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * density).toInt() })

        DarkUi.showModal(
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
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val editUrl = DarkUi.styleInput(EditText(this).apply {
                hint = "GAS Web App URL (https://script.google.com/macros/s/.../exec)"
                setText(repo.getDriveWebhookUrl())
                textSize = 13f
                isSingleLine = true
            }, density)
        val editSecret = DarkUi.styleInput(EditText(this).apply {
                hint = "Webhook Secret Token"
                setText(repo.getDriveWebhookSecret())
                textSize = 14f
                isSingleLine = true
            }, density)
        container.addView(editUrl)
        container.addView(editSecret, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * density).toInt() })

        DarkUi.showModal(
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
