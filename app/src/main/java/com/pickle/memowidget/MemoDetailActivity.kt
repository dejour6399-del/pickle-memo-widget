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

    private lateinit var vault: com.pickle.memowidget.data.AccountVault
    private var unlockedPin: String? = null
    private var isBinding: Boolean = false
    private lateinit var btnStar: ImageView
    private lateinit var txtTitle: android.widget.EditText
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
        com.pickle.memowidget.ui.ClayUi.applyActivityTheme(this)
        repo = MemoRepository(this)
        vault = com.pickle.memowidget.data.AccountVault(this)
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

        txtTitle.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (isBinding) return
                val m = currentMemo ?: return
                val newText = s?.toString()?.trim().orEmpty()
                if (newText.isNotEmpty() && newText != m.content) {
                    currentMemo = repo.updateMemo(m.copy(content = newText))
                    MemoWidgetProvider.refreshAllWidgets(this@MemoDetailActivity)
                }
            }
        })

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
                    val plain = if (m.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) {
                        vault.decryptText(s.text)
                    } else s.text
                    sb.append("\n").append(if (s.isDone) "✓ " else "○ ").append(plain)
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
            com.pickle.memowidget.ui.ClayUi.showConfirm(
                this,
                "휴지통으로 이동",
                "이 메모를 휴지통으로 이동할까요? 휴지통에서 언제든 복원할 수 있어요.",
                "삭제"
            ) {
                repo.deleteMemos(setOf(m.id))
                MemoWidgetProvider.refreshAllWidgets(this)
                Toast.makeText(this, "휴지통으로 이동했어요.", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        currentMemo = repo.getMemoById(memoId)
        val m = currentMemo
        if (m == null) {
            finish()
            return
        }
        if (m.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && !com.pickle.memowidget.data.AccountVault.isSessionUnlocked) {
            isBinding = true
            txtTitle.setText("")
            isBinding = false
            containerSubItems.removeAllViews()
            containerSubItems.visibility = View.GONE
            promptPinForAccount()
        } else {
            bindMemo()
        }
    }

    private fun promptPinForAccount() {
        val input = android.widget.EditText(this).apply {
            hint = "숫자 4자리"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(android.text.InputFilter.LengthFilter(4))
            gravity = android.view.Gravity.CENTER
            textSize = 18f
        }
        com.pickle.memowidget.ui.ClayUi.styleInput(input, resources.displayMetrics.density, com.pickle.memowidget.ui.ClayUi.mode(this))
        val title = if (vault.isPinSet()) "잠금 해제" else "PIN 설정"
        com.pickle.memowidget.ui.ClayUi.showModal(
            context = this,
            title = title,
            bodyView = input,
            confirmText = "확인",
            cancelable = false,
            onCancel = { finish() }
        ) { dlg ->
            val pin = input.text.toString().trim()
            val ok = if (vault.isPinSet()) vault.verifyPin(pin) else vault.setPin(pin)
            if (ok) {
                unlockedPin = pin
                dlg.dismiss()
                bindMemo()
            } else {
                Toast.makeText(this, "PIN이 일치하지 않아요.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun bindMemo() {
        val m = currentMemo ?: return
        isBinding = true
        btnStar.setImageResource(if (m.isStarred) R.drawable.ic_star_filled else R.drawable.ic_star_outline)
        if (txtTitle.text.toString() != m.content) {
            txtTitle.setText(m.content)
        }
        isBinding = false
        txtTitle.paintFlags = if (m.isDone) {
            txtTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            txtTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        txtTitle.setTextColor(Color.parseColor(if (m.isDone) "#9CA3AF" else "#4A342A"))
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
                val displaySub = if (m.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) {
                    vault.decryptText(sub.text)
                } else {
                    sub.text
                }
                txt.text = displaySub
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

        val schedParts = listOf(m.timeText, if (m.repeatRule != "반복 안 함") m.repeatRule else "")
            .filter { it.isNotBlank() }
        if (schedParts.isEmpty()) {
            rowSchedule.visibility = View.GONE
        } else {
            rowSchedule.visibility = View.VISIBLE
            txtSchedule.text = schedParts.joinToString(" · ")
        }

        val profile = repo.getCategoryProfile(m.category)
        imgCategoryIcon.setImageResource(CategoryProfile.iconResFor(profile.iconKey, com.pickle.memowidget.ui.ClayUi.mode(this)))
        imgCategoryIcon.clearColorFilter()
        txtCategoryName.text = m.category

        val createdRaw = m.createdAtIso.take(10)
        val createdPretty = if (createdRaw.length == 10 && createdRaw[4] == '-') {
            "${createdRaw.substring(2, 4)}. ${createdRaw.substring(5, 7)}. ${createdRaw.substring(8, 10)}."
        } else {
            createdRaw
        }
        txtCreatedDate.visibility = View.GONE
    }

    companion object {
        const val EXTRA_MEMO_ID = "extra_memo_id"
    }
}
