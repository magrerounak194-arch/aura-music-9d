package com.auramusic.player.ui.sheet

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.auramusic.player.model.AudioSettings
import com.auramusic.player.model.DolbyMode
import com.auramusic.player.model.EqPreset
import com.auramusic.player.model.NoiseReductionLevel
import com.auramusic.player.model.ReverbPreset
import com.auramusic.player.model.SpatialMode
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlin.math.roundToInt

/**
 * Full Pro Audio Studio Bottom Sheet hosting EVERY real-time DSP effect:
 * - Master FX toggle & True-Peak Soft Limiter (Anti-Distortion)
 * - 2D / 3D / 4D / 5D / 6D / 7D / 8D / 9D Spatial Modes + Orbit Speed
 * - Dolby Atmos / Spatial Surround Presets
 * - Noise Reduction (Hum/Hiss/Gate) + Headphone Active Noise Cancellation (ANC)
 * - 14 EQ Presets + Interactive 10-Band Graphic Equalizer (31Hz–16kHz)
 * - Deep Bass Boost, Crystal Treble Clarity, Stereo Width, Vocal Boost, Preamp
 * - Reverb Room Presets + Speed/Pitch (Slowed + Reverb & Nightcore!)
 */
object AudioStudioSheet {

    fun show(
        context: Context,
        palette: ThemePalette,
        initial: AudioSettings,
        ancStatusText: String,
        onRequestMicPermission: () -> Unit,
        onChanged: (AudioSettings) -> String
    ) {
        val dialog = BottomSheetDialog(context)
        var current = initial.copy(eqBandsDb = initial.eqBandsDb.copyOf())
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemePalettes.makeSheetDrawable(palette, 28f, context)
            setPadding(dp(18f), dp(14f), dp(18f), dp(22f))
        }

