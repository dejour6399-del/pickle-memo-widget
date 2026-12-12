package com.pickle.memowidget

import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import java.io.File

class MemoDetailActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private var memoId: String = ""
    private var currentMemo: MemoItem? = null

    private lateinit var btnStar: ImageView
    private lateinit var txtTitle: TextView
    private lateinit var containerSubItems: LinearLayout
    private lateinit var containerPhotos: LinearLayout
    private lateinit var rowSchedule: View
    private lateinit var txtSchedule: TextView
    private lateinit var imgCategoryIcon: ImageView
    private lateinit var txtCategoryName: TextView
    private lateinit var txtCreatedDate: TextView
    private lateinit var txtDoneLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_memo_detail)
        repo = MemoRepository(this)
        memoId = intent.getStringExtra(EXTRA_MEMO_ID).orEmpty()

        btnStar = findViewById(R.id.btn_detail_star)
        txtTitle = findViewById(R.id.txt_detail_title)
        containerSubItems = findViewById(R.id.container_detail_subitems)
        containerPhotos = findViewById(R.id.container_detail_photos)
        rowSchedule = findViewById(R.id.row_detail_schedule)
        txtSchedule = findViewById(R.id.txt_detail_schedule)
        imgCategoryIcon = findViewById(R.id.img_detail_cat_icon)
        txtCategoryName = findViewById(R.id.txt_detail_cat_name)
        txtCreatedDate = findViewById(R.id.txt_detail_created)
        txtDoneLabel = findViewById(R.id.txt_detail_done_label)

        findViewById<View>(R.id.btn_detail_back).setOnClickListener { finish() }

        btnStar.setOnClickListener {
            val m = currentMemo ?: return@setOnClickListener
            currentMemo = repo.updateMemo(m.copy(isStarred = !m.isStarred))
            MemoWidgetProvider.refreshAllWidgets(this)
            bindMemo()
        }

        findViewById<View>(R.id.btn_detail_done).setOnClickListener {
            val m = currentMemo ?: return@setOnClickListener
            currentMemo = repo.toggleDone(m.id)
            MemoWidgetProvider.refreshAllWidgets(this)
            Toast.makeText(
                this,
                if (currentMemo?.isDone == true) "할 일을 완료했어요." else "완료를 취소했어요.",
                Toast.LENGTH_SHORT
            ).show()
            bindMemo()
        }

        findViewById<View>(R.id.btn_detail_edit).setOnClickListener {
            val m = currentMemo ?: return@setOnClickListener
            startActivity(Intent(this, QuickInputActivity::class.java).apply {
                putExtra(QuickInputActivity.EXTRA_EDIT_MEMO_ID, m.id)
            })
        }

        findViewById<View>(R.id.btn_detail_share).setOnClickListener {
            val m = currentMemo ?: return@setOnClickListener
            val sb = StringBuilder(m.content)
            if (m.subItems.isNotEmpty()) {
                m.subItems.forEach { s ->
                    sb.append("\n").append(if (s.isDone) "✓ " else "○ ").append(s.text)
                }
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, sb.toString())
            }
            startActivity(Intent.createChooser(shareIntent, "텍스트 공유"))
        }

        findViewById<View>(R.id.btn_detail_delete).setOnClickListener {
            val m = currentMemo ?: return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("휴지통으로 이동")
                .setMessage("이 메모를 휴지통으로 이동할까요? 휴지통에서 언제든 복원할 수 있어요.")
                .setPositiveButton("삭제") { _, _ ->
                    repo.deleteMemos(setOf(m.id))
                    MemoWidgetProvider.refreshAllWidgets(this)
                    Toast.makeText(this, "휴지통으로 이동했어요.", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .setNegativeButton("취소", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        currentMemo = repo.getMemoById(memoId)
        if (currentMemo == null) {
            finish()
            return
        }
        bindMemo()
    }

    private fun bindMemo() {
        val m = currentMemo ?: return
        btnStar.setImageResource(if (m.isStarred) R.drawable.ic_star_filled else R.drawable.ic_star_outline)
        txtTitle.text = m.content
        txtTitle.paintFlags = if (m.isDone) {
            txtTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            txtTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        txtTitle.setTextColor(Color.parseColor(if (m.isDone) "#9CA3AF" else "#111111"))
        txtDoneLabel.text = if (m.isDone) "완료 취소" else "할 일 완료"

        containerSubItems.removeAllViews()
        if (m.subItems.isEmpty()) {
            containerSubItems.visibility = View.GONE
        } else {
            containerSubItems.visibility = View.VISIBLE
            val inflater = LayoutInflater.from(this)
            m.subItems.forEachIndexed { idx, sub ->
                val row = inflater.inflate(R.layout.item_card_subitem, containerSubItems, false)
                val check = row.findViewById<ImageView>(R.id.img_card_sub_check)
                val txt = row.findViewById<TextView>(R.id.txt_card_sub_text)
                check.setImageResource(if (sub.isDone) R.drawable.ic_sub_checked else R.drawable.ic_sub_unchecked)
                txt.text = sub.text
                txt.setTextColor(Color.parseColor(if (sub.isDone) "#9CA3AF" else "#222222"))
                row.setOnClickListener {
                    val updatedSubs = m.subItems.toMutableList()
                    updatedSubs[idx] = sub.copy(isDone = !sub.isDone)
                    currentMemo = repo.updateMemo(m.copy(subItems = updatedSubs))
                    MemoWidgetProvider.refreshAllWidgets(this)
                    bindMemo()
                }
                containerSubItems.addView(row)
            }
        }

        containerPhotos.removeAllViews()
        val validPhotos = m.photoPaths.filter { File(it).exists() }
        if (validPhotos.isEmpty()) {
            containerPhotos.visibility = View.GONE
        } else {
            containerPhotos.visibility = View.VISIBLE
            validPhotos.forEach { path ->
                val iv = ImageView(this).apply {
                    val size = (88 * resources.displayMetrics.density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        marginEnd = (8 * resources.displayMetrics.density).toInt()
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(BitmapFactory.decodeFile(path))
                }
                containerPhotos.addView(iv)
            }
        }

        val datePart = m.formattedDisplayDate()
        val schedParts = listOf(datePart, m.timeText, if (m.repeatRule != "반복 안 함") m.repeatRule else "")
            .filter { it.isNotBlank() }
        if (schedParts.isEmpty()) {
            rowSchedule.visibility = View.GONE
        } else {
            rowSchedule.visibility = View.VISIBLE
            txtSchedule.text = schedParts.joinToString(" · ")
        }

        val profile = repo.getCategoryProfile(m.category)
        imgCategoryIcon.setImageResource(CategoryProfile.iconResFor(profile.iconKey))
        imgCategoryIcon.setColorFilter(Color.parseColor(profile.colorHex))
        txtCategoryName.text = m.category

        val createdRaw = m.createdAtIso.take(10)
        val createdPretty = if (createdRaw.length == 10 && createdRaw[4] == '-') {
            "${createdRaw.substring(2, 4)}. ${createdRaw.substring(5, 7)}. ${createdRaw.substring(8, 10)}."
        } else {
            createdRaw
        }
        txtCreatedDate.text = "만든 날짜: $createdPretty"
    }

    companion object {
        const val EXTRA_MEMO_ID = "extra_memo_id"
    }
}
