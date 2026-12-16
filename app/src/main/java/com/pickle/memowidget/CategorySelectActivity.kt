package com.pickle.memowidget

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.CategoryProfile

class CategorySelectActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private lateinit var listContainer: LinearLayout
    private var currentCategory: String = "할 일"

    private val addCategoryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val newName = result.data?.getStringExtra(CategoryEditActivity.EXTRA_RESULT_NAME)
            if (!newName.isNullOrBlank()) {
                val data = Intent().putExtra(EXTRA_SELECTED_CATEGORY, newName)
                setResult(RESULT_OK, data)
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_category_select)
        com.pickle.memowidget.ui.ClayUi.applyActivityTheme(this)

        repo = MemoRepository(this)
        currentCategory = intent.getStringExtra(EXTRA_CURRENT_CATEGORY)
            ?: repo.getLastSelectedCategory()

        listContainer = findViewById(R.id.container_category_rows)

        findViewById<ImageView>(R.id.btn_category_back).setOnClickListener { finish() }

        findViewById<View>(R.id.row_add_category).setOnClickListener {
            addCategoryLauncher.launch(Intent(this, CategoryEditActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        renderCategories()
    }

    private fun renderCategories() {
        listContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val mode = com.pickle.memowidget.ui.ClayUi.mode(this)
        val radioCheckedColor = Color.parseColor(com.pickle.memowidget.ui.ClayUi.accentStrongHex(mode))
        val radioUncheckedColor = Color.parseColor(com.pickle.memowidget.ui.ClayUi.ink3Hex(mode))

        repo.getCategoryProfiles().forEach { profile ->
            val row = inflater.inflate(R.layout.item_category_row, listContainer, false)
            val imgRadio = row.findViewById<ImageView>(R.id.img_cat_radio)
            val imgBell = row.findViewById<ImageView>(R.id.img_cat_bell)
            val txtName = row.findViewById<TextView>(R.id.txt_cat_name)
            val txtCount = row.findViewById<TextView>(R.id.txt_cat_count)

            val selected = (profile.name == currentCategory)
            imgRadio.setImageResource(
                if (selected) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked
            )
            imgRadio.setColorFilter(if (selected) radioCheckedColor else radioUncheckedColor)
            imgBell.setImageResource(CategoryProfile.iconResFor(profile.iconKey, mode))
            imgBell.clearColorFilter()
            txtName.text = profile.name
            txtCount.text = repo.countByCategory(profile.name).toString()

            row.setOnClickListener {
                val data = Intent().putExtra(EXTRA_SELECTED_CATEGORY, profile.name)
                setResult(RESULT_OK, data)
                finish()
            }
            listContainer.addView(row)
        }
    }

    companion object {
        const val EXTRA_CURRENT_CATEGORY = "extra_current_category"
        const val EXTRA_SELECTED_CATEGORY = "extra_selected_category"
    }
}
