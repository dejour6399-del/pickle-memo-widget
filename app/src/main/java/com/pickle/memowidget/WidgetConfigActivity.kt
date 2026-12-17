package com.pickle.memowidget

import com.pickle.memowidget.ui.DarkUi

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.WidgetConfig
import com.pickle.memowidget.widget.MemoWidgetProvider

class WidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var repo: MemoRepository
    private var config = WidgetConfig()

    private lateinit var previewBg: ImageView
    private lateinit var previewHeader: TextView
    private lateinit var previewDivider: View
    private lateinit var previewItem1: TextView
    private lateinit var previewItem2: TextView
    private lateinit var previewCircle1: ImageView
    private lateinit var previewCircle2: ImageView

    private lateinit var txtCategoryValue: TextView
    private lateinit var txtOpacityValue: TextView
    private lateinit var txtThemeValue: TextView
    private lateinit var seekOpacity: SeekBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        setContentView(R.layout.activity_widget_config)
        DarkUi.applyActivityTheme(this)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        repo = MemoRepository(this)
        config = repo.getWidgetConfig(appWidgetId)

        previewBg = findViewById(R.id.preview_bg_image)
        previewHeader = findViewById(R.id.preview_header)
        previewDivider = findViewById(R.id.preview_divider)
        previewItem1 = findViewById(R.id.preview_item_1)
        previewItem2 = findViewById(R.id.preview_item_2)
        previewCircle1 = findViewById(R.id.preview_circle_1)
        previewCircle2 = findViewById(R.id.preview_circle_2)

        txtCategoryValue = findViewById(R.id.txt_cfg_category_value)
        txtOpacityValue = findViewById(R.id.txt_cfg_opacity_value)
        txtThemeValue = findViewById(R.id.txt_cfg_theme_value)
        seekOpacity = findViewById(R.id.seek_cfg_opacity)

        val switchPin = findViewById<SwitchCompat>(R.id.switch_cfg_pin_important)
        val switchCompleted = findViewById<SwitchCompat>(R.id.switch_cfg_show_completed)
        val switchBg = findViewById<SwitchCompat>(R.id.switch_cfg_bg)

        // 예전 '다크 모드 따르기' 값은 지금 보이는 색으로 고정해서 보여준다.
        if (config.themeMode == WidgetConfig.THEME_SYSTEM) {
            config = config.copy(themeMode = if (config.isDarkTheme(this)) WidgetConfig.THEME_DARK else WidgetConfig.THEME_LIGHT)
        }

        switchPin.isChecked = config.pinImportant
        switchCompleted.isChecked = config.showCompleted
        switchBg.isChecked = config.bgEnabled
        seekOpacity.progress = config.opacityPercent
        seekOpacity.isEnabled = config.bgEnabled

        findViewById<View>(R.id.row_cfg_category).setOnClickListener { showCategoryPicker() }
        findViewById<View>(R.id.row_cfg_sort).setOnClickListener { showSortPicker() }
        findViewById<View>(R.id.row_cfg_sections).setOnClickListener { showSectionsPicker() }
        findViewById<View>(R.id.row_cfg_noalarm).setOnClickListener { showNoAlarmPicker() }
        findViewById<View>(R.id.row_cfg_theme).setOnClickListener { showThemePicker() }

        switchPin.setOnCheckedChangeListener { _, checked ->
            config = config.copy(pinImportant = checked)
            renderPreview()
        }
        switchCompleted.setOnCheckedChangeListener { _, checked ->
            config = config.copy(showCompleted = checked)
            renderPreview()
        }
        switchBg.setOnCheckedChangeListener { _, checked ->
            config = config.copy(bgEnabled = checked)
            seekOpacity.isEnabled = checked
            renderPreview()
        }
        seekOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                config = config.copy(opacityPercent = progress)
                renderPreview()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<TextView>(R.id.btn_cfg_cancel).setOnClickListener { finish() }
        findViewById<TextView>(R.id.btn_cfg_save).setOnClickListener {
            repo.saveWidgetConfig(appWidgetId, config)
            MemoWidgetProvider.refreshWidget(this, appWidgetId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }

        renderPreview()
    }

    private fun showCategoryPicker() {
        val options = (listOf(MemoRepository.FILTER_ALL) +
            repo.getCategories().filter { it != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }).toTypedArray()
        val checkedIndex = options.indexOf(config.category).coerceAtLeast(0)
        DarkUi.showChoice(this, "위젯에 표시할 카테고리", options, checkedIndex) { which ->
            config = config.copy(category = options[which])
            renderPreview()
        }
    }

    private fun showSortPicker() {
        val modes = arrayOf(WidgetConfig.SORT_ALARM_ASC, WidgetConfig.SORT_ALARM_DESC, WidgetConfig.SORT_CREATED)
        val labels = modes.map { WidgetConfig.sortLabel(it) }.toTypedArray()
        DarkUi.showChoice(this, "정렬", labels, modes.indexOf(config.sortMode).coerceAtLeast(0)) { which ->
            config = config.copy(sortMode = modes[which])
            renderPreview()
        }
    }

    /** 중요(맨 위 고정) + 날짜 묶음을 골라 켜고 끈다. */
    private fun showSectionsPicker() {
        val names = listOf("중요") + WidgetConfig.SECTIONS
        val checked = names.map { if (it == "중요") config.pinImportant else it !in config.hiddenSections }.toBooleanArray()
        AlertDialog.Builder(this)
            .setTitle("표시할 묶음")
            .setMultiChoiceItems(names.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setNegativeButton("취소", null)
            .setPositiveButton("확인") { _, _ ->
                config = config.copy(
                    pinImportant = checked[0],
                    hiddenSections = names.filterIndexed { i, n -> i > 0 && !checked[i] }.toSet()
                )
                findViewById<SwitchCompat>(R.id.switch_cfg_pin_important).isChecked = config.pinImportant
                renderPreview()
            }
            .show()
    }

    private fun showNoAlarmPicker() {
        val cats = repo.getCategories().filter { it != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY }
        val checked = cats.map { config.noAlarmCategories.isEmpty() || it in config.noAlarmCategories }.toBooleanArray()
        AlertDialog.Builder(this)
            .setTitle("알림 없음에 보일 카테고리")
            .setMultiChoiceItems(cats.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setNegativeButton("취소", null)
            .setPositiveButton("확인") { _, _ ->
                val picked = cats.filterIndexed { i, _ -> checked[i] }.toSet()
                config = config.copy(noAlarmCategories = if (picked.size == cats.size) emptySet() else picked)
                renderPreview()
            }
            .show()
    }

    private fun showThemePicker() {
        val modes = arrayOf(WidgetConfig.THEME_LIGHT, WidgetConfig.THEME_DARK)
        DarkUi.showChoice(this, "색상", arrayOf("라이트", "다크"), modes.indexOf(config.themeMode).coerceAtLeast(0)) { which ->
            config = config.copy(themeMode = modes[which])
            renderPreview()
        }
    }

    private fun renderPreview() {
        txtCategoryValue.text = config.category
        txtOpacityValue.text = "${config.opacityPercent}%"
        txtThemeValue.text = if (config.isDarkTheme(this)) "다크" else "라이트"
        findViewById<TextView>(R.id.txt_cfg_sort_value).text = WidgetConfig.sortLabel(config.sortMode)
        val shown = (if (config.pinImportant) listOf("중요") else emptyList()) + WidgetConfig.SECTIONS.filter { it !in config.hiddenSections }
        findViewById<TextView>(R.id.txt_cfg_noalarm_value).text =
            if (config.noAlarmCategories.isEmpty()) "모두" else config.noAlarmCategories.joinToString(" · ")
        findViewById<TextView>(R.id.txt_cfg_sections_value).text =
            if (shown.size == WidgetConfig.SECTIONS.size + 1) "전체" else shown.joinToString(" · ").ifEmpty { "없음" }

        val isDark = config.isDarkTheme(this)
        previewBg.setColorFilter(if (isDark) Color.BLACK else Color.parseColor("#DEDAD0"))
        previewBg.imageAlpha = if (config.bgEnabled) MemoWidgetProvider.backgroundAlpha(config.opacityPercent) else 0

        val textColor = if (isDark) Color.WHITE else Color.parseColor("#262626")
        val dividerColor = if (isDark) Color.parseColor("#33FFFFFF") else Color.parseColor("#26000000")
        val circleRes = if (isDark) R.drawable.ic_circle_unchecked else R.drawable.ic_circle_unchecked_dark

        previewHeader.text = MemoWidgetProvider.headerText(config.category)
        previewHeader.setTextColor(textColor)
        previewDivider.setBackgroundColor(dividerColor)

        previewItem1.setTextColor(textColor)
        previewItem2.setTextColor(textColor)
        previewCircle1.setImageResource(circleRes)
        previewCircle2.setImageResource(circleRes)

        val sampleMemos = repo.getMemosForWidget(config)
        if (sampleMemos.isNotEmpty()) {
            previewItem1.text = sampleMemos[0].content + if (sampleMemos[0].isStarred) " ★" else ""
            previewItem2.text = sampleMemos.getOrNull(1)?.content ?: "새 메모를 추가해 보세요"
        } else {
            previewItem1.text = "장보기 목록 ★"
            previewItem2.text = "병원 예약 확인"
        }
    }
}
