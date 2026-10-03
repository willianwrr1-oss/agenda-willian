package com.willian.agenda.widget

import com.willian.agenda.R
import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Seletor de cor simples: paleta + sliders RGB + campo hexadecimal. */
object ColorPickerDialog {

    private val PALETTE = intArrayOf(
        0xFFFFFFFF.toInt(), 0xFFF3F4F6.toInt(), 0xFF9CA3AF.toInt(), 0xFF374151.toInt(), 0xFF111827.toInt(), 0xFF000000.toInt(),
        0xFFEF4444.toInt(), 0xFFF97316.toInt(), 0xFFF59E0B.toInt(), 0xFF22C55E.toInt(), 0xFF14B8A6.toInt(), 0xFF3B82F6.toInt(),
        0xFF2563EB.toInt(), 0xFF6366F1.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFFB91C1C.toInt(), 0xFFFCA5A5.toInt()
    )

    fun show(ctx: Context, title: String, initial: Int, onPicked: (Int) -> Unit) {
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var color = initial or (0xFF shl 24)
        var updating = false

        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20), dp(8), dp(20), 0)

        val preview = View(ctx)
        root.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

        val hex = EditText(ctx)
        hex.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        hex.filters = arrayOf(InputFilter.LengthFilter(7))
        hex.setSingleLine()

        val bars = Array(3) {
            SeekBar(ctx).also { it.max = 255 }
        }

        fun render(c: Int, skipHex: Boolean) {
            updating = true
            color = c or (0xFF shl 24)
            preview.setBackgroundColor(color)
            bars[0].progress = Color.red(color)
            bars[1].progress = Color.green(color)
            bars[2].progress = Color.blue(color)
            if (!skipHex) hex.setText(String.format("#%06X", color and 0xFFFFFF))
            updating = false
        }

        val labels = arrayOf(ctx.getString(R.string.color_red), ctx.getString(R.string.color_green), ctx.getString(R.string.color_blue))
        for (i in 0..2) {
            val t = TextView(ctx)
            t.text = labels[i]
            t.setPadding(0, dp(8), 0, 0)
            root.addView(t)
            root.addView(bars[i])
            bars[i].setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && !updating) {
                        render(Color.rgb(bars[0].progress, bars[1].progress, bars[2].progress), false)
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        hex.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                if (updating) return
                val txt = e?.toString() ?: return
                if (txt.length == 7 && txt.startsWith("#")) {
                    try {
                        render(Color.parseColor(txt), true)
                    } catch (_: IllegalArgumentException) {
                    }
                }
            }
        })
        root.addView(hex)

        // Paleta (3 linhas de 6)
        val sw = dp(40)
        for (rowIdx in 0 until 3) {
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, dp(8), 0, 0)
            for (k in 0 until 6) {
                val c = PALETTE[rowIdx * 6 + k]
                val v = View(ctx)
                v.setBackgroundColor(c)
                val lp = LinearLayout.LayoutParams(sw, sw)
                lp.rightMargin = dp(8)
                v.setOnClickListener { render(c, false) }
                row.addView(v, lp)
            }
            root.addView(row)
        }

        render(color, false)

        MaterialAlertDialogBuilder(ctx)
            .setTitle(title)
            .setView(root)
            .setPositiveButton(ctx.getString(R.string.action_ok)) { _, _ -> onPicked(color) }
            .setNegativeButton(ctx.getString(R.string.action_cancel), null)
            .show()
    }
}
