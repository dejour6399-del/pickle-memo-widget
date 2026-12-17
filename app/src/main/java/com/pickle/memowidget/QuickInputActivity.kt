package com.pickle.memowidget

import com.pickle.memowidget.ui.DarkUi

import android.app.TimePickerDialog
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
import android.widget.CalendarView
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.model.SubItem
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class QuickInputActivity : AppCompatActivity() {

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var repo: MemoRepository

    private var editingMemo: MemoItem? = null
    private var selectedDate: LocalDate? = LocalDate.now()
    private var selectedTimeText: String = ""
    private var selectedRepeatRule: String = "반복 안 함"
    private var selectedCategory: String = "할 일"
    private var isStarred: Boolean = false
    private var isCalendarExpanded: Boolean = false

    private data class DraftSubItem(
        val id: String = UUID.randomUUID().toString(),
        var text: String = "",
        var isDone: Boolean = false
    )

    private val draftSubItems = mutableListOf<DraftSubItem>()
    private val draftPhotoPaths = mutableListOf<String>()

    private lateinit var txtScreenTitle: TextView
    private lateinit var editTitle: EditText
    private lateinit var containerSubItems: LinearLayout
    private lateinit var containerPhotos: LinearLayout
    private lateinit var txtDateValue: TextView
    private lateinit var btnClearDate: TextView
    private lateinit var panelInlineCalendar: View
    private lateinit var calendarView: CalendarView
    private lateinit var rowTime: View
    private lateinit var dividerTime: View
    private lateinit var btnClearTime: View
    private lateinit var txtTimeValue: TextView
    private var timeRowVisible: Boolean = false
    private lateinit var txtRepeatValue: TextView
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
            saveBitmapToInternal(bitmap)?.let {
                draftPhotoPaths.add(it)
                renderPhotos()
                updateSaveButtonState()
            }
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            copyUriToInternal(uri)?.let {
                draftPhotoPaths.add(it)
                renderPhotos()
                updateSaveButtonState()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_input)
        DarkUi.applyActivityTheme(this)

        repo = MemoRepository(this)

        txtScreenTitle = findViewById(R.id.txt_quick_screen_title)
        editTitle = findViewById(R.id.edit_memo_title)
        containerSubItems = findViewById(R.id.container_subitems)
        containerPhotos = findViewById(R.id.container_photos)
        txtDateValue = findViewById(R.id.txt_date_value)
        btnClearDate = findViewById(R.id.btn_clear_date)
        panelInlineCalendar = findViewById(R.id.panel_inline_calendar)
        calendarView = findViewById(R.id.inline_calendar_view)
        rowTime = findViewById(R.id.row_time)
        dividerTime = findViewById(R.id.divider_time)
        btnClearTime = findViewById(R.id.btn_clear_time)
        txtTimeValue = findViewById(R.id.txt_time_value)
        txtRepeatValue = findViewById(R.id.txt_repeat_value)
        txtCategoryValue = findViewById(R.id.txt_category_value)
        imgCategoryIcon = findViewById(R.id.img_category_icon)
        btnStar = findViewById(R.id.btn_toggle_star)
        btnSave = findViewById(R.id.btn_pill_save)

        val editId = intent.getStringExtra(EXTRA_EDIT_MEMO_ID)
        if (!editId.isNullOrBlank()) {
            editingMemo = repo.getMemoById(editId)
        }

        val existing = editingMemo
        if (existing != null) {
            txtScreenTitle.text = "메모 편집"
            editTitle.setText(existing.content)
            selectedCategory = existing.category
            isStarred = existing.isStarred
            selectedDate = if (existing.dateIso.isNotBlank()) {
                try { LocalDate.parse(existing.dateIso) } catch (e: Exception) { LocalDate.now() }
            } else null
            selectedTimeText = existing.timeText
            selectedRepeatRule = existing.repeatRule
            val vault = com.pickle.memowidget.data.AccountVault(this)
            val pin = com.pickle.memowidget.data.AccountVault.sessionPin
            existing.subItems.forEach {
                val decoded = if (existing.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY && pin != null) {
                    vault.decryptText(it.text, pin)
                } else it.text
                draftSubItems.add(DraftSubItem(it.id, decoded, it.isDone))
            }
            draftPhotoPaths.addAll(existing.photoPaths)
        } else {
            selectedCategory = intent.getStringExtra(EXTRA_INITIAL_CATEGORY)
                ?.takeIf { it.isNotBlank() }
                ?: repo.getLastSelectedCategory()
        }

        renderSubItems()
        renderPhotos()
        updateDateUi()
        updateTimeUi()
        updateRepeatUi()
        updateCategoryUi()
        updateStarUi()
        updateSaveButtonState()

        // 라이트 배경 위에서도 보이도록 흰색 벡터 아이콘을 잉크색으로 틴트한다.
        listOf(
            R.id.btn_add_checklist, R.id.btn_camera_menu, R.id.img_quick_calendar,
            R.id.btn_chip_time, R.id.img_quick_time, R.id.img_quick_repeat
        ).forEach { id ->
            findViewById<ImageView>(id)?.setColorFilter(DarkUi.ink)
        }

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

        findViewById<ImageView>(R.id.btn_add_checklist).setOnClickListener {
            addSubItemRow(focusNew = true)
        }

        findViewById<ImageView>(R.id.btn_camera_menu).setOnClickListener {
            pickImageLauncher.launch("*/*")
        }

        findViewById<View>(R.id.row_date).setOnClickListener {
            isCalendarExpanded = !isCalendarExpanded
            if (isCalendarExpanded && selectedDate == null) {
                selectedDate = LocalDate.now()
                updateDateUi()
            }
            panelInlineCalendar.visibility = if (isCalendarExpanded) View.VISIBLE else View.GONE
            syncCalendarSelection()
        }

        btnClearDate.setOnClickListener {
            selectedDate = null
            isCalendarExpanded = false
            panelInlineCalendar.visibility = View.GONE
            updateDateUi()
        }

        calendarView.setOnDateChangeListener { _, year, month, dayOfMonth ->
            selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
            updateDateUi()
        }

        findViewById<TextView>(R.id.chip_date_tomorrow).setOnClickListener {
            selectedDate = LocalDate.now().plusDays(1)
            syncCalendarSelection()
            updateDateUi()
        }
        findViewById<TextView>(R.id.chip_date_3days).setOnClickListener {
            selectedDate = LocalDate.now().plusDays(3)
            syncCalendarSelection()
            updateDateUi()
        }
        findViewById<TextView>(R.id.chip_date_1week).setOnClickListener {
            selectedDate = LocalDate.now().plusWeeks(1)
            syncCalendarSelection()
            updateDateUi()
        }
        findViewById<TextView>(R.id.chip_date_1month).setOnClickListener {
            selectedDate = LocalDate.now().plusMonths(1)
            syncCalendarSelection()
            updateDateUi()
        }

        val openTimePicker = {
            TimePickerDialog(this, { _, hourOfDay, minute ->
                val amPm = if (hourOfDay < 12) "오전" else "오후"
                val h12 = if (hourOfDay % 12 == 0) 12 else hourOfDay % 12
                selectedTimeText = String.format("%s %d:%02d", amPm, h12, minute)
                timeRowVisible = true
                updateTimeUi()
            }, 9, 0, false).show()
        }

        findViewById<View>(R.id.btn_chip_time).setOnClickListener {
            timeRowVisible = true
            updateTimeUi()
            openTimePicker()
        }

        rowTime.setOnClickListener { openTimePicker() }

        btnClearTime.setOnClickListener {
            selectedTimeText = ""
            timeRowVisible = false
            updateTimeUi()
        }

        findViewById<View>(R.id.row_repeat).setOnClickListener {
            val rules = arrayOf("반복 안 함", "매일", "매주", "매월")
            val idx = rules.indexOf(selectedRepeatRule).coerceAtLeast(0)
            DarkUi.showChoice(this, "반복", rules, idx) { which ->
                selectedRepeatRule = rules[which]
                updateRepeatUi()
            }
        }

        findViewById<View>(R.id.row_category).setOnClickListener {
            val i = Intent(this, CategorySelectActivity::class.java).apply {
                putExtra(CategorySelectActivity.EXTRA_CURRENT_CATEGORY, selectedCategory)
            }
            categoryLauncher.launch(i)
        }

        btnSave.setOnClickListener { submitMemo() }
        findViewById<TextView>(R.id.btn_pill_cancel).setOnClickListener { finish() }

        editTitle.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitMemo()
                true
            } else {
                false
            }
        }
    }

    private fun syncCalendarSelection() {
        val d = selectedDate ?: return
        val millis = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        calendarView.date = millis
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
                editSub.setTextColor((if (item.isDone) com.pickle.memowidget.ui.DarkUi.ink3 else com.pickle.memowidget.ui.DarkUi.ink))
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
            if (focusId == item.id) editSub.requestFocus()
        }
    }

    private fun showCameraPopup(anchor: View) {
        val popupView = LayoutInflater.from(this).inflate(R.layout.popup_camera_menu, null)
        val _d = resources.displayMetrics.density
        popupView.background = DarkUi.card(_d)
        popupView.findViewById<View>(R.id.menu_take_photo)?.background = DarkUi.button(_d, false)
        popupView.findViewById<View>(R.id.menu_pick_image)?.background = DarkUi.button(_d, false)
        popupView.findViewById<ImageView>(R.id.img_menu_camera)?.setColorFilter(DarkUi.ink)
        popupView.findViewById<ImageView>(R.id.img_menu_gallery)?.setColorFilter(DarkUi.ink)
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
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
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
                FileOutputStream(file).use { output -> input.copyTo(output) }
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
            BitmapFactory.decodeFile(path, opts)?.let { img.setImageBitmap(it) }
            btnRemove.setOnClickListener {
                draftPhotoPaths.remove(path)
                renderPhotos()
                updateSaveButtonState()
            }
            containerPhotos.addView(thumb)
        }
    }

    private fun submitMemo() {
        val vault = com.pickle.memowidget.data.AccountVault(this)
        val validSubs = draftSubItems
            .map { SubItem(id = it.id, text = it.text.trim(), isDone = it.isDone) }
            .filter { it.text.isNotEmpty() }
            .map { sub ->
                if (selectedCategory == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) {
                    sub.copy(text = vault.encryptText(sub.text))
                } else sub
            }

        val titleText = editTitle.text.toString().trim()
            .ifEmpty { validSubs.firstOrNull()?.text ?: if (draftPhotoPaths.isNotEmpty()) "사진 메모" else "" }

        if (titleText.isEmpty()) {
            Toast.makeText(this, "제목을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        val dateIso = selectedDate?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: ""
        val existing = editingMemo
        val saved = if (existing != null) {
            repo.updateMemo(
                existing.copy(
                    content = titleText,
                    dateIso = dateIso,
                    timeText = selectedTimeText,
                    repeatRule = selectedRepeatRule,
                    category = selectedCategory,
                    isStarred = isStarred,
                    subItems = validSubs,
                    photoPaths = draftPhotoPaths.toList()
                )
            )
        } else {
            repo.addMemo(
                content = titleText,
                category = selectedCategory,
                dateIso = dateIso,
                timeText = selectedTimeText,
                repeatRule = selectedRepeatRule,
                isStarred = isStarred,
                subItems = validSubs,
                photoPaths = draftPhotoPaths.toList()
            )
        }

        MemoWidgetProvider.refreshAllWidgets(this)

        if (NotionClient.ENABLED &&
            existing == null &&
            saved.category != com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY &&
            saved.category != com.pickle.memowidget.data.MemoRepository.GEM_WORK_CATEGORY
        ) {
            val token = repo.getNotionToken()
            val dbId = repo.getNotionDatabaseId()
            if (token.isNotBlank() && dbId.isNotBlank()) {
                bgScope.launch {
                    NotionClient.createMemoPage(token, dbId, saved).onSuccess { pageId ->
                        repo.markSynced(saved.id, pageId)
                        MemoWidgetProvider.refreshAllWidgets(applicationContext)
                    }
                }
            }
        }

        Toast.makeText(this, "저장되었습니다.", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun updateDateUi() {
        val d = selectedDate
        if (d == null) {
            txtDateValue.text = "날짜"
            txtDateValue.setTextColor(com.pickle.memowidget.ui.DarkUi.muted)
            btnClearDate.visibility = View.GONE
        } else {
            val today = LocalDate.now()
            val formatted = d.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일"))
            txtDateValue.text = if (d == today) "오늘 ($formatted)" else formatted
            txtDateValue.setTextColor(com.pickle.memowidget.ui.DarkUi.ink)
            btnClearDate.visibility = View.VISIBLE
        }
    }

    private fun updateTimeUi() {
        val show = timeRowVisible || selectedTimeText.isNotBlank()
        rowTime.visibility = if (show) View.VISIBLE else View.GONE
        dividerTime.visibility = if (show) View.VISIBLE else View.GONE
        if (selectedTimeText.isBlank()) {
            txtTimeValue.text = "시간"
            txtTimeValue.setTextColor(com.pickle.memowidget.ui.DarkUi.muted)
        } else {
            txtTimeValue.text = selectedTimeText
            txtTimeValue.setTextColor(com.pickle.memowidget.ui.DarkUi.ink)
        }
    }

    private fun updateRepeatUi() {
        txtRepeatValue.text = selectedRepeatRule
        txtRepeatValue.setTextColor(
            if (selectedRepeatRule == "반복 안 함") com.pickle.memowidget.ui.DarkUi.muted else com.pickle.memowidget.ui.DarkUi.ink
        )
    }

    private fun updateCategoryUi() {
        val profile = repo.getCategoryProfile(selectedCategory)
        txtCategoryValue.text = profile.name
        DarkUi.bindCategoryIcon(imgCategoryIcon, profile.iconKey, profile.colorHex)
    }

    private fun updateStarUi() {
        btnStar.setImageResource(
            if (isStarred) R.drawable.ic_star_filled else R.drawable.ic_star_outline
        )
        // 선택: 골드 채움, 미선택: 중간 회색 외곽선(흰색은 라이트 배경에서 안 보임)
        btnStar.setColorFilter(if (isStarred) STAR_GOLD else DarkUi.muted)
    }

    private fun updateSaveButtonState() {
        val hasContent = editTitle.text.toString().isNotBlank() ||
            draftSubItems.any { it.text.isNotBlank() } ||
            draftPhotoPaths.isNotEmpty()
        btnSave.isEnabled = hasContent
        btnSave.setTextColor(if (hasContent) com.pickle.memowidget.ui.DarkUi.accent else com.pickle.memowidget.ui.DarkUi.ink3)
    }

    companion object {
        const val EXTRA_INITIAL_CATEGORY = "extra_initial_category"
        const val EXTRA_EDIT_MEMO_ID = "extra_edit_memo_id"
        private val STAR_GOLD = Color.parseColor("#FFB800")
    }
}
