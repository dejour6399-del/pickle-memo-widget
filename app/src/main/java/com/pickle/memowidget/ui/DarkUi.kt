package com.pickle.memowidget.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.R
import com.pickle.memowidget.model.CategoryProfile

/**
 * 단일 다크 디자인(순수 블랙 배경 + 다크 그레이 둥근 카드 + 흰 글씨).
 * 테마 전환이 없으므로 색은 상수 하나뿐이다.
 */
object DarkUi {

    // 폰 설정(라이트/다크)에 따라 바뀜. init 에서 채운다.
    var bg = Color.BLACK; private set
    var card = Color.parseColor("#1C1C1E"); private set
    var cardHi = Color.parseColor("#2C2C2E"); private set
    var divider = Color.parseColor("#3A3A3C"); private set
    var ink = Color.WHITE; private set
    var muted = Color.parseColor("#A1A1A6"); private set
    var ink3 = Color.parseColor("#6E6E73"); private set
    var isLight = false; private set

    fun init(context: Context) {
        val c = context.applicationContext.resources
        fun col(id: Int) = c.getColor(id, null)
        bg = col(R.color.app_bg); card = col(R.color.app_card); cardHi = col(R.color.app_card_hi)
        divider = col(R.color.app_divider); ink = col(R.color.app_ink); muted = col(R.color.app_muted); ink3 = col(R.color.app_ink3)
        isLight = true // 폰 설정과 상관없이 항상 라이트
    }
    val accent = Color.parseColor("#3E91FF")