        // Drag handle
        root.addView(View(context).apply {
            background = ThemePalettes.makeRoundedSurface(palette, 3f, context, palette.divider, false)
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(5f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12f)
            }
        })

        // Title + Master FX Switch
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "Sound & 9D Audio Studio"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val masterSwitch = Switch(context).apply {
            isChecked = current.fxMasterEnabled
            text = "FX "
            setTextColor(palette.textPrimary)
            thumbTintList = ColorStateList.valueOf(palette.accent)
        }
        header.addView(title)
        header.addView(masterSwitch)
        root.addView(header)

        val statusBanner = TextView(context).apply {
            text = "Engine Active • Crystal Clear PCM DSP • ${current.spatialMode.title}"
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dp(3f), 0, dp(10f))
        }
        root.addView(statusBanner)

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.72f).toInt()
            )
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
        root.addView(scroll)

        fun pushUpdate(newSettings: AudioSettings, note: String? = null) {
            current = newSettings
            val msg = onChanged(current)
            statusBanner.text = note ?: "${current.spatialMode.title} • Dolby: ${current.dolbyMode.label} • NR: ${current.noiseReduction.label} • $msg"
        }

        masterSwitch.setOnCheckedChangeListener { _, checked ->
            pushUpdate(current.copy(fxMasterEnabled = checked))
        }

        fun addSectionTitle(label: String) {
            body.addView(TextView(context).apply {
                text = label
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
                setPadding(0, dp(14f), 0, dp(6f))
            })
        }

        fun addChipRow(items: List<Pair<String, Boolean>>, onPick: (Int) -> Unit): LinearLayout {
            val hScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val views = mutableListOf<TextView>()
            items.forEachIndexed { idx, (label, active) ->
                val tv = TextView(context).apply {
                    text = label
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
                    setTextColor(if (active) palette.chipActiveText else palette.chipInactiveText)
                    background = ThemePalettes.makeRoundedSurface(
                        palette, 16f, context,
                        if (active) palette.chipActiveBg else palette.chipInactiveBg,
                        stroke = true
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(34f)
                    ).apply { marginEnd = dp(8f) }
                }
                tv.setOnClickListener {
                    views.forEachIndexed { j, v ->
                        val sel = j == idx
                        v.setTextColor(if (sel) palette.chipActiveText else palette.chipInactiveText)
                        v.background = ThemePalettes.makeRoundedSurface(
                            palette, 16f, context,
                            if (sel) palette.chipActiveBg else palette.chipInactiveBg,
                            stroke = true
                        )
                    }
                    onPick(idx)
                }
                views.add(tv)
                row.addView(tv)
            }
            hScroll.addView(row)
            body.addView(hScroll)
            return row
        }

        fun addSlider(label: String, initialFrac: Float, valueFmt: (Float) -> String, onChange: (Float) -> Unit): SeekBar {
            val wrap = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(4f), 0, dp(4f))
            }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val tvL = TextView(context).apply {
                text = label
                textSize = 12.5f
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvV = TextView(context).apply {
                text = valueFmt(initialFrac)
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.accent)
            }
            top.addView(tvL)
            top.addView(tvV)
            val sb = SeekBar(context).apply {
                max = 100
                progress = (initialFrac.coerceIn(0f, 1f) * 100).roundToInt()
                progressTintList = ColorStateList.valueOf(palette.accent)
                thumbTintList = ColorStateList.valueOf(palette.accent)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                        val f = p / 100f
                        tvV.text = valueFmt(f)
                        if (fromUser) onChange(f)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                })
            }
            wrap.addView(top)
            wrap.addView(sb)
            body.addView(wrap)
            return sb
        }

        // 1. SPATIAL DIMENSIONS: Off, 2D, 3D, 4D, 5D, 6D, 7D, 8D, 9D
        addSectionTitle("Spatial Dimensions (2D → 9D Live Audio)")
        val spatialModes = SpatialMode.values().toList()
        addChipRow(spatialModes.map { it.label to (it == current.spatialMode) }) { idx ->
            val m = spatialModes[idx]
            pushUpdate(current.copy(spatialMode = m), "${m.title}: ${m.description}")
        }
        addSlider("8D / 9D Orbit Speed", current.orbitSpeed, { "${(it * 100).roundToInt()}%" }) { f ->
            pushUpdate(current.copy(orbitSpeed = f))
        }

        // 2. DOLBY ATMOS / SPATIAL SURROUND
        addSectionTitle("Dolby Atmos / Spatial Surround")
        val dolbyModes = DolbyMode.values().toList()
        addChipRow(dolbyModes.map { it.label to (it == current.dolbyMode) }) { idx ->
            val m = dolbyModes[idx]
            pushUpdate(current.copy(dolbyMode = m), "Dolby ${m.label}: ${m.description}")
        }

        // 3. NOISE REDUCTION & ACTIVE NOISE CANCELLATION (ANC)
        addSectionTitle("Noise Reduction & Cancellation")
        val nrLevels = NoiseReductionLevel.values().toList()
        addChipRow(nrLevels.map { it.label to (it == current.noiseReduction) }) { idx ->
            val lvl = nrLevels[idx]
            pushUpdate(current.copy(noiseReduction = lvl), "DSP Noise Reduction: ${lvl.label}")
        }
        val ancCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemePalettes.makeRoundedSurface(palette, 16f, context, palette.surfaceAlt, true)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }
        val ancRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val ancLabel = TextView(context).apply {
            text = "Headphone ANC (Mic Phase Shield)"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val ancSwitch = Switch(context).apply {
            isChecked = current.ancEnabled
            thumbTintList = ColorStateList.valueOf(palette.accent)
        }
        ancRow.addView(ancLabel)
        ancRow.addView(ancSwitch)
        val ancStatus = TextView(context).apply {
            text = ancStatusText
            textSize = 11f
            setTextColor(palette.textSecondary)
        }
        ancCard.addView(ancRow)
        ancCard.addView(ancStatus)
        body.addView(ancCard)

        ancSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) onRequestMicPermission()
            val msg = onChanged(current.copy(ancEnabled = checked))
            current = current.copy(ancEnabled = checked)
            ancStatus.text = msg
        }
        addSlider("ANC Strength", current.ancStrength, { "${(it * 100).roundToInt()}%" }) { f ->
            pushUpdate(current.copy(ancStrength = f))
        }

        // 4. SOUND FX KNOBS
        addSectionTitle("Hi-Res Sound Enhancement")
        addSlider("Deep Bass Boost", current.bassBoost, { "+${(it * 9.5f).roundToInt()} dB" }) { f ->
            pushUpdate(current.copy(bassBoost = f))
        }
        addSlider("Crystal Treble Clarity", current.trebleClarity, { "+${(it * 7.5f).roundToInt()} dB" }) { f ->
            pushUpdate(current.copy(trebleClarity = f))
        }
        addSlider("Stereo Width / Virtualizer", current.stereoWidth, { "${(it * 100).roundToInt()}%" }) { f ->
            pushUpdate(current.copy(stereoWidth = f))
        }
        addSlider("Vocal Isolation Boost", current.vocalBoost, { "${(it * 100).roundToInt()}%" }) { f ->
            pushUpdate(current.copy(vocalBoost = f))
        }
        addSlider("Preamp Gain", (current.preampDb + 6f) / 12f, {
            val db = it * 12f - 6f
            String.format("%+.1f dB", db)
        }) { f ->
            pushUpdate(current.copy(preampDb = f * 12f - 6f))
        }

        val limiterSwitch = Switch(context).apply {
            isChecked = current.limiterEnabled
            text = "True-Peak Soft Limiter (Zero Distortion)"
            textSize = 12.5f
            setTextColor(palette.textPrimary)
            thumbTintList = ColorStateList.valueOf(palette.accent)
            setPadding(0, dp(6f), 0, dp(4f))
            setOnCheckedChangeListener { _, checked ->
                pushUpdate(current.copy(limiterEnabled = checked))
            }
        }
        body.addView(limiterSwitch)

        // 5. REVERB PRESETS
        addSectionTitle("Room Reverb / Acoustics")
        val reverbs = ReverbPreset.values().toList()
        addChipRow(reverbs.map { it.label to (it == current.reverbPreset) }) { idx ->
            pushUpdate(current.copy(reverbPreset = reverbs[idx]))
        }

        // 6. SPEED & PITCH (Slowed + Reverb / Nightcore!)
        addSectionTitle("Tempo, Pitch & Vibe Modes")
        lateinit var sbSpeed: SeekBar
        lateinit var sbPitch: SeekBar
        addChipRow(listOf("Normal" to (current.speed == 1f), "Slowed + Reverb" to false, "Nightcore" to false)) { idx ->
            val next = when (idx) {
                1 -> current.copy(speed = 0.84f, pitch = 0.88f, reverbPreset = ReverbPreset.HALL)
                2 -> current.copy(speed = 1.18f, pitch = 1.14f, reverbPreset = ReverbPreset.STUDIO)
                else -> current.copy(speed = 1.0f, pitch = 1.0f, reverbPreset = ReverbPreset.OFF)
            }
            sbSpeed.progress = (((next.speed - 0.5f) / 1.5f) * 100).roundToInt()
            sbPitch.progress = (((next.pitch - 0.7f) / 0.8f) * 100).roundToInt()
            pushUpdate(next)
        }
        sbSpeed = addSlider("Playback Speed", (current.speed - 0.5f) / 1.5f, { String.format("%.2fx", it * 1.5f + 0.5f) }) { f ->
            pushUpdate(current.copy(speed = f * 1.5f + 0.5f))
        }
        sbPitch = addSlider("Pitch Shift", (current.pitch - 0.7f) / 0.8f, { String.format("%.2fx", it * 0.8f + 0.7f) }) { f ->
            pushUpdate(current.copy(pitch = f * 0.8f + 0.7f))
        }

        // 7. 10-BAND GRAPHIC EQUALIZER + 14 PRESETS
        addSectionTitle("10-Band Graphic Equalizer")
        val eqSliders = mutableListOf<SeekBar>()
        val presets = EqPreset.values().toList()
        addChipRow(presets.map { it.label to (it.label == current.eqPresetName) }) { idx ->
            val preset = presets[idx]
            val arr = preset.bandsDb.copyOf()
            eqSliders.forEachIndexed { bIdx, sb ->
                sb.progress = ((arr[bIdx] + 12f) / 24f * 100).roundToInt()
            }
            pushUpdate(current.copy(eqBandsDb = arr, eqPresetName = preset.label), "EQ Preset: ${preset.label}")
        }

        val eqBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemePalettes.makeRoundedSurface(palette, 18f, context, palette.surfaceAlt, true)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f); bottomMargin = dp(12f) }
        }
        for (i in 0 until 10) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(34f)
                )
            }
            val tvF = TextView(context).apply {
                text = EqPreset.BAND_LABELS[i]
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(dp(40f), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val tvDb = TextView(context).apply {
                text = String.format("%+.0f", current.eqBandsDb[i])
                textSize = 11f
                gravity = Gravity.END
                setTextColor(palette.accent)
                layoutParams = LinearLayout.LayoutParams(dp(34f), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val sb = SeekBar(context).apply {
                max = 100
                progress = ((current.eqBandsDb[i] + 12f) / 24f * 100).roundToInt()
                progressTintList = ColorStateList.valueOf(palette.accent)
                thumbTintList = ColorStateList.valueOf(palette.accent)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                        val db = (p / 100f) * 24f - 12f
                        tvDb.text = String.format("%+.0f", db)
                        if (fromUser) {
                            val nextArr = current.eqBandsDb.copyOf()
                            nextArr[i] = db
                            pushUpdate(current.copy(eqBandsDb = nextArr, eqPresetName = "Custom"))
                        }
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                })
            }
            eqSliders.add(sb)
            row.addView(tvF)
            row.addView(sb)
            row.addView(tvDb)
            eqBox.addView(row)
        }
        body.addView(eqBox)

        dialog.setContentView(root)
        dialog.window?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.show()
    }
}
