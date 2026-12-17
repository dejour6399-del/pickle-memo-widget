package com.pickle.memowidget

import com.pickle.memowidget.ui.DarkUi

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.widget.MemoWidgetProvider

class CategoryEditActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private var editingOldName: String? = null
    private var selectedColor: String = "#9A7DFF"
    private var selectedIcon: String = "bell"

    private lateinit var imgPreviewIcon: ImageView
    private lateinit var editCategoryName: EditText
    private lateinit var rowColorPalette: LinearLayout
    private lateinit var gridIcons: GridLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_category_edit)

        repo = MemoRepository(this)
        editingOldName = intent.getStringExtra(EXTRA_EDIT_CATEGORY_NAME)

        imgPreviewIcon = findViewById(R.id.img_edit_cat_preview)
        editCategoryName = findViewById(R.id.edit_cat_name)
        rowColorPalette = findViewById(R.id.row_color_palette)
        gridIcons = findViewById(R.id.grid_cat_icons)

        val old = editingOldName
        if (!old.isNullOrBlank()) {
            val profile = repo.getCategoryProfile(old)
            editCategoryName.setText(profile.name)
            selectedColor = profile.colorHex
            selectedIcon = profile.iconKey
        }

        findViewById<TextView>(R.id.btn_cat_edit_cancel).setOnClickListener { finish() }
        findViewById<TextView>(R.id.btn_cat_edit_save).setOnClickListener { saveCategory() }

        DarkUi.applyActivityTheme(this)
        renderAll()
    }

    private fun renderAll() {
        val density = resources.displayMetrics.density
        DarkUi.bindCategoryIcon(imgPreviewIcon, selectedIcon, selectedColor)

        renderColors()
        renderIcons()
    }

    private fun renderColors() {
        rowColorPalette.removeAllViews()
        val density = resources.displayMetrics.density
        val circlePx = (28 * density).toInt()
        val ringStroke = (2.5f * density).toInt().coerceAtLeast(2)

        // Wrap each color circle in an equal-weight container so all 8 fit cleanly with zero clipping
        CategoryProfile.PALETTE.forEach { hex ->
            val isSel = (hex == selectedColor)
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val circle = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(circlePx, circlePx)
                gravity = Gravity.CENTER
                text = if (isSel) "✓" else ""
                setTextColor(Color.WHITE)
                textSize = 13f
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(hex))
                    if (isSel) {
                        setStroke(ringStroke, DarkUi.ink)
                    }
                }
                setOnClickListener {
                    selectedColor = hex
                    renderAll()
                }
            }
            slot.addView(circle)
            rowColorPalette.addView(slot)
        }
    }

    private fun renderIcons() {
        gridIcons.removeAllViews()
        gridIcons.columnCount = 7
        val density = resources.displayMetrics.density
        val cellSize = (42 * density).toInt()
        val pad = (8 * density).toInt()
        val keys = CategoryProfile.ICON_KEYS

        keys.forEach { key ->
            val isSelected = (key == selectedIcon)
            val iv = ImageView(this).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = cellSize
                    height = cellSize
                    setMargins(5, 5, 5, 5)
                }
                val rawRes = CategoryProfile.gifRawResFor(key)
                if (rawRes != null) {
                    DarkUi.bindGifRawIcon(this, rawRes, if (isSelected) selectedColor else "#E6E8EE")
                    if (!isSelected) background = DarkUi.circle(DarkUi.cardHi)
                } else {
                    setPadding(pad, pad, pad, pad)
                    setImageResource(CategoryProfile.iconResFor(key))
                    setColorFilter(DarkUi.ink)
                    background = if (isSelected) DarkUi.pastelCircle(runCatching { Color.parseColor(selectedColor) }.getOrDefault(DarkUi.accent), density) else DarkUi.circle(DarkUi.cardHi)
                }
                setOnClickListener {
                    selectedIcon = key
                    renderAll()
                }
            }
            gridIcons.addView(iv)
        }
    }

    private fun saveCategory() {
        val name = editCategoryName.text.toString().trim()
        if (name.isEmpty()) {
            Toast.makeText(this, "카테고리 이름을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        val old = editingOldName
        val ok = if (!old.isNullOrBlank()) {
            repo.updateCategoryProfile(old, CategoryProfile(name, selectedColor, selectedIcon))
        } else {
            repo.addCategory(name, selectedColor, selectedIcon)
        }

        if (!ok) {
            Toast.makeText(this, "이미 있거나 사용할 수 없는 이름입니다.", Toast.LENGTH_SHORT).show()
            return
        }

        MemoWidgetProvider.refreshAllWidgets(this)
        setResult(RESULT_OK, Intent().putExtra(EXTRA_RESULT_NAME, name))
        finish()
    }

    companion object {
        const val EXTRA_EDIT_CATEGORY_NAME = "extra_edit_category_name"
        const val EXTRA_RESULT_NAME = "extra_result_name"
    }
}
