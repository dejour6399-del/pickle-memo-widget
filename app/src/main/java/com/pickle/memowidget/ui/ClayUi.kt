package com.pickle.memowidget.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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

object ClayUi {

    fun mode(context: Context): String =
        context.getSharedPreferences("pickle_theme_prefs", Context.MODE_PRIVATE)
            .getString("theme", "clay") ?: "clay"

    // Exact CSS tokens synced 100% with docs/index.html
    fun screenBgHex(mode: String): String = when (mode) {
        "sorbet" -> "#FCEAD9"
        "classic" -> "#F2F2F4"
        else -> "#F7F0E7"
    }

    fun surface1Hex(mode: String): String = when (mode) {
        "sorbet" -> "#FFF6E9"
        "classic" -> "#FFFFFF"
        else -> "#FCF7F0"
    }

    fun surface2Hex(mode: String): String = when (mode) {
        "sorbet" -> "#FDE9D2"
        "classic" -> "#F3F4F6"
        else -> "#F4EBE0"
    }

    fun inkHex(mode: String): String = when (mode) {
        "sorbet" -> "#5A3320"
        "classic" -> "#111111"
        else -> "#4A342A"
    }

    fun mutedHex(mode: String): String = when (mode) {
        "sorbet" -> "#8C583E"
        "classic" -> "#6B7280"
        else -> "#7D6256"
    }

    fun ink3Hex(mode: String): String = when (mode) {
        "sorbet" -> "#B57F61"
        "classic" -> "#9CA3AF"
        else -> "#A68D80"
    }

    fun accentHex(mode: String): String = when (mode) {
        "sorbet" -> "#F48C56"
        "classic" -> "#3B7BF6"
        else -> "#DC9496"
    }

    fun accentStrongHex(mode: String): String = when (mode) {
        "sorbet" -> "#E46F3B"
        "classic" -> "#2563EB"
        else -> "#C9767A"
    }

    fun accentSoftHex(mode: String): String = when (mode) {
        "sorbet" -> "#FFE4CC"
        "classic" -> "#EBF2FF"
        else -> "#F7E1E0"
    }

    fun chipBgHex(mode: String): String = when (mode) {
        "sorbet" -> "#FDE5CC"
        "classic" -> "#ECEFF4"
        else -> "#F3E8DC"
    }