    fun card(density: Float, radiusDp: Float = 20f, color: Int = card): Drawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * density
            setColor(color)
        }

    fun circle(color: Int = cardHi): Drawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun pastelCircle(color: Int, density: Float): Drawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.argb(48, Color.red(color), Color.green(color), Color.blue(color)))
        setStroke((1.2f * density).toInt().coerceAtLeast(1), Color.argb(85, Color.red(color), Color.green(color), Color.blue(color)))
    }

    fun bindGifRawIcon(iv: ImageView, rawRes: Int, colorHex: String) {
        val density = iv.resources.displayMetrics.density
        val color = runCatching { Color.parseColor(colorHex) }.getOrDefault(accent)
        iv.clearColorFilter()
        iv.background = pastelCircle(color, density)
        val p = (6 * density).toInt()
        iv.setPadding(p, p, p, p)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = ImageDecoder.createSource(iv.resources, rawRes)
                val drawable = ImageDecoder.decodeDrawable(src)
                iv.setImageDrawable(drawable)
                if (drawable is AnimatedImageDrawable) { drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; drawable.start() }
            }.onFailure {
                iv.resources.openRawResource(rawRes).use { ins ->
                    iv.setImageBitmap(BitmapFactory.decodeStream(ins))
                }
            }
        } else {
            iv.resources.openRawResource(rawRes).use { ins ->
                iv.setImageBitmap(BitmapFactory.decodeStream(ins))
            }
        }
    }

    /** 카테고리 편집 그리드용 (48708.jpg): 비선택=회색 투명 외곽선, 선택=파스텔 채운 원 + 흰색 아이콘. */
    fun bindGifOutlineIcon(iv: ImageView, rawRes: Int, colorHex: String, selected: Boolean) {
        val density = iv.resources.displayMetrics.density
        val color = runCatching { Color.parseColor(colorHex) }.getOrDefault(accent)
        if (selected) {
            iv.background = circle(color)
            iv.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
        } else {
            iv.background = null
            iv.setColorFilter(muted, android.graphics.PorterDuff.Mode.SRC_IN)
        }
        val p = (9 * density).toInt()
        iv.setPadding(p, p, p, p)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = ImageDecoder.createSource(iv.resources, rawRes)
                val drawable = ImageDecoder.decodeDrawable(src)
                iv.setImageDrawable(drawable)
                if (selected && drawable is AnimatedImageDrawable) { drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; drawable.start() }
            }.onFailure {
                iv.resources.openRawResource(rawRes).use { ins ->
                    iv.setImageBitmap(BitmapFactory.decodeStream(ins))
                }
            }
        } else {
            iv.resources.openRawResource(rawRes).use { ins ->
                iv.setImageBitmap(BitmapFactory.decodeStream(ins))
            }
        }
    }

    /** 카테고리 아이콘: 파스텔 원형 배경 안에 GIF 또는 라인 아이콘. */
    fun bindCategoryIcon(iv: ImageView, iconKey: String, colorHex: String) {
        val rawRes = CategoryProfile.gifRawResFor(iconKey)
        if (rawRes != null) {
            bindGifRawIcon(iv, rawRes, colorHex)
            return
        }
        val density = iv.resources.displayMetrics.density
        iv.setImageResource(CategoryProfile.iconResFor(iconKey))
        val color = runCatching { Color.parseColor(colorHex) }.getOrDefault(accent)
        if (iconKey.startsWith("num")) {
            iv.setColorFilter(color); iv.background = null; iv.setPadding(0, 0, 0, 0); return
        }
        iv.setColorFilter(ink)
        iv.background = pastelCircle(color, density)
        val p = (6 * density).toInt()
        iv.setPadding(p, p, p, p)
    }

    fun chip(density: Float, selected: Boolean = false): Drawable =
        card(density, 16f, if (selected) accent else cardHi)

    fun button(density: Float, primary: Boolean = false): Drawable =
        card(density, 22f, if (primary) accent else cardHi)

    fun styleInput(et: EditText, density: Float): EditText {
        et.background = card(density, 14f, cardHi)
        et.setTextColor(ink)
        et.setHintTextColor(ink3)
        val ph = (16 * density).toInt()
        val pv = (13 * density).toInt()
        et.setPadding(ph, pv, ph, pv)
        return et
    }

    /** 모든 화면 공통: 상태바·배경을 검정으로, 아이콘 버튼은 흰색으로. */
    fun applyActivityTheme(activity: AppCompatActivity) {
        init(activity)
        activity.window.statusBarColor = bg
        activity.window.navigationBarColor = bg
        activity.window.decorView.setBackgroundColor(bg)
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        content.getChildAt(0)?.setBackgroundColor(bg)
        val iconButtonIds = setOf(
            R.id.btn_dash_search, R.id.btn_dash_more, R.id.btn_list_back, R.id.btn_list_more,
            R.id.btn_list_search, R.id.btn_detail_back, R.id.btn_search_back, R.id.btn_trash_back,
            R.id.btn_category_back
        )
        fun walk(v: View) {
            if (v is ImageView && v.id in iconButtonIds) {
                v.background = null
                v.setColorFilter(ink)
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(content)
    }

    fun showMenu(
        context: Context,
        anchor: View,
        title: String,
        items: List<Pair<String, () -> Unit>>
    ) {
        val density = context.resources.displayMetrics.density
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (8 * density).toInt()
            setPadding(0, p, 0, p)
            background = card(density, 18f, cardHi)
            contentDescription = title
        }
        val popup = PopupWindow(
            container,
            (240 * density).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = 8f * density
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        items.forEach { (label, onClick) ->
            container.addView(TextView(context).apply {
                text = label
                textSize = 13.5f
                setTextColor(ink)
                setPadding((20 * density).toInt(), (13 * density).toInt(), (20 * density).toInt(), (13 * density).toInt())
                setOnClickListener {
                    popup.dismiss()
                    onClick()
                }
            })
        }
        popup.showAsDropDown(anchor, (-200 * density).toInt(), (4 * density).toInt())
    }

    fun showModal(
        context: Context,
        title: String,
        subtitle: String? = null,
        bodyView: View? = null,
        confirmText: String = "확인",
        cancelText: String = "취소",
        cancelable: Boolean = true,
        onCancel: (() -> Unit)? = null,
        onConfirm: (AlertDialog) -> Unit
    ): AlertDialog {
        val density = context.resources.displayMetrics.density
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (22 * density).toInt()
            setPadding(p, p, p, (12 * density).toInt())
            background = card(density, 24f, card)
        }
        root.addView(TextView(context).apply {
            text = title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ink)
        })
        if (!subtitle.isNullOrBlank()) {
            root.addView(TextView(context).apply {
                text = subtitle
                textSize = 13f
                setTextColor(muted)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * density).toInt() }
            })
        }
        if (bodyView != null) {
            root.addView(bodyView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * density).toInt() })
        }
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * density).toInt() }
        }
        lateinit var dialog: AlertDialog
        fun textButton(label: String, color: Int, onClick: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(color)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, (48 * density).toInt(), 1f)
            setOnClickListener { onClick() }
        }
        btnRow.addView(textButton(cancelText, muted) {
            dialog.dismiss()
            onCancel?.invoke()
        })
        btnRow.addView(textButton(confirmText, accent) { onConfirm(dialog) })
        root.addView(btnRow)

        dialog = AlertDialog.Builder(context)
            .setView(root)
            .setCancelable(cancelable)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        return dialog
    }

    fun showConfirm(
        context: Context,
        title: String,
        message: String,
        confirmText: String = "확인",
        onConfirm: () -> Unit
    ): AlertDialog = showModal(
        context = context,
        title = title,
        subtitle = message,
        confirmText = confirmText,
        onConfirm = { dlg ->
            dlg.dismiss()
            onConfirm()
        }
    )

    fun showChoice(
        context: Context,
        title: String,
        options: Array<String>,
        selectedIndex: Int = -1,
        onSelect: (Int) -> Unit
    ): AlertDialog {
        val density = context.resources.displayMetrics.density
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (8 * density).toInt()
            setPadding(0, (20 * density).toInt(), 0, p)
            background = card(density, 24f, card)
        }
        lateinit var dialog: AlertDialog
        root.addView(TextView(context).apply {
            text = title
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ink)
            setPadding((22 * density).toInt(), 0, (22 * density).toInt(), (10 * density).toInt())
        })
        options.forEachIndexed { idx, label ->
            val isSel = idx == selectedIndex
            root.addView(TextView(context).apply {
                text = label
                textSize = 14f
                setTextColor(if (isSel) accent else ink)
                setTypeface(null, if (isSel) Typeface.BOLD else Typeface.NORMAL)
                setPadding((22 * density).toInt(), (13 * density).toInt(), (22 * density).toInt(), (13 * density).toInt())
                setOnClickListener {
                    dialog.dismiss()
                    onSelect(idx)
                }
            })
        }
        dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        return dialog
    }
}
