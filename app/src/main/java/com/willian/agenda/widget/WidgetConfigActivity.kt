package com.willian.agenda.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.willian.agenda.R
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.databinding.ActivityWidgetConfigBinding
import com.willian.agenda.databinding.ItemColorRowBinding

class WidgetConfigActivity : AppCompatActivity() {

    private lateinit var b: ActivityWidgetConfigBinding
    private lateinit var s: WidgetSettings
    private lateinit var items: List<Atividade>
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val swatchUpdaters = mutableListOf<() -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        b = ActivityWidgetConfigBinding.inflate(layoutInflater)
        setContentView(b.root)

        s = WidgetPrefs.load(this, widgetId)
        items = ActivityDb.of(this).all().filter { !it.done }

        addColorRow("Fundo") { s.bgColor to { c: Int -> s.bgColor = c } }
        addColorRow("Texto dos dias") { s.textColor to { c: Int -> s.textColor = c } }
        addColorRow("Cabeçalho (mês e dias da semana)") { s.headerColor to { c: Int -> s.headerColor = c } }
        addColorRow("Sábados e domingos") { s.weekendColor to { c: Int -> s.weekendColor = c } }
        addColorRow("Número das semanas") { s.weekNumColor to { c: Int -> s.weekNumColor = c } }
        addColorRow("Destaque do dia atual") { s.todayBg to { c: Int -> s.todayBg = c } }
        addColorRow("Texto do dia atual") { s.todayText to { c: Int -> s.todayText = c } }
        addColorRow("Bolinha de atividade") { s.dotColor to { c: Int -> s.dotColor = c } }

        // Transparência (progresso = % transparente)
        b.sbTransparency.max = 100
        b.sbTransparency.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                s.bgOpacity = 100 - p
                b.tvTransparency.text = "Transparência do fundo: $p%"
                if (fromUser) refreshPreview()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // Tamanho da fonte (8..22 sp)
        b.sbFont.max = 14
        b.sbFont.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                s.fontSp = 8 + p
                b.tvFont.text = "Tamanho da fonte: ${s.fontSp} sp"
                if (fromUser) refreshPreview()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // Tamanho da bolinha de atividade
        b.sbDotSize.max = DotSizes.dp.size - 1
        b.sbDotSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                s.dotSize = p
                b.tvDotSize.text = "Tamanho da bolinha: ${DotSizes.dp[p]} dp"
                if (fromUser) refreshPreview()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        b.swWeek.setOnCheckedChangeListener { _, checked -> s.showWeekNumbers = checked; refreshPreview() }
        b.swDots.setOnCheckedChangeListener { _, checked -> s.showDots = checked; refreshPreview() }
        b.rgFirst.setOnCheckedChangeListener { _, checkedId ->
            s.firstDay = if (checkedId == R.id.rbMon) 1 else 0
            refreshPreview()
        }

        b.btnLight.setOnClickListener { applyPreset(WidgetPresets.light()) }
        b.btnDark.setOnClickListener { applyPreset(WidgetPresets.dark()) }
        b.btnGlass.setOnClickListener { applyPreset(WidgetPresets.glass()) }

        b.btnSave.setOnClickListener {
            WidgetPrefs.save(this, widgetId, s)
            CalendarWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }

        syncControls()
    }

    private fun addColorRow(label: String, spec: () -> Pair<Int, (Int) -> Unit>) {
        val row = ItemColorRowBinding.inflate(layoutInflater, b.colorRows, false)
        row.tvLabel.text = label
        val updater = {
            val g = row.swatch.background.mutate() as GradientDrawable
            g.setColor(spec().first or (0xFF shl 24))
        }
        swatchUpdaters.add(updater)
        row.root.setOnClickListener {
            ColorPickerDialog.show(this, label, spec().first) { c ->
                spec().second(c)
                updater()
                refreshPreview()
            }
        }
        b.colorRows.addView(row.root)
    }

    private fun applyPreset(p: WidgetSettings) {
        s.copyColorsFrom(p)
        syncControls()
    }

    /** Joga os valores de [s] nos controles e redesenha a prévia. */
    private fun syncControls() {
        b.sbTransparency.progress = 100 - s.bgOpacity
        b.tvTransparency.text = "Transparência do fundo: ${100 - s.bgOpacity}%"
        b.sbFont.progress = s.fontSp - 8
        b.tvFont.text = "Tamanho da fonte: ${s.fontSp} sp"
        b.sbDotSize.progress = s.dotSize.coerceIn(0, DotSizes.dp.size - 1)
        b.tvDotSize.text = "Tamanho da bolinha: ${DotSizes.dp[s.dotSize.coerceIn(0, DotSizes.dp.size - 1)]} dp"
        b.swWeek.isChecked = s.showWeekNumbers
        b.swDots.isChecked = s.showDots
        b.rgFirst.check(if (s.firstDay == 1) R.id.rbMon else R.id.rbSun)
        swatchUpdaters.forEach { it() }
        refreshPreview()
    }

    private fun refreshPreview() {
        val rv = WidgetRenderer.build(this, widgetId, s, 0, items, interactive = false)
        b.previewHolder.removeAllViews()
        b.previewHolder.addView(rv.apply(applicationContext, b.previewHolder))
    }
}
