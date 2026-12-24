package com.pickle.memowidget.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.util.Patterns
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.pickle.memowidget.data.AccountVault
import com.pickle.memowidget.model.MemoItem

object LinkHelper {

    private val LINK_COLOR = Color.parseColor("#2563EB")
    private val KNOWN_HOST_HINT = Regex(
        """(?i)(^https?://|^www\.|naver\.me/|blog\.naver\.com|m\.blog\.naver\.com|map\.naver\.com|place\.map\.naver\.com|instagram\.com|instagr\.am|youtube\.com|youtu\.be|tistory\.com|kakao\.com|brunch\.co\.kr|google\.com|maps\.app\.goo\.gl|notion\.so|notion\.site|github\.com)"""
    )

    fun extractUrls(text: String): List<Pair<IntRange, String>> {
        if (text.isBlank()) return emptyList()
        val matcher = Patterns.WEB_URL.matcher(text)
        val result = mutableListOf<Pair<IntRange, String>>()
        while (matcher.find()) {
            val start = matcher.start()
            val end = matcher.end()
            val raw = text.substring(start, end).trimEnd('.', ',', ')', ']', '>', '!', '?')
            val trimmedEnd = start + raw.length
            if (raw.length < 4 || !raw.any { it.isLetter() }) continue
            val hasScheme = raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)
            if (!hasScheme && !KNOWN_HOST_HINT.containsMatchIn(raw) && !raw.contains("/")) continue
            val normalized = if (hasScheme) raw else "https://$raw"
            result.add((start until trimmedEnd) to normalized)
        }
        return result
    }

    fun extractFirstUrl(memo: MemoItem): String? {
        if (memo.category == AccountVault.ACCOUNT_CATEGORY) return null
        extractUrls(memo.content).firstOrNull()?.second?.let { return it }
        for (sub in memo.subItems) {
            extractUrls(sub.text).firstOrNull()?.second?.let { return it }
        }
        return null
    }

    fun openUrl(context: Context, rawUrl: String) {
        val url = if (rawUrl.startsWith("http://", ignoreCase = true) || rawUrl.startsWith("https://", ignoreCase = true)) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "링크를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 텍스트 안의 URL을 파란 밑줄 링크로 표시하고,
     * 링크 위를 탭하면 즉시 브라우저/앱으로 열고 일반 글자를 탭하면 onNonLinkClick을 실행한다.
     */
    fun bindLinkifiedText(
        tv: TextView,
        rawText: String,
        onNonLinkClick: (() -> Unit)? = null
    ) {
        val urls = extractUrls(rawText)
        if (urls.isEmpty()) {
            tv.text = rawText
            tv.setOnTouchListener(null)
            if (onNonLinkClick != null) {
                tv.setOnClickListener { onNonLinkClick() }
            }
            return
        }

        val span = SpannableString(rawText)
        urls.forEach { (range, url) ->
            span.setSpan(
                object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        openUrl(widget.context, url)
                    }

                    override fun updateDrawState(ds: TextPaint) {
                        super.updateDrawState(ds)
                        ds.color = LINK_COLOR
                        ds.isUnderlineText = true
                    }
                },
                range.first,
                range.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        tv.text = span
        tv.setOnClickListener(null)
        tv.setOnTouchListener { v, event ->
            val textView = v as TextView
            if (event.action == MotionEvent.ACTION_UP) {
                val layout = textView.layout
                if (layout != null) {
                    val x = (event.x - textView.totalPaddingLeft + textView.scrollX).toInt()
                    val y = (event.y - textView.totalPaddingTop + textView.scrollY).toInt()
                    val line = layout.getLineForVertical(y)
                    val offset = layout.getOffsetForHorizontal(line, x.toFloat())
                    val spanned = textView.text as? Spanned
                    val hit = spanned?.getSpans(offset, offset, ClickableSpan::class.java)?.firstOrNull()
                    if (hit != null) {
                        hit.onClick(textView)
                        return@setOnTouchListener true
                    }
                }
                onNonLinkClick?.invoke()
                return@setOnTouchListener true
            }
            event.action == MotionEvent.ACTION_DOWN
        }
    }
}
