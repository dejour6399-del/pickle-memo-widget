package com.pickle.memowidget

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.MemoItem

class SearchActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private lateinit var editSearch: EditText
    private lateinit var containerRecent: LinearLayout
    private lateinit var panelRecentCard: View
    private lateinit var containerResults: LinearLayout

    private var activeFilter: String? = null

    private lateinit var chipDone: TextView
    private lateinit var chipChecklist: TextView
    private lateinit var chipImage: TextView
    private lateinit var chipLink: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)

        repo = MemoRepository(this)
        editSearch = findViewById(R.id.edit_search_query)
        containerRecent = findViewById(R.id.container_recent_searches)
        panelRecentCard = findViewById(R.id.panel_recent_card)
        containerResults = findViewById(R.id.container_search_results)

        chipDone = findViewById(R.id.chip_filter_done)
        chipChecklist = findViewById(R.id.chip_filter_checklist)
        chipImage = findViewById(R.id.chip_filter_image)
        chipLink = findViewById(R.id.chip_filter_link)

        findViewById<View>(R.id.btn_search_back).setOnClickListener { finish() }

        findViewById<View>(R.id.btn_clear_recent).setOnClickListener {
            repo.clearRecentSearches()
            renderRecentSearches()
        }

        fun toggleFilter(key: String) {
            activeFilter = if (activeFilter == key) null else key
            updateFilterChips()
            renderResults()
        }

        chipDone.setOnClickListener { toggleFilter("done") }
        chipChecklist.setOnClickListener { toggleFilter("checklist") }
        chipImage.setOnClickListener { toggleFilter("image") }
        chipLink.setOnClickListener { toggleFilter("link") }

        editSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderResults()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        editSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val q = editSearch.text.toString().trim()
                if (q.isNotEmpty()) {
                    repo.addRecentSearch(q)
                    renderRecentSearches()
                }
                renderResults()
                true
            } else {
                false
            }
        }

        com.pickle.memowidget.ui.ClayUi.applyActivityTheme(this)
        updateFilterChips()
        renderRecentSearches()
        renderResults()
    }

    private fun updateFilterChips() {
        val density = resources.displayMetrics.density
        val mode = com.pickle.memowidget.ui.ClayUi.mode(this)
        val ink = Color.parseColor(com.pickle.memowidget.ui.ClayUi.inkHex(mode))
        val pairs = listOf(
            chipDone to "done",
            chipChecklist to "checklist",
            chipImage to "image",
            chipLink to "link"
        )
        pairs.forEach { (view, key) ->
            val active = (activeFilter == key)
            view.setTextColor(if (active) Color.WHITE else ink)
            view.background = com.pickle.memowidget.ui.ClayUi.clayChip(density, mode, selected = active)
        }
    }

    private fun renderRecentSearches() {
        containerRecent.removeAllViews()
        val recent = repo.getRecentSearches()
        panelRecentCard.visibility = if (recent.isEmpty()) View.GONE else View.VISIBLE

        recent.forEach { q ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(16, 12, 16, 12)
            }
            val tv = TextView(this).apply {
                text = q
                textSize = 14f
                setTextColor(Color.parseColor("#222222"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    editSearch.setText(q)
                    editSearch.setSelection(q.length)
                    renderResults()
                }
            }
            val btnX = TextView(this).apply {
                text = "✕"
                textSize = 14f
                setTextColor(Color.parseColor("#8B7366"))
                setPadding(16, 0, 8, 0)
                setOnClickListener {
                    repo.removeRecentSearch(q)
                    renderRecentSearches()
                }
            }
            row.addView(tv)
            row.addView(btnX)
            containerRecent.addView(row)
        }
    }

    private fun renderResults() {
        containerResults.removeAllViews()
        val query = editSearch.text.toString().trim()
        if (query.isEmpty() && activeFilter == null) {
            return
        }

        val matches = repo.getAllMemos().filter { memo ->
            val filterOk = when (activeFilter) {
                "done" -> memo.isDone
                "checklist" -> memo.subItems.isNotEmpty()
                "image" -> memo.photoPaths.isNotEmpty()
                "link" -> memo.hasLink()
                else -> true
            }
            val queryOk = query.isEmpty() ||
                memo.content.contains(query, ignoreCase = true) ||
                memo.category.contains(query, ignoreCase = true) ||
                memo.subItems.any { it.text.contains(query, ignoreCase = true) }
            filterOk && queryOk
        }

        if (matches.isEmpty()) {
            val empty = TextView(this).apply {
                text = "검색 결과가 없습니다."
                setTextColor(Color.parseColor("#8B7366"))
                textSize = 14f
                setPadding(16, 48, 16, 48)
                gravity = android.view.Gravity.CENTER
            }
            containerResults.addView(empty)
            return
        }

        val inflater = LayoutInflater.from(this)
        matches.forEach { memo ->
            val view = inflater.inflate(R.layout.item_memo_card, containerResults, false)
            view.findViewById<ImageView>(R.id.img_card_check).setImageResource(
                if (memo.isDone) R.drawable.ic_sub_checked else R.drawable.ic_sub_unchecked
            )
            view.findViewById<TextView>(R.id.txt_card_title).text =
                if (memo.isStarred) "${memo.content} ★" else memo.content
            val meta = view.findViewById<TextView>(R.id.txt_card_date)
            meta.visibility = View.VISIBLE
            meta.text = "${memo.category} · ${memo.formattedDisplayDate().ifBlank { "날짜 없음" }}"
            view.findViewById<View>(R.id.container_card_subitems).visibility = View.GONE
            view.findViewById<View>(R.id.img_card_thumb).visibility = View.GONE
            view.setOnClickListener {
                startActivity(Intent(this, MemoDetailActivity::class.java).apply {
                    putExtra(MemoDetailActivity.EXTRA_MEMO_ID, memo.id)
                })
            }
            containerResults.addView(view)
        }
    }
}
