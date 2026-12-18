package com.pickle.memowidget.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File

/**
 * 첨부 파일(이미지가 아닌 파일) 저장·표시 이름·MIME 도우미.
 * - 사진: files/memo_photos/img_<ts>.jpg (v1.0.9 방식 그대로)
 * - 일반 파일: files/memo_files/<원래 파일명> — 원본 이름을 보존하고, 같은 이름이 있으면 " (1)" 을 붙인다.
 */
object AttachmentFiles {
    const val PHOTO_DIR = "memo_photos"
    const val FILE_DIR = "memo_files"

    // 이전 버전이 파일명을 버리고 붙였던 사본 이름 (img_1729…jpg / cam_1729…jpg)
    private val LEGACY_COPY_NAME = Regex("^(img|cam)_\\d+\\.(jpg|jpeg|png)$", RegexOption.IGNORE_CASE)

    private val EXTRA_MIME = mapOf(
        "hwp" to "application/x-hwp",
        "hwpx" to "application/hwp+zip",
        "md" to "text/markdown",
        "csv" to "text/csv",
        "json" to "application/json",
        "txt" to "text/plain",
        "log" to "text/plain",
        "zip" to "application/zip",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    )

    fun filesDir(context: Context): File = File(context.filesDir, FILE_DIR).apply { mkdirs() }

    /** v1.0.9 이전에 이름을 잃고 저장된 사본인지. */
    fun isLegacyCopyName(name: String): Boolean = LEGACY_COPY_NAME.matches(name)

    /** 화면에 보여줄 파일명. 이름을 잃은 예전 첨부는 "첨부 파일"로 표시한다. */
    fun displayName(path: String): String {
        val name = File(path).name
        if (name.isBlank()) return "첨부 파일"
        return if (isLegacyCopyName(name)) "첨부 파일" else name
    }

    /** 경로 구분자·제어문자를 없애 앱 내부 폴더 밖으로 벗어나지 못하게 다듬는다. */
    fun sanitizeName(raw: String?): String {
        val stripped = (raw ?: "")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\p{Cntrl}]"), "")
            .trim()
            .trim('.')
        val cleaned = stripped.replace(Regex("[:*?\"<>|]"), "_")
        if (cleaned.isBlank()) return "첨부파일"
        if (cleaned.length <= 100) return cleaned
        val dot = cleaned.lastIndexOf('.')
        val ext = if (dot > 0 && cleaned.length - dot <= 12) cleaned.substring(dot) else ""
        val baseMax = (100 - ext.length).coerceAtLeast(1)
        return cleaned.substring(0, baseMax).trimEnd() + ext
    }

    /** 같은 이름이 있으면 "이름 (1).pdf"처럼 번호를 붙여 겹치지 않게 한다. */
    fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($idx)$ext")
            idx++
        }
        return candidate
    }

    /** ContentResolver URI에서 원래 파일명(OpenableColumns.DISPLAY_NAME)을 가져온다. */
    fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) c.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    /** 파일 내용 앞부분으로 PDF 여부만 확인한다(이름을 잃은 예전 첨부용). */
    private fun sniffMime(file: File): String {
        return try {
            val head = ByteArray(8)
            val read = file.inputStream().use { it.read(head) }
            if (read >= 5 && head[0] == '%'.code.toByte() && head[1] == 'P'.code.toByte() &&
                head[2] == 'D'.code.toByte() && head[3] == 'F'.code.toByte()
            ) {
                "application/pdf"
            } else {
                "application/octet-stream"
            }
        } catch (_: Exception) {
            "application/octet-stream"
        }
    }

    /** 확장자·알려진 형식·(이름을 잃은 예전 첨부는) 내용으로 MIME 형식을 정한다. */
    fun mimeTypeFor(path: String): String {
        val file = File(path)
        if (isLegacyCopyName(file.name)) return sniffMime(file)
        val ext = file.extension.lowercase()
        if (ext.isBlank()) return "application/octet-stream"
        EXTRA_MIME[ext]?.let { return it }
        val mapped = try {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } catch (_: Exception) {
            null
        }
        return if (mapped.isNullOrBlank()) "application/octet-stream" else mapped
    }

    /** 다운로드 폴더에 저장할 이름. 이름을 잃은 예전 첨부는 내용에 맞춰 이름을 붙여 준다. */
    fun downloadName(path: String): String {
        val file = File(path)
        val name = file.name
        if (!isLegacyCopyName(name)) return name
        val mime = sniffMime(file)
        val ext = if (mime == "application/pdf") ".pdf" else ""
        val stem = name.substringBeforeLast('.').substringAfter('_', name.substringBeforeLast('.'))
        return "첨부파일_$stem$ext"
    }

    /** 실제로 그림으로 열리는 파일인지(썸네일 크기만 읽어 확인). */
    fun isImageFile(path: String): Boolean {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }
}
