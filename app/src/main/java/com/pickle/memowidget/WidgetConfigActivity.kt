package com.pickle.memowidget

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
import com.pickle.memowidget.data.AccountVault
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.WidgetConfig
import com.pickle.memowidget.ui.ClayUi
import com.pickle.memowidget.widget.MemoWidgetProvider

class WidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var repo: MemoRepository
    private var config = WidgetConfig()

    private lateinit var previewBg: ImageView
    private lateinit var previewCategoryIcon: ImageView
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
        com.pickle.memowidget.ui.ClayUi.applyActivityTheme(this)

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
        previewCategoryIcon = findViewById(R.id.preview_category_icon)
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

        switchPin.isChecked = config.pinImportant
        switchCompleted.isChecked = config.showCompleted
        switchBg.isChecked = config.bgEnabled
        seekOpacity.progress = config.opacityPercent

        findViewById<View>(R.id.row_cfg_category).setOnClickListener { showCategoryPicker() }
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

        seekOpacity.isEnabled = config.bgEnabled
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
        val visibleCats = repo.getCategories().filter { it != AccountVault.ACCOUNT_CATEGORY }
        val options = (listOf(MemoRepository.FILTER_ALL) + visibleCats).toTypedArray()
        val checkedIndex = options.indexOf(config.category).coerceAtLeast(0)
        ClayUi.showChoice(this, "위젯에 표시할 카테고리", options, checkedIndex) { which ->
            config = config.copy(category = options[which])
            renderPreview()
        }
    }

    private fun showThemePicker() {
        val labels = arrayOf("폰 설정 따름", "라이트", "다크")
        val values = arrayOf(WidgetConfig.THEME_SYSTEM, WidgetConfig.THEME_LIGHT, WidgetConfig.THEME_DARK)
        val checkedIndex = values.indexOf(config.themeMode).coerceAtLeast(0)
        com.pickle.memowidget.ui.ClayUi.showChoice(this, "색상", labels, checkedIndex) { which ->
            config = config.copy(themeMode = values[which])
            renderPreview()
        }
    }

    private fun renderPreview() {
        txtCategoryValue.text = config.category
        txtOpacityValue.text = if (config.bgEnabled) "${config.opacityPercent}%" else "꺼짐"
        txtThemeValue.text = config.themeLabel()

        val isDark = config.isDarkTheme(this)
        val bgColor = if (isDark) Color.parseColor("#181A18") else Color.parseColor("#FFFFFF")
        val alpha = if (config.bgEnabled) (config.opacityPercent * 255) / 100 else 0

        previewBg.setColorFilter(bgColor)
        previewBg.imageAlpha = alpha

        val textColor = if (isDark) Color.WHITE else Color.parseColor("#4A342A")
        val dividerColor = if (isDark) Color.parseColor("#26FFFFFF") else Color.parseColor("#1F000000")
        val circleRes = if (isDark) R.drawable.ic_circle_unchecked else R.drawable.ic_circle_unchecked_dark

        val themeMode = ClayUi.mode(this)
        val iconKey = if (config.category == MemoRepository.FILTER_ALL) {
            "goals"
        } else {
            repo.getCategoryProfile(config.category).iconKey
        }
        previewCategoryIcon.setImageResource(CategoryProfile.iconResFor(iconKey, themeMode))
        previewCategoryIcon.clearColorFilter()

        previewHeader.text = "${config.category} ▾"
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
            previewItem1.text = "노션 API 연결 테스트 ★"
            previewItem2.text = "스튜디오 할 일 화면 연동 확인"
        }
    }
}
