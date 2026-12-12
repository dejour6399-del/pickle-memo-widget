package com.pickle.memowidget

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.model.SubItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

class QuickInputActivity : AppCompatActivity() {

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var repo: MemoRepository

    private var selectedDate: LocalDate = LocalDate.now()
    private var selectedCategory: String = "할 일"
    private var isStarred: Boolean = false

    private data class DraftSubItem(
        val id: String = UUID.randomUUID().toString(),
        var text: String = "",
        var isDone: Boolean = false
    )

    private val draftSubItems = mutableListOf<DraftSubItem>()
    private val draftPhotoPaths = mutableListOf<String>()

    private lateinit var editTitle: EditText
    private lateinit var containerSubItems: LinearLayout
    private lateinit var containerPhotos: LinearLayout
    private lateinit var txtDateValue: TextView
    private lateinit var txtCategoryValue: TextView
    private lateinit var imgCategoryIcon: ImageView
    private lateinit var btnStar: ImageView
    private lateinit var btnSave: TextView

    private val categoryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val chosen = result.data?.getStringExtra(CategorySelectActivity.EXTRA_SELECTED_CATEGORY)
            if (!chosen.isNullOrBlank()) {
                selectedCategory = chosen
                updateCategoryUi()
            }
        }
    }

    private val takePhotoLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            val path = saveBitmapToInternal(bitmap)
            if (path != null) {
                draftPhotoPaths.add(path)
                renderPhotos()
                updateSaveButtonState()
            }
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val path = copyUriToInternal(uri)
            if (path != null) {
                draftPhotoPaths.add(path)
                renderPhotos()
                updateSaveButtonState()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_input)

        repo = MemoRepository(this)
        selectedCategory = intent.getStringExtra(EXTRA_INITIAL_CATEGORY)
            ?.takeIf { it.isNotBlank() }
            ?: repo.getLastSelectedCategory()

        editTitle = findViewById(R.id.edit_memo_title)
        containerSubItems = findViewById(R.id.container_subitems)
        containerPhotos = findViewById(R.id.container_photos)
        val btnAddChecklist = findViewById<ImageView>(R.id.btn_add_checklist)
        val btnCamera = findViewById<ImageView>(R.id.btn_camera_menu)
        val rowDate = findViewById<View>(R.id.row_date)
        val rowCategory = findViewById<View>(R.id.row_category)
        val btnCancel = findViewById<TextView>(R.id.btn_pill_cancel)

        txtDateValue = findViewById(R.id.txt_date_value)
        txtCategoryValue = findViewById(R.id.txt_category_value)
        imgCategoryIcon = findViewById(R.id.img_category_icon)
        btnStar = findViewById(R.id.btn_toggle_star)
        btnSave = findViewById(R.id.btn_pill_save)

        updateDateUi()
        updateCategoryUi()
        updateStarUi()
        updateSaveButtonState()

        editTitle.requestFocus()
        editTitle.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateSaveButtonState()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnStar.setOnClickListener {
            isStarred = !isStarred
            updateStarUi()
        }

        btnAddChecklist.setOnClickListener {
            addSubItemRow(focusNew = true)
        }

        btnCamera.setOnClickListener { anchor ->
            showCameraPopup(anchor)
        }

        rowDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
                    updateDateUi()
                },
                selectedDate.year,
                selectedDate.monthValue - 1,
                selectedDate.dayOfMonth
            ).show()
        }

        rowCategory.setOnClickListener {
            val i = Intent(this, CategorySelectActivity::class.java).apply {
                putExtra(CategorySelectActivity.EXTRA_CURRENT_CATEGORY, selectedCategory)
            }
            categoryLauncher.launch(i)
        }

        btnSave.setOnClickListener { submitMemo() }
        btnCancel.setOnClickListener { finish() }

        editTitle.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitMemo()
                true
            } else {
                false
            }
        }
    }

    private fun addSubItemRow(focusNew: Boolean = false) {
        val draft = DraftSubItem()
        draftSubItems.add(draft)
        renderSubItems(focusId = if (focusNew) draft.id else null)
    }

    private fun renderSubItems(focusId: String? = null) {
        containerSubItems.removeAllViews()
        val inflater = LayoutInflater.from(this)

        draftSubItems.forEach { item ->
            val row = inflater.inflate(R.layout.item_sub_checklist, containerSubItems, false)
            val imgCheck = row.findViewById<ImageView>(R.id.img_sub_check)
            val editSub = row.findViewById<EditText>(R.id.edit_sub_text)
            val btnRemove = row.findViewById<ImageView>(R.id.btn_sub_remove)

            fun applyCheckUi() {
                imgCheck.setImageResource(
                    if (item.isDone) R.drawable.ic_sub_checked else R.drawable.ic_sub_unchecked
                )
                editSub.setTextColor(Color.parseColor(if (item.isDone) "#A0A3A9" else "#111111"))
            }

            editSub.setText(item.text)
            applyCheckUi()

            imgCheck.setOnClickListener {
                item.isDone = !item.isDone
                applyCheckUi()
            }

            editSub.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    item.text = s?.toString() ?: ""
                    updateSaveButtonState()
                }
                override fun afterTextChanged(s: Editable?) {}
            })

            editSub.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_DONE) {
                    addSubItemRow(focusNew = true)
                    true
                } else {
                    false
                }
            }

            btnRemove.setOnClickListener {
                draftSubItems.removeAll { it.id == item.id }
                renderSubItems()
                updateSaveButtonState()
            }

            containerSubItems.addView(row)
            if (focusId == item.id) {
                editSub.requestFocus()
            }
        }
    }

    private fun showCameraPopup(anchor: View) {
        val popupView = LayoutInflater.from(this).inflate(R.layout.popup_camera_menu, null)
        val popup = PopupWindow(
            popupView,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            elevation = 16f
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
        }

        popupView.findViewById<View>(R.id.menu_take_photo).setOnClickListener {
            popup.dismiss()
            takePhotoLauncher.launch(null)
        }

        popupView.findViewById<View>(R.id.menu_pick_image).setOnClickListener {
            popup.dismiss()
            pickImageLauncher.launch("image/*")
        }

        popup.showAsDropDown(anchor, -280, 12)
    }

    private fun saveBitmapToInternal(bitmap: Bitmap): String? {
        return try {
            val dir = File(filesDir, "memo_photos").apply { mkdirs() }
            val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            Toast.makeText(this, "사진 저장에 실패했습니다.", Toast.LENGTH_SHORT).show()
            null
        }
    }

    private fun copyUriToInternal(uri: Uri): String? {
        return try {
            val dir = File(filesDir, "memo_photos").apply { mkdirs() }
            val file = File(dir, "img_${System.currentTimeMillis()}.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            file.absolutePath
        } catch (e: Exception) {
            Toast.makeText(this, "이미지를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
            null
        }
    }

    private fun renderPhotos() {
        containerPhotos.removeAllViews()
        containerPhotos.visibility = if (draftPhotoPaths.isEmpty()) View.GONE else View.VISIBLE
        val inflater = LayoutInflater.from(this)

        draftPhotoPaths.forEach { path ->
            val thumb = inflater.inflate(R.layout.item_photo_thumb, containerPhotos, false)
            val img = thumb.findViewById<ImageView>(R.id.img_thumb_preview)
            val btnRemove = thumb.findViewById<TextView>(R.id.btn_thumb_remove)

            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = BitmapFactory.decodeFile(path, opts)
            if (bmp != null) {
                img.setImageBitmap(bmp)
            }

            btnRemove.setOnClickListener {
                draftPhotoPaths.remove(path)
                renderPhotos()
                updateSaveButtonState()
            }
            containerPhotos.addView(thumb)
        }
    }

    private fun submitMemo() {
        val validSubs = draftSubItems
            .map { SubItem(id = it.id, text = it.text.trim(), isDone = it.isDone) }
            .filter { it.text.isNotEmpty() }

        val titleText = editTitle.text.toString().trim()
            .ifEmpty { validSubs.firstOrNull()?.text ?: if (draftPhotoPaths.isNotEmpty()) "사진 메모" else "" }

        if (titleText.isEmpty()) {
            Toast.makeText(this, "제목을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        val dateIso = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val saved = repo.addMemo(
            content = titleText,
            category = selectedCategory,
            dateIso = dateIso,
            isStarred = isStarred,
            subItems = validSubs,
            photoPaths = draftPhotoPaths.toList()
        )
        MemoWidgetProvider.refreshAllWidgets(this)

        val token = repo.getNotionToken()
        val dbId = repo.getNotionDatabaseId()
        if (token.isNotBlank() && dbId.isNotBlank()) {
            bgScope.launch {
                val result = NotionClient.createMemoPage(token, dbId, saved)
                result.onSuccess { pageId ->
                    repo.markSynced(saved.id, pageId)
                    MemoWidgetProvider.refreshAllWidgets(applicationContext)
                }
            }
        }

        Toast.makeText(this, "저장되었습니다.", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun updateDateUi() {
        val today = LocalDate.now()
        val formatted = selectedDate.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일"))
        txtDateValue.text = if (selectedDate == today) "오늘 ($formatted)" else formatted
    }

    private fun updateCategoryUi() {
        txtCategoryValue.text = selectedCategory
        val colorHex = categoryColorFor(selectedCategory)
        imgCategoryIcon.setColorFilter(Color.parseColor(colorHex))
    }

    private fun updateStarUi() {
        btnStar.setImageResource(
            if (isStarred) R.drawable.ic_star_filled else R.drawable.ic_star_outline
        )
    }

    private fun updateSaveButtonState() {
        val hasContent = editTitle.text.toString().isNotBlank() ||
            draftSubItems.any { it.text.isNotBlank() } ||
            draftPhotoPaths.isNotEmpty()
        btnSave.isEnabled = hasContent
        btnSave.setTextColor(Color.parseColor(if (hasContent) "#111111" else "#B0B3B8"))
    }

    companion object {
        const val EXTRA_INITIAL_CATEGORY = "extra_initial_category"

        fun categoryColorFor(name: String): String {
            return when (name) {
                "할 일" -> "#7FB3FF"
                "아이디어" -> "#9D7BFF"
                "미분류" -> "#5CC49A"
                else -> {
                    val palette = listOf("#7FB3FF", "#9D7BFF", "#5CC49A", "#FF9E66", "#F0719B")
                    palette[kotlin.math.abs(name.hashCode()) % palette.size]
                }
            }
        }
    }
}
