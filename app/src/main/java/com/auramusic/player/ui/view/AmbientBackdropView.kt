package com.auramusic.player.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.auramusic.player.audio.VisualizerBridge
import com.auramusic.player.model.AppTheme
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dreamy hardware-accelerated animated backdrop inspired directly by the 3 reference photos:
 * - Glass Frost: glowing floating indigo/pink arcs & soft translucent glass orbs behind frosted cards
 * - Mint Neo: serene pulsing emerald & sunlight pastel mist
 * - Electric Violet: luminous neon magenta/violet aurora rings
 * Automatically throttles frame rate based on PerformanceMode for zero lag!
 */
class AmbientBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var palette: ThemePalette = ThemePalettes.forTheme(AppTheme.GLASS_FROST)
    private var animateEnabled = true
    private var frameDelayMs = 33L
    private var phase = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcRect = RectF()
    private var lastW = 0
    private var lastH = 0

    private val ticker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow || !animateEnabled) return
            val energyBoost = if (VisualizerBridge.isActive) VisualizerBridge.bassEnergy * 0.03f else 0f
            phase += 0.012f + energyBoost
            invalidate()
            postDelayed(this, frameDelayMs)
        }
    }

    fun applyTheme(p: ThemePalette) {
        palette = p
        rebuildBgShader()
        invalidate()
    }

    fun setAnimationConfig(enabled: Boolean, delayMs: Long) {
        animateEnabled = enabled
        frameDelayMs = delayMs.coerceAtLeast(16L)
        removeCallbacks(ticker)
        if (enabled && isAttachedToWindow) post(ticker)
        invalidate()
    }

    private fun rebuildBgShader() {
        if (width <= 0 || height <= 0) return
        bgPaint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(palette.bgTop, palette.bgMid, palette.bgBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        lastW = w
        lastH = h
        rebuildBgShader()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val bass = if (VisualizerBridge.isActive) VisualizerBridge.bassEnergy else 0.12f
        val d1 = sin(phase.toDouble()).toFloat()
        val d2 = cos((phase * 0.8f).toDouble()).toFloat()

        // Ambient radial glowing orbs (smooth & zero GPU stalls)
        drawGlowOrb(canvas, w * (0.22f + d1 * 0.08f), h * (0.18f + d2 * 0.05f), w * (0.58f + bass * 0.10f), palette.orbColorA)
        drawGlowOrb(canvas, w * (0.82f - d1 * 0.09f), h * (0.68f + d2 * 0.06f), w * (0.62f + bass * 0.12f), palette.orbColorB)
        drawGlowOrb(canvas, w * (0.50f + d2 * 0.12f), h * (0.90f - d1 * 0.04f), w * 0.52f, palette.orbColorC)

        // Signature floating glass arc for Glass Frost (just like Photo 1!)
        if (palette.isGlassMode) {
            ringPaint.strokeWidth = w * 0.065f
            ringPaint.color = ThemePalettes.blendColors(palette.orbColorA, 0xFFFFFFFF.toInt(), 0.18f)
            ringPaint.alpha = 115
            val r = w * 0.42f + bass * 14f
            val cx = w * 0.5f + d1 * 18f
            val cy = h * 0.36f + d2 * 12f
            arcRect.set(cx - r, cy - r, cx + r, cy + r)
            canvas.drawArc(arcRect, 185f + d1 * 14f, 175f, false, ringPaint)

            ringPaint.strokeWidth = w * 0.022f
            ringPaint.color = palette.orbColorB
            ringPaint.alpha = 145
            canvas.drawLine(
                w * 0.08f, h * (0.54f + d2 * 0.03f),
                w * 0.92f, h * (0.72f - d1 * 0.03f),
                ringPaint
            )
        }
    }

    private fun drawGlowOrb(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        orbPaint.shader = RadialGradient(
            cx, cy, radius.coerceAtLeast(10f),
            intArrayOf(color, 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, orbPaint)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(ticker)
        if (animateEnabled) post(ticker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }
}
