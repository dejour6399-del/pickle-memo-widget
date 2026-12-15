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
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

object ClayUi {

    fun mode(context: Context): String =
        context.getSharedPreferences("pickle_theme_prefs", Context.MODE_PRIVATE)
            .getString("theme", "clay") ?: "clay"

    fun accentHex(mode: String): String = when (mode) {
        "sorbet" -> "#EB7342"
        "classic" -> "#3B7BF6"
        else -> "#D48487"
    }

    fun inkHex(mode: String): String = when (mode) {
        "sorbet" -> "#5A3320"
        "classic" -> "#111111"
        else -> "#4A342A"
    }

    fun mutedHex(mode: String): String = when (mode) {
        "sorbet" -> "#8C583E"
        "classic" -> "#6B7280"
        else -> "#8B7366"
    }

    fun pillowCard(density: Float, mode: String, radiusDp: Float = 26f): Drawable {
        val r = (if (mode == "classic") 20f else radiusDp) * density
        val lip = (3 * density).toInt().coerceAtLeast(2)
        val strokeW = (1.5f * density).toInt().coerceAtLeast(1)

        val (shadowCol, topCol, botCol, rimCol) = when (mode) {
            "sorbet" -> intArrayOf(
                Color.parseColor("#E8BE9A"),
                Color.parseColor("#FFFDF9"),
                Color.parseColor("#FFEEDB"),
                Color.parseColor("#FFF7EE")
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
                Color.parseColor("#F8EFE4"),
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

    fun clayCircle(density: Float, mode: String): Drawable {
        val lip = (2 * density).toInt().coerceAtLeast(1)
        val strokeW = (1.5f * density).toInt().coerceAtLeast(1)
        val (shadowCol, topCol, botCol, rimCol) = when (mode) {
            "sorbet" -> intArrayOf(
                Color.parseColor("#E8BE9A"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#FDE9D4"),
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
                Color.parseColor("#F5ECE1"),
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

    fun clayPillButton(density: Float, mode: String, primary: Boolean = false): Drawable {
        val r = 22f * density
        val lip = (2.5f * density).toInt().coerceAtLeast(2)
        val strokeW = (1.2f * density).toInt().coerceAtLeast(1)
        val (shadowCol, topCol, botCol, rimCol) = if (primary) {
            when (mode) {
                "sorbet" -> intArrayOf(
                    Color.parseColor("#C7592B"),
                    Color.parseColor("#FFA16B"),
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
                    Color.parseColor("#E8A5A7"),
                    Color.parseColor("#D48487"),
                    Color.parseColor("#F1BEBF")
                )
            }
        } else {
            when (mode) {
                "sorbet" -> intArrayOf(
                    Color.parseColor("#E8BE9A"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#FDECD9"),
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
                    Color.parseColor("#F7EFE6"),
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
        val fill = when (mode) {
            "sorbet" -> "#FCECD9"
            "classic" -> "#F3F4F6"
            else -> "#F4ECE2"
        }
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
        et.setHintTextColor(Color.parseColor(mutedHex(mode)))
        val ph = (16 * density).toInt()
        val pv = (13 * density).toInt()
        et.setPadding(ph, pv, ph, pv)
        return et
    }

    fun showModal(
        context: Context,
        title: String,
        subtitle: String? = null,
        bodyView: View? = null,
        confirmText: String = "확인",
        cancelText: String = "취소",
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
            setOnClickListener { dialog.dismiss() }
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
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        return dialog
    }
}
