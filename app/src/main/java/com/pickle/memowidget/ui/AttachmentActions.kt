package com.pickle.memowidget.ui

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.app.Dialog
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.pickle.memowidget.R
import com.pickle.memowidget.data.AttachmentFiles
import java.io.File
import java.io.FileOutputStream

/**
 * 첨부 파일(이미지 아님) 탭 동작: 열기(ACTION_VIEW · FileProvider) / 다운로드 저장(Download/PickleMemo).
 */
object AttachmentActions {

    /** 파일을 눌렀을 때 나오는 열기·다운로드 저장 시트. */
    fun showSheet(
        activity: AppCompatActivity,
        path: String,
        onDownload: (String) -> Unit = { downloadFile(activity, it) }
    ) {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(activity, "파일을 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_file_actions, null)
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            window?.setGravity(Gravity.BOTTOM)
        }
        view.findViewById<TextView>(R.id.txt_file_action_name)?.text = AttachmentFiles.displayName(path)
        view.findViewById<ImageView>(R.id.img_file_action_icon)?.setColorFilter(DarkUi.ink)
        view.findViewById<ImageView>(R.id.img_file_action_open)?.setColorFilter(DarkUi.ink)
        view.findViewById<ImageView>(R.id.img_file_action_download)?.setColorFilter(DarkUi.ink)
        view.findViewById<View>(R.id.btn_file_action_close).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.tile_file_open).setOnClickListener {
            dialog.dismiss()
            openFile(activity, path)
        }
        view.findViewById<View>(R.id.tile_file_download).setOnClickListener {
            dialog.dismiss()
            onDownload(path)
        }
        dialog.show()
    }

    /** ACTION_VIEW로 다른 앱에서 연다. FileProvider URI + 읽기 권한 부여. */
    fun openFile(activity: AppCompatActivity, path: String) {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(activity, "파일을 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            val mime = AttachmentFiles.mimeTypeFor(path)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(viewIntent, "파일 열기").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, "이 파일을 열 수 있는 앱이 없습니다. 다운로드로 저장해 보세요.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(activity, "파일을 열지 못했습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Download/PickleMemo 폴더에 저장한다.
     * Android 10+는 MediaStore.Downloads(권한 불필요), 8~9는 저장 권한이 필요해 false를 돌려준다.
     */
    fun tryDownload(activity: AppCompatActivity, path: String): Boolean {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(activity, "파일을 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
            return true
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            activity.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        performDownload(activity, file)
        return true
    }

    /** 권한이 이미 있거나 필요 없을 때 바로 저장. */
    fun downloadFile(activity: AppCompatActivity, path: String) {
        if (!tryDownload(activity, path)) {
            Toast.makeText(activity, "다운로드 폴더에 저장하려면 저장 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun performDownload(activity: AppCompatActivity, src: File) {
        val fileName = AttachmentFiles.downloadName(src.absolutePath)
        val mime = AttachmentFiles.mimeTypeFor(src.absolutePath)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = activity.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PickleMemo")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri == null) {
                    Toast.makeText(activity, "다운로드 저장에 실패했습니다.", Toast.LENGTH_SHORT).show()
                    return
                }
                try {
                    val out = resolver.openOutputStream(uri)
                    if (out == null) {
                        runCatching { resolver.delete(uri, null, null) }
                        Toast.makeText(activity, "다운로드 저장에 실패했습니다.", Toast.LENGTH_SHORT).show()
                        return
                    }
                    out.use { o -> src.inputStream().use { input -> input.copyTo(o) } }
                } catch (_: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw Exception("write failed")
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "PickleMemo"
                ).apply { mkdirs() }
                val dest = AttachmentFiles.uniqueFile(dir, fileName)
                src.inputStream().use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
            }
            Toast.makeText(activity, "다운로드 완료: $fileName", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(activity, "다운로드 저장에 실패했습니다.", Toast.LENGTH_SHORT).show()
        }
    }
}