    fun screenBackgroundDrawable(mode: String): Drawable = if (mode == "sorbet") {
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#FCEAD9"), Color.parseColor("#FAD4B4"))
        )
    } else {
        ColorDrawable(Color.parseColor(screenBgHex(mode)))
    }

    fun pillowCard(density: Float, mode: String, radiusDp: Float = 26f): Drawable {
        val r = (if (mode == "classic") 20f else radiusDp) * density
        val lip = (3 * density).toInt().coerceAtLeast(2)
        val strokeW = (1.5f * density).toInt().coerceAtLeast(1)

        val (shadowCol, topCol, botCol, rimCol) = when (mode) {
            "sorbet" -> intArrayOf(
                Color.parseColor("#E6B993"),
                Color.parseColor("#FFFDF8"),
                Color.parseColor("#FDE9D2"),
                Color.parseColor("#FFFAF0")
            )
            "classic" -> intArrayOf(
                Color.parseColor("#DCE0E6"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F8F9FB"),
                Color.parseColor("#E5E7EB")
            )
            else -> intArrayOf(
                Color.parseColor("#DFD1C2"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F4EBE0"),
                Color.parseColor("#FFFFFF")
            )
        }

        val bottomLayer = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(shadowCol)
        }
        val topLayer = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topCol, botCol)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setStroke(strokeW, rimCol)
        }
        return LayerDrawable(arrayOf(bottomLayer, topLayer)).apply {
            setLayerInset(0, 0, lip, 0, 0)
            setLayerInset(1, 0, 0, 0, lip)
        }
    }

    /**
     * Single-layer rounded pill for bottom bars (no lip, no hard shadow):
     * 28dp corners, soft surface fill and a subtle 1.2dp border per theme.
     */
    fun cleanPill(density: Float, mode: String): Drawable {
        val r = 28f * density
        val strokeW = (1.2f * density).toInt().coerceAtLeast(1)
        val (fillCol, strokeCol) = when (mode) {
            "sorbet" -> "#FFF6E9" to "#F2C9A4"
            "classic" -> "#FFFFFF" to "#E5E7EB"
            else -> "#FCF7F0" to "#E5D6C7"
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(Color.parseColor(fillCol))
            setStroke(strokeW, Color.parseColor(strokeCol))
        }
    }

    fun clayCircle(density: Float, mode: String): Drawable {
        val lip = (2 * density).toInt().coerceAtLeast(1)
        val strokeW = (1.5f * density).toInt().coerceAtLeast(1)
        val (shadowCol, topCol, botCol, rimCol) = when (mode) {
            "sorbet" -> intArrayOf(
                Color.parseColor("#E6B993"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#FDE9D2"),
                Color.parseColor("#FFFFFF")
            )
            "classic" -> intArrayOf(
                Color.parseColor("#DCE0E6"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F3F4F6"),
                Color.parseColor("#E5E7EB")
            )
            else -> intArrayOf(
                Color.parseColor("#DFD1C2"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F4EBE0"),
                Color.parseColor("#FFFFFF")
            )
        }
        val b = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(shadowCol)
        }
        val t = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topCol, botCol)
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(strokeW, rimCol)
        }
        return LayerDrawable(arrayOf(b, t)).apply {
            setLayerInset(0, 0, lip, 0, 0)
            setLayerInset(1, 0, 0, 0, lip)
        }
    }

    fun clayChip(density: Float, mode: String, selected: Boolean = false): Drawable {
        val r = 20f * density
        val strokeW = (1.2f * density).toInt().coerceAtLeast(1)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            if (selected) {
                setColor(Color.parseColor(accentStrongHex(mode)))
                setStroke(strokeW, Color.parseColor(accentHex(mode)))
            } else {
                setColor(Color.parseColor(chipBgHex(mode)))
                setStroke(strokeW, Color.parseColor(if (mode == "classic") "#D9DDE3" else "#FFFFFF"))
            }
        }
    }

    fun clayPillButton(density: Float, mode: String, primary: Boolean = false): Drawable {
        val r = 22f * density
        val lip = (2.5f * density).toInt().coerceAtLeast(2)
        val strokeW = (1.2f * density).toInt().coerceAtLeast(1)
        val (shadowCol, topCol, botCol, rimCol) = if (primary) {
            when (mode) {
                "sorbet" -> intArrayOf(
                    Color.parseColor("#C7592B"),
                    Color.parseColor("#FFA26B"),
                    Color.parseColor("#EB7342"),
                    Color.parseColor("#FFB98F")
                )
                "classic" -> intArrayOf(
                    Color.parseColor("#255BC2"),
                    Color.parseColor("#5490FF"),
                    Color.parseColor("#3B7BF6"),
                    Color.parseColor("#78A8FF")
                )
                else -> intArrayOf(
                    Color.parseColor("#B5696C"),
                    Color.parseColor("#E8A8A8"),
                    Color.parseColor("#D48487"),
                    Color.parseColor("#F1BEBF")
                )
            }
        } else {
            when (mode) {
                "sorbet" -> intArrayOf(
                    Color.parseColor("#E6B993"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#FDE9D2"),
                    Color.parseColor("#FFFFFF")
                )
                "classic" -> intArrayOf(
                    Color.parseColor("#D9DDE3"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#F3F4F6"),
                    Color.parseColor("#E5E7EB")
                )
                else -> intArrayOf(
                    Color.parseColor("#DFD1C2"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#F4EBE0"),
                    Color.parseColor("#FFFFFF")
                )
            }
        }
        val b = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(shadowCol)
        }
        val t = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topCol, botCol)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setStroke(strokeW, rimCol)
        }
        return LayerDrawable(arrayOf(b, t)).apply {
            setLayerInset(0, 0, lip, 0, 0)
            setLayerInset(1, 0, 0, 0, lip)
        }
    }

    fun styleInput(et: EditText, density: Float, mode: String): EditText {
        val fill = surface2Hex(mode)
        val stroke = when (mode) {
            "sorbet" -> "#EBC5A1"
            "classic" -> "#D9DDE3"
            else -> "#E2D4C5"
        }
        et.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * density
            setColor(Color.parseColor(fill))
            setStroke((1.5f * density).toInt().coerceAtLeast(1), Color.parseColor(stroke))
        }
        et.setTextColor(Color.parseColor(inkHex(mode)))
        et.setHintTextColor(Color.parseColor(ink3Hex(mode)))
        val ph = (16 * density).toInt()
        val pv = (13 * density).toInt()
        et.setPadding(ph, pv, ph, pv)
        return et
    }

    /**
     * Universal theme applier for ALL Activities (QuickInput, MemoList, MemoDetail,
     * CategoryEdit, CategorySelect, Search, Trash, WidgetConfig, MainActivity).
     */
    fun applyActivityTheme(activity: AppCompatActivity) {
        val mode = mode(activity)
        val density = activity.resources.displayMetrics.density
        val bgColor = Color.parseColor(screenBgHex(mode))
        activity.window.statusBarColor = bgColor
        activity.window.decorView.setBackgroundColor(bgColor)

        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val root = content.getChildAt(0) ?: return
        root.background = screenBackgroundDrawable(mode)

        val ink = Color.parseColor(inkHex(mode))
        val muted = Color.parseColor(mutedHex(mode))
        val ink3 = Color.parseColor(ink3Hex(mode))
        val accentStrong = Color.parseColor(accentStrongHex(mode))

        val cardBgRef = activity.resources.getDrawable(R.drawable.bg_card_white, null)?.constantState
        val pillBgRef = activity.resources.getDrawable(R.drawable.bg_pill_bar, null)?.constantState
        val chipBgRef = activity.resources.getDrawable(R.drawable.bg_chip_outline, null)?.constantState

        val circleButtonIds = setOf(
            R.id.btn_dash_search, R.id.btn_dash_more, R.id.btn_list_back, R.id.btn_list_more, R.id.btn_list_search, R.id.btn_detail_back, R.id.btn_detail_star, R.id.btn_search_back, R.id.btn_trash_back, R.id.btn_category_back
        )

        fun walk(v: View) {
            val cs = v.background?.constantState
            if (cs != null && cs == cardBgRef) {
                v.background = pillowCard(density, mode, 24f)
                v.elevation = 5f * density
            } else if (cs != null && cs == pillBgRef) {
                v.background = cleanPill(density, mode)
                v.elevation = 0f
            } else if (cs != null && cs == chipBgRef) {
                v.background = clayChip(density, mode, selected = false)
            }

            if (v.id in circleButtonIds) {
                v.background = clayCircle(density, mode)
                v.elevation = 4f * density
                if (v is ImageView && v.id != R.id.btn_detail_star) {
                    v.setColorFilter(ink)
                }
            }

            if (v is EditText) {
                if (v.background != null && v.tag != "borderless") {
                    styleInput(v, density, mode)
                } else {
                    v.setTextColor(ink)
                    v.setHintTextColor(ink3)
                }
            } else if (v is TextView) {
                val cur = v.currentTextColor
                when (cur) {
                    Color.parseColor("#4A342A"), Color.parseColor("#111111"), Color.parseColor("#222222") ->
                        v.setTextColor(ink)
                    Color.parseColor("#8B7366"), Color.parseColor("#7D6256"), Color.parseColor("#6B7280") ->
                        v.setTextColor(muted)
                    Color.parseColor("#3B71F3"), Color.parseColor("#D48487"), Color.parseColor("#3B7BF6") ->
                        v.setTextColor(accentStrong)
                }
            }

            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    walk(v.getChildAt(i))
                }
            }
        }
        walk(root)
    }

    fun showMenu(
        context: Context,
        anchor: View,
        title: String,
        items: List<Pair<String, () -> Unit>>
    ) {
        val density = context.resources.displayMetrics.density
        val mode = mode(context)
        val ink = Color.parseColor(inkHex(mode))
        val muted = Color.parseColor(mutedHex(mode))

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * density).toInt()
            setPadding(p, p, p, (12 * density).toInt())
            background = pillowCard(density, mode, 28f)
            elevation = 14f * density
        }

        val popup = PopupWindow(
            container,
            (252 * density).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = 16f * density
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((6 * density).toInt(), 0, (6 * density).toInt(), (10 * density).toInt())
        }
        header.addView(TextView(context).apply {
            text = title
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ink)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(context).apply {
            text = "닫기"
            textSize = 13f
            setTextColor(muted)
            setOnClickListener { popup.dismiss() }
        })
        container.addView(header)

        items.forEach { (label, onClick) ->
            val tv = TextView(context).apply {
                text = label
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ink)
                background = clayPillButton(density, mode, primary = false)
                setPadding((16 * density).toInt(), (11 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (7 * density).toInt() }
                setOnClickListener {
                    popup.dismiss()
                    onClick()
                }
            }
            container.addView(tv)
        }

        popup.showAsDropDown(anchor, (-206 * density).toInt(), (8 * density).toInt())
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
        val mode = mode(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (22 * density).toInt()
            setPadding(p, p, p, (18 * density).toInt())
            background = pillowCard(density, mode, 30f)
        }

        root.addView(TextView(context).apply {
            text = title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(inkHex(mode)))
        })

        if (!subtitle.isNullOrBlank()) {
            root.addView(TextView(context).apply {
                text = subtitle
                textSize = 13f
                setTextColor(Color.parseColor(mutedHex(mode)))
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
            ).apply { topMargin = (18 * density).toInt() }
        }

        lateinit var dialog: AlertDialog

        val btnCancel = TextView(context).apply {
            text = cancelText
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(mutedHex(mode)))
            gravity = Gravity.CENTER
            background = clayPillButton(density, mode, primary = false)
            layoutParams = LinearLayout.LayoutParams(0, (46 * density).toInt(), 1f).apply {
                marginEnd = (8 * density).toInt()
            }
            setOnClickListener {
                dialog.dismiss()
                onCancel?.invoke()
            }
        }

        val btnOk = TextView(context).apply {
            text = confirmText
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = clayPillButton(density, mode, primary = true)
            layoutParams = LinearLayout.LayoutParams(0, (46 * density).toInt(), 1f).apply {
                marginStart = (8 * density).toInt()
            }
            setOnClickListener { onConfirm(dialog) }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnOk)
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
        val mode = mode(context)
        val ink = Color.parseColor(inkHex(mode))
        val muted = Color.parseColor(mutedHex(mode))
        val accentStrong = Color.parseColor(accentStrongHex(mode))

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * density).toInt()
            setPadding(p, p, p, (14 * density).toInt())
            background = pillowCard(density, mode, 30f)
        }

        val hdr = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, (12 * density).toInt())
        }
        lateinit var dialog: AlertDialog
        hdr.addView(TextView(context).apply {
            text = title
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ink)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        hdr.addView(TextView(context).apply {
            text = "닫기"
            textSize = 13f
            setTextColor(muted)
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(hdr)

        options.forEachIndexed { idx, label ->
            val isSel = (idx == selectedIndex)
            val tv = TextView(context).apply {
                text = if (isSel) "✓  $label" else label
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isSel) accentStrong else ink)
                background = clayPillButton(density, mode, primary = false)
                setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (13 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * density).toInt() }
                setOnClickListener {
                    dialog.dismiss()
                    onSelect(idx)
                }
            }
            root.addView(tv)
        }

        dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        return dialog
    }
}
