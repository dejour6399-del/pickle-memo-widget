package com.pickle.memowidget

import com.pickle.memowidget.ui.DarkUi

import android.Manifest
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.Window
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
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
import com.pickle.memowidget.data.AttachmentFiles
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.ui.AttachmentActions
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
    private lateinit var badgeVoiceStatus: LinearLayout
    private lateinit var viewVoiceDot: View
    private lateinit var txtVoiceBadge: TextView
    private lateinit var txtVoiceTimer: TextView
    private lateinit var btnVoiceRecPause: ImageView
    private lateinit var btnVoiceStop: ImageView

    private enum class VoiceState { IDLE, RECORDING, PAUSED }
    private var voiceState: VoiceState = VoiceState.IDLE
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceElapsedSec: Int = 0
    private var voiceBaseText: String = ""
    private var voiceCommittedChunk: String = ""
    private var voiceIsRestarting: Boolean = false
    private val voiceHandler = Handler(Looper.getMainLooper())
    private val voiceTimerRunnable = object : Runnable {
        override fun run() {
            if (voiceState == VoiceState.RECORDING) {
                voiceElapsedSec += 1
                updateVoiceTimerText()
                voiceHandler.postDelayed(this, 1000L)
            }
        }
    }
    private val voiceBlinkAnim by lazy {
        AlphaAnimation(1.0f, 0.25f).apply {
            duration = 550L
            repeatMode = Animation.REVERSE
            repeatCount = Animation.INFINITE
        }
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginVoiceListening()
        } else {
            Toast.makeText(this, "음성 녹음을 위해 마이크 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
        }
    }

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

    private var pendingCameraPhotoPath: String? = null

    private val takePhotoLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val path = pendingCameraPhotoPath
        pendingCameraPhotoPath = null
        if (success && !path.isNullOrBlank()) {
            val f = File(path)
            if (f.exists() && f.length() > 0L) {
                draftPhotoPaths.add(path)
                renderPhotos()
                updateSaveButtonState()
            } else {
                f.delete()
            }
        } else if (!path.isNullOrBlank()) {
            File(path).delete()
        }
    }

    private fun launchHighResCamera() {
        try {
            val dir = File(filesDir, "memo_photos").apply { mkdirs() }
            val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
            pendingCameraPhotoPath = file.absolutePath
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            takePhotoLauncher.launch(uri)
        } catch (_: Exception) {
            pendingCameraPhotoPath = null
            Toast.makeText(this, "카메라를 실행하지 못했습니다.", Toast.LENGTH_SHORT).show()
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

    // 파일 타일: 이미지가 아닌 파일은 원래 파일명 그대로 files/memo_files/ 에 복사한다.
    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            copyPickedFileToInternal(uri)?.let {
                draftPhotoPaths.add(it)
                renderPhotos()
                updateSaveButtonState()
            }
        }
    }

    private var pendingDownloadPath: String? = null
    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val path = pendingDownloadPath
        pendingDownloadPath = null
        if (path != null) {
            if (granted) {
                AttachmentActions.tryDownload(this, path)
            } else {
                Toast.makeText(this, "다운로드 폴더에 저장하려면 저장 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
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
        badgeVoiceStatus = findViewById(R.id.badge_voice_status)
        viewVoiceDot = findViewById(R.id.view_voice_dot)
        txtVoiceBadge = findViewById(R.id.txt_voice_badge)
        txtVoiceTimer = findViewById(R.id.txt_voice_timer)
        btnVoiceRecPause = findViewById(R.id.btn_voice_rec_pause)
        btnVoiceStop = findViewById(R.id.btn_voice_stop)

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
            showAttachBottomSheet()
        }

        btnVoiceRecPause.setOnClickListener {
            when (voiceState) {
                VoiceState.IDLE -> startOrResumeVoiceRecording(resetTimer = true)
                VoiceState.RECORDING -> pauseVoiceRecording()
                VoiceState.PAUSED -> startOrResumeVoiceRecording(resetTimer = false)
            }
        }

        btnVoiceStop.setOnClickListener {
            if (voiceState != VoiceState.IDLE) {
                stopVoiceRecording()
            }
        }

        updateVoiceUi()
        handleLaunchMode(intent)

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchMode(intent)
    }

    override fun onDestroy() {
        releaseVoiceRecognizer()
        super.onDestroy()
    }

    private fun handleLaunchMode(targetIntent: Intent?) {
        val mode = targetIntent?.getStringExtra(EXTRA_LAUNCH_MODE) ?: return
        targetIntent.removeExtra(EXTRA_LAUNCH_MODE)
        when (mode) {
            LAUNCH_MODE_PHOTO -> editTitle.post {
                if (!isFinishing && !isDestroyed) showAttachBottomSheet()
            }
            LAUNCH_MODE_VOICE -> editTitle.post {
                if (!isFinishing && !isDestroyed) startOrResumeVoiceRecording(resetTimer = true)
            }
            else -> editTitle.requestFocus()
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
            launchHighResCamera()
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

    /** '파일' 타일에서 고른 항목: 사진이면 기존 방식대로, 일반 파일은 원래 이름을 살려 memo_files/ 에 저장. */
    private fun copyPickedFileToInternal(uri: Uri): String? {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        val rawName = AttachmentFiles.queryDisplayName(this, uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')
        val safeName = AttachmentFiles.sanitizeName(rawName)
        val ext = safeName.substringAfterLast('.', "").lowercase()
        val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
        if (mime.startsWith("image/") || (mime.isBlank() && ext in imageExtensions)) {
            return copyUriToInternal(uri)
        }
        return try {
            val dir = AttachmentFiles.filesDir(this)
            val file = AttachmentFiles.uniqueFile(dir, safeName)
            val input = contentResolver.openInputStream(uri)
            if (input == null) {
                Toast.makeText(this, "파일을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                return null
            }
            input.use { src ->
                FileOutputStream(file).use { output -> src.copyTo(output) }
            }
            file.absolutePath
        } catch (e: Exception) {
            Toast.makeText(this, "파일을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
            null
        }
    }

    private fun openAttachmentSheet(path: String) {
        AttachmentActions.showSheet(this, path) { target -> requestAttachmentDownload(target) }
    }

    private fun requestAttachmentDownload(path: String) {
        if (!AttachmentActions.tryDownload(this, path)) {
            pendingDownloadPath = path
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun showAttachBottomSheet() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_attach_menu, null)
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            window?.setGravity(Gravity.BOTTOM)
        }
        view.findViewById<View>(R.id.btn_attach_close).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.tile_attach_photo).setOnClickListener {
            dialog.dismiss()
            pickImageLauncher.launch("image/*")
        }
        view.findViewById<View>(R.id.tile_attach_camera).setOnClickListener {
            dialog.dismiss()
            launchHighResCamera()
        }
        view.findViewById<View>(R.id.tile_attach_file).setOnClickListener {
            dialog.dismiss()
            pickFileLauncher.launch("*/*")
        }
        dialog.show()
    }

    private fun showPhotoZoomDialog(path: String) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_photo_zoom, null)
        val img = view.findViewById<ImageView>(R.id.img_zoom_preview)
        val bitmap = decodeOrientedBitmap(path, 2048)
        if (bitmap == null) {
            Toast.makeText(this, "이미지를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        img.setImageBitmap(bitmap)
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
            setContentView(view)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        view.findViewById<View>(R.id.btn_zoom_download).setOnClickListener {
            savePhotoToGallery(path)
        }
        view.findViewById<View>(R.id.btn_zoom_close).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.zoom_backdrop).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun savePhotoToGallery(path: String) {
        try {
            val srcFile = File(path)
            if (!srcFile.exists()) {
                Toast.makeText(this, "저장할 이미지 파일을 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
                return
            }
            val fileName = "pickle_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PickleMemo")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                Toast.makeText(this, "갤러리 저장에 실패했습니다.", Toast.LENGTH_SHORT).show()
                return
            }
            contentResolver.openOutputStream(uri)?.use { out ->
                srcFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            }
            Toast.makeText(this, "갤러리에 저장되었습니다.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "갤러리 저장에 실패했습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun decodeOrientedBitmap(path: String, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeFile(path, opts) ?: return null
            val orient = runCatching {
                ExifInterface(path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val deg = when (orient) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg == 0f) raw else {
                val m = Matrix().apply { postRotate(deg) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                    if (it != raw) raw.recycle()
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun startOrResumeVoiceRecording(resetTimer: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "이 기기에서 음성 인식을 사용할 수 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (resetTimer) {
            voiceElapsedSec = 0
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        beginVoiceListening()
    }

    private fun beginVoiceListening() {
        voiceBaseText = editTitle.text.toString().trim()
        voiceCommittedChunk = ""
        voiceState = VoiceState.RECORDING
        updateVoiceUi()
        voiceHandler.removeCallbacks(voiceTimerRunnable)
        voiceHandler.postDelayed(voiceTimerRunnable, 1000L)
        restartSpeechRecognizerInternal()
    }

    private fun restartSpeechRecognizerInternal() {
        if (voiceState != VoiceState.RECORDING || isFinishing || isDestroyed) return
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(createVoiceListener())
            }
        }
        val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            voiceIsRestarting = false
            speechRecognizer?.startListening(recIntent)
        } catch (_: Exception) {
            Toast.makeText(this, "음성 인식을 시작하지 못했습니다.", Toast.LENGTH_SHORT).show()
            pauseVoiceRecording()
        }
    }

    private fun createVoiceListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            if (voiceState != VoiceState.RECORDING) return
            val shouldRetry = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
            if (shouldRetry && !voiceIsRestarting) {
                voiceIsRestarting = true
                voiceHandler.postDelayed({ restartSpeechRecognizerInternal() }, 250L)
            } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                Toast.makeText(this@QuickInputActivity, "마이크 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
                pauseVoiceRecording()
            }
        }

        override fun onResults(results: Bundle?) {
            if (voiceState != VoiceState.RECORDING) return
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                voiceCommittedChunk = if (voiceCommittedChunk.isEmpty()) text else "$voiceCommittedChunk $text"
                applyVoiceTextToTitle("")
            }
            if (voiceState == VoiceState.RECORDING && !voiceIsRestarting) {
                voiceIsRestarting = true
                voiceHandler.postDelayed({ restartSpeechRecognizerInternal() }, 200L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (voiceState != VoiceState.RECORDING) return
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                applyVoiceTextToTitle(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun applyVoiceTextToTitle(partial: String) {
        val merged = listOf(voiceBaseText, voiceCommittedChunk, partial)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        editTitle.setText(merged)
        editTitle.setSelection(editTitle.text.length)
        updateSaveButtonState()
    }

    private fun pauseVoiceRecording() {
        voiceState = VoiceState.PAUSED
        voiceHandler.removeCallbacks(voiceTimerRunnable)
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        updateVoiceUi()
    }

    private fun stopVoiceRecording() {
        voiceState = VoiceState.IDLE
        voiceElapsedSec = 0
        releaseVoiceRecognizer()
        updateVoiceUi()
    }

    private fun releaseVoiceRecognizer() {
        voiceHandler.removeCallbacks(voiceTimerRunnable)
        viewVoiceDot.clearAnimation()
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun updateVoiceTimerText() {
        val mins = voiceElapsedSec / 60
        val secs = voiceElapsedSec % 60
        txtVoiceTimer.text = String.format("%02d:%02d", mins, secs)
    }

    private fun updateVoiceUi() {
        when (voiceState) {
            VoiceState.IDLE -> {
                badgeVoiceStatus.visibility = View.GONE
                viewVoiceDot.clearAnimation()
                btnVoiceRecPause.setImageResource(R.drawable.ic_voice_rec)
                btnVoiceRecPause.clearColorFilter()
                btnVoiceStop.alpha = 0.35f
                btnVoiceStop.isEnabled = false
                updateVoiceTimerText()
            }
            VoiceState.RECORDING -> {
                badgeVoiceStatus.visibility = View.VISIBLE
                viewVoiceDot.setBackgroundResource(R.drawable.bg_dot_live)
                viewVoiceDot.startAnimation(voiceBlinkAnim)
                txtVoiceBadge.text = "LIVE"
                txtVoiceBadge.setBackgroundResource(R.drawable.bg_badge_live)
                txtVoiceBadge.setTextColor(Color.parseColor("#E02E3F"))
                btnVoiceRecPause.setImageResource(R.drawable.ic_voice_pause)
                btnVoiceRecPause.setColorFilter(DarkUi.ink)
                btnVoiceStop.alpha = 1.0f
                btnVoiceStop.isEnabled = true
                updateVoiceTimerText()
            }
            VoiceState.PAUSED -> {
                badgeVoiceStatus.visibility = View.VISIBLE
                viewVoiceDot.clearAnimation()
                viewVoiceDot.setBackgroundResource(R.drawable.bg_dot_stop)
                txtVoiceBadge.text = "STOP"
                txtVoiceBadge.setBackgroundResource(R.drawable.bg_badge_stop)
                txtVoiceBadge.setTextColor(Color.parseColor("#2563EB"))
                btnVoiceRecPause.setImageResource(R.drawable.ic_voice_rec)
                btnVoiceRecPause.clearColorFilter()
                btnVoiceStop.alpha = 1.0f
                btnVoiceStop.isEnabled = true
                updateVoiceTimerText()
            }
        }
    }

    private fun renderPhotos() {
        containerPhotos.removeAllViews()
        val vis = if (draftPhotoPaths.isEmpty()) View.GONE else View.VISIBLE
        findViewById<View>(R.id.scroll_photos)?.visibility = vis
        containerPhotos.visibility = vis
        val inflater = LayoutInflater.from(this)
        draftPhotoPaths.forEach { path ->
            val bmp = decodeOrientedBitmap(path, 320)
            if (bmp != null) {
                val thumb = inflater.inflate(R.layout.item_photo_thumb, containerPhotos, false)
                val img = thumb.findViewById<ImageView>(R.id.img_thumb_preview)
                val btnRemove = thumb.findViewById<TextView>(R.id.btn_thumb_remove)
                img.setImageBitmap(bmp)
                img.setOnClickListener { showPhotoZoomDialog(path) }
                btnRemove.setOnClickListener {
                    draftPhotoPaths.remove(path)
                    renderPhotos()
                    updateSaveButtonState()
                }
                containerPhotos.addView(thumb)
            } else {
                // 이미지가 아닌 파일: 📎 + 파일명 칩. 탭하면 열기 / 다운로드 저장 시트.
                val chip = inflater.inflate(R.layout.item_file_chip, containerPhotos, false)
                val icon = chip.findViewById<ImageView>(R.id.img_file_chip_icon)
                val nameView = chip.findViewById<TextView>(R.id.txt_file_chip_name)
                val btnRemove = chip.findViewById<TextView>(R.id.btn_file_chip_remove)
                icon.setColorFilter(DarkUi.ink)
                nameView.text = AttachmentFiles.displayName(path)
                chip.setOnClickListener { openAttachmentSheet(path) }
                btnRemove.setOnClickListener {
                    draftPhotoPaths.remove(path)
                    renderPhotos()
                    updateSaveButtonState()
                }
                containerPhotos.addView(chip)
            }
        }
    }

    private fun submitMemo() {
        if (voiceState != VoiceState.IDLE) {
            stopVoiceRecording()
        }
        val vault = com.pickle.memowidget.data.AccountVault(this)
        val validSubs = draftSubItems
            .map { SubItem(id = it.id, text = it.text.trim(), isDone = it.isDone) }
            .filter { it.text.isNotEmpty() }
            .map { sub ->
                if (selectedCategory == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) {
                    sub.copy(text = vault.encryptText(sub.text))
                } else sub
            }

        val attachmentFallbackTitle = when {
            draftPhotoPaths.isEmpty() -> ""
            draftPhotoPaths.any { AttachmentFiles.isImageFile(it) } -> "사진 메모"
            else -> "파일 메모"
        }
        val titleText = editTitle.text.toString().trim()
            .ifEmpty { validSubs.firstOrNull()?.text ?: attachmentFallbackTitle }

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
        const val EXTRA_LAUNCH_MODE = "extra_launch_mode"
        const val LAUNCH_MODE_CHECK = "check"
        const val LAUNCH_MODE_PHOTO = "photo"
        const val LAUNCH_MODE_VOICE = "voice"
        private val STAR_GOLD = Color.parseColor("#FFB800")
    }
}
