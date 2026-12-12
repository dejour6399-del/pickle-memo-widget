package com.pickle.memowidget

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository

class CategorySelectActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private lateinit var listContainer: LinearLayout
    private var currentCategory: String = "할 일"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_category_select)

        repo = MemoRepository(this)
        currentCategory = intent.getStringExtra(EXTRA_CURRENT_CATEGORY)
            ?: repo.getLastSelectedCategory()

        listContainer = findViewById(R.id.container_category_rows)

        findViewById<ImageView>(R.id.btn_category_back).setOnClickListener {
            finish()
        }

        findViewById<View>(R.id.row_add_category).setOnClickListener {
            showAddCategoryDialog()
        }

        renderCategories()
    }

    private fun renderCategories() {
        listContainer.removeAllViews()
        val categories = repo.getCategories()
        val inflater = LayoutInflater.from(this)

        categories.forEach { cat ->
            val row = inflater.inflate(R.layout.item_category_row, listContainer, false)
            val imgRadio = row.findViewById<ImageView>(R.id.img_cat_radio)
            val imgBell = row.findViewById<ImageView>(R.id.img_cat_bell)
            val txtName = row.findViewById<TextView>(R.id.txt_cat_name)
            val txtCount = row.findViewById<TextView>(R.id.txt_cat_count)

            val selected = (cat == currentCategory)
            imgRadio.setImageResource(
                if (selected) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked
            )
            imgBell.setColorFilter(Color.parseColor(QuickInputActivity.categoryColorFor(cat)))
            txtName.text = cat
            txtCount.text = repo.countByCategory(cat).toString()

            row.setOnClickListener {
                val data = Intent().putExtra(EXTRA_SELECTED_CATEGORY, cat)
                setResult(RESULT_OK, data)
                finish()
            }
            listContainer.addView(row)
        }
    }

    private fun showAddCategoryDialog() {
        val input = EditText(this).apply {
            hint = "새 카테고리 이름 (예: 스튜디오, 회의)"
            setPadding(48, 32, 48, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("카테고리 추가")
            .setView(input)
            .setPositiveButton("추가") { _, _ ->
                val name = input.text.toString().trim()
                if (repo.addCategory(name)) {
                    currentCategory = name
                    val data = Intent().putExtra(EXTRA_SELECTED_CATEGORY, name)
                    setResult(RESULT_OK, data)
                    finish()
                } else {
                    Toast.makeText(this, "이미 있거나 사용할 수 없는 이름입니다.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    companion object {
        const val EXTRA_CURRENT_CATEGORY = "extra_current_category"
        const val EXTRA_SELECTED_CATEGORY = "extra_selected_category"
    }
}
