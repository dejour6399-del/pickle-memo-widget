package com.pickle.memowidget

import com.pickle.memowidget.ui.DarkUi

import android.Manifest
import android.app.AlertDialog
import android.app.Dialog
import android.content.ContentValues
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewGroup
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.AttachmentFiles
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.model.CategoryProfile
import com.pickle.memowidget.model.MemoItem
import com.pickle.memowidget.ui.AttachmentActions
import com.pickle.memowidget.widget.MemoWidgetProvider
import java.io.File

class MemoDetailActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository
    private var memoId: String = ""
    private var currentMemo: MemoItem? = null

    private lateinit var vault: com.pickle.memowidget.data.AccountVault
    private lateinit var btnStar: ImageView
    private lateinit var txtTitle: TextView
    private lateinit var containerSubItems: LinearLayout
    private lateinit var containerPhotos: LinearLayout
    private lateinit var containerFiles: LinearLayout
    private lateinit var rowSchedule: View
    private lateinit var txtSchedule: TextView
    private lateinit var imgCategoryIcon: ImageView
    private lateinit var txtCategoryName: TextView
    private lateinit var txtCreatedDate: TextView
    private lateinit var txtDoneLabel: TextView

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
        setContentView(R.layout.activity_memo_detail)
        DarkUi.applyActivityTheme(this)
        repo = MemoRepository(this)
        vault = com.pickle.memowidget.data.AccountVault(this)
        memoId = intent.getStringExtra(EXTRA_MEMO_ID).orEmpty()

        btnStar = findViewById(R.id.btn_detail_star)
        txtTitle = findViewById(R.id.txt_detail_title)
        containerSubItems = findViewById(R.id.container_detail_subitems)
        containerPhotos = findViewById(R.id.container_detail_photos)
        containerFiles = findViewById(R.id.container_detail_files)
        rowSchedule = findViewById(R.id.row_detail_schedule)
        txtSchedule = findViewById(R.id.txt_detail_schedule)
        imgCategoryIcon = findViewById(R.id.img_detail_cat_icon)
        txtCategoryName = findViewById(R.id.txt_detail_cat_name)
        txtCreatedDate = findViewById(R.id.txt_detail_created)
        txtDoneLabel = findViewById(R.id.txt_detail_done_label)

        // 라이트 배경 위에서도 보이도록 흰색 벡터 아이콘을 잉크색으로 틴트한다.
        listOf(
            R.id.img_detail_done, R.id.img_detail_edit, R.id.img_detail_share,
            R.id.img_detail_delete, R.id.img_detail_calendar
        ).forEach { id ->
            findViewById<ImageView>(id)?.setColorFilter(DarkUi.ink)
        }

        findViewById<View>(R.id.btn_detail_back).setOnClickListener { finish() }

        // 제목 텍스트를 그냥 누르면 편집 화면(✓ 체크리스트·📷 카메라)으로 바로 들어간다.
        txtTitle.setOnClickListener { openEditor() }
        // 제목 아래 빈 칸을 눌러도 같은 편집 화면으로 — 체크리스트 줄은 각자 토글을 그대로 쓴다.
        findViewById<View>(R.id.card_detail_body)?.setOnClickListener { openEditor() }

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

        findViewById<View>(R.id.btn_detail_edit).setOnClickListener { openEditor() }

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
            DarkUi.showConfirm(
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
            // 제목은 보여도 되고, 하위 내용(비밀번호 등)은 PIN 전까지 숨긴다.
            txtTitle.setText(m.content)
            containerSubItems.removeAllViews()
            containerSubItems.visibility = View.GONE
            com.pickle.memowidget.ui.promptAccountUnlock(this, cancelable = false, onCancel = { finish() }) {
                bindMemo()
            }
        } else {
            bindMemo()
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

    private fun openEditor() {
        val m = currentMemo ?: return
        // 계정(잠금) 메모는 PIN 해제 뒤에만 편집한다 — 잠긴 채 열면 하위 항목이 암호문째 저장될 수 있다.
        if (m.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY &&
            !com.pickle.memowidget.data.AccountVault.isSessionUnlocked
        ) {
            com.pickle.memowidget.ui.promptAccountUnlock(this, cancelable = false, onCancel = { finish() }) {
                openEditor()
            }
            return
        }
        startActivity(Intent(this, QuickInputActivity::class.java).apply {
            putExtra(QuickInputActivity.EXTRA_EDIT_MEMO_ID, m.id)
        })
    }

    private fun bindMemo() {
        val m = currentMemo ?: return
        btnStar.setImageResource(if (m.isStarred) R.drawable.ic_star_filled else R.drawable.ic_star_outline)
        // 선택: 골드 채움, 미선택: 중간 회색 외곽선(흰색은 라이트 배경에서 안 보임)
        btnStar.setColorFilter(if (m.isStarred) STAR_GOLD else DarkUi.muted)
        if (m.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) {
            if (txtTitle.text.toString() != m.content) txtTitle.setText(m.content)
            txtTitle.setOnTouchListener(null)
            txtTitle.setOnClickListener { openEditor() }
        } else {
            com.pickle.memowidget.ui.LinkHelper.bindLinkifiedText(txtTitle, m.content) { openEditor() }
        }
        txtTitle.paintFlags = if (m.isDone) {
            txtTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            txtTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        txtTitle.setTextColor((if (m.isDone) com.pickle.memowidget.ui.DarkUi.ink3 else com.pickle.memowidget.ui.DarkUi.ink))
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
                txt.setTextColor((if (sub.isDone) com.pickle.memowidget.ui.DarkUi.ink3 else com.pickle.memowidget.ui.DarkUi.ink))
                val toggleSub = {
                    val updatedSubs = m.subItems.toMutableList()
                    updatedSubs[idx] = sub.copy(isDone = !sub.isDone)
                    currentMemo = repo.updateMemo(m.copy(subItems = updatedSubs))
                    MemoWidgetProvider.refreshAllWidgets(this)
                    bindMemo()
                }
                row.setOnClickListener { toggleSub() }
                if (m.category == com.pickle.memowidget.data.AccountVault.ACCOUNT_CATEGORY) {
                    txt.text = displaySub
                    txt.setOnTouchListener(null)
                } else {
                    com.pickle.memowidget.ui.LinkHelper.bindLinkifiedText(txt, displaySub) { toggleSub() }
                }
                containerSubItems.addView(row)
            }
        }

        containerPhotos.removeAllViews()
        containerFiles.removeAllViews()
        val validPhotos = m.photoPaths.filter { File(it).exists() }
        val imageAttachments = mutableListOf<Pair<String, Bitmap>>()
        val fileAttachments = mutableListOf<String>()
        validPhotos.forEach { path ->
            val bmp = decodeOrientedBitmap(path, 360)
            if (bmp != null) imageAttachments.add(path to bmp) else fileAttachments.add(path)
        }
        if (imageAttachments.isEmpty()) {
            containerPhotos.visibility = View.GONE
        } else {
            containerPhotos.visibility = View.VISIBLE
            imageAttachments.forEach { (path, bmp) ->
                val iv = ImageView(this).apply {
                    val size = (88 * resources.displayMetrics.density).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        marginEnd = (8 * resources.displayMetrics.density).toInt()
                    }
                    isClickable = true
                    isFocusable = true
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(bmp)
                    setOnClickListener { showPhotoZoomDialog(path) }
                }
                containerPhotos.addView(iv)
            }
        }

        // 이미지가 아닌 파일: 📎 + 파일명 카드. 탭하면 열기 / 다운로드 저장 시트.
        if (fileAttachments.isEmpty()) {
            containerFiles.visibility = View.GONE
        } else {
            containerFiles.visibility = View.VISIBLE
            val inflater = LayoutInflater.from(this)
            fileAttachments.forEach { path ->
                val row = inflater.inflate(R.layout.item_file_row, containerFiles, false)
                val icon = row.findViewById<ImageView>(R.id.img_file_row_icon)
                val nameView = row.findViewById<TextView>(R.id.txt_file_row_name)
                icon.setColorFilter(DarkUi.ink)
                nameView.text = AttachmentFiles.displayName(path)
                row.setOnClickListener { openAttachmentSheet(path) }
                containerFiles.addView(row)
            }
        }

        // 반복 설정은 이번 버전에서 숨김 (저장된 값은 그대로 둔다)
        val schedParts = listOf(m.timeText).filter { it.isNotBlank() }
        if (schedParts.isEmpty()) {
            rowSchedule.visibility = View.GONE
        } else {
            rowSchedule.visibility = View.VISIBLE
            txtSchedule.text = schedParts.joinToString(" · ")
        }

        val profile = repo.getCategoryProfile(m.category)
        DarkUi.bindCategoryIcon(imgCategoryIcon, profile.iconKey, profile.colorHex)
        txtCategoryName.text = m.category

        val createdRaw = m.createdAtIso.take(10)
        val createdPretty = if (createdRaw.length == 10 && createdRaw[4] == '-') {
            "${createdRaw.substring(2, 4)}. ${createdRaw.substring(5, 7)}. ${createdRaw.substring(8, 10)}."
        } else {
            createdRaw
        }
        if (createdPretty.isNotBlank()) {
            txtCreatedDate.text = "만든 날짜: $createdPretty"
            txtCreatedDate.visibility = View.VISIBLE
        } else {
            txtCreatedDate.visibility = View.GONE
        }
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

    companion object {
        const val EXTRA_MEMO_ID = "extra_memo_id"
        private val STAR_GOLD = Color.parseColor("#FFB800")
    }
}
