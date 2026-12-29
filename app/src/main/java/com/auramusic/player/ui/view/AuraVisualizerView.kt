package com.auramusic.player.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.auramusic.player.audio.VisualizerBridge
import com.auramusic.player.model.AppTheme
import com.auramusic.player.model.SpatialMode
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive 60fps Live Audio Visualizer supporting all 9 spatial effects:
 * - Off: clean minimal silk wave seek line
 * - 2D: mirrored crisp stereo spectrum bars
 * - 3D: signature multi-layer flowing 3D ribbon wave (matching Photos 2 & 3!)
 * - 4D: breathing harmonic horizon ripples
 * - 5D: 5-point cinema surround speaker energy field
 * - 6D: rotating 3D hexagonal prism reacting to audio bands
 * - 7D: concert hall aurora curtain + floating spark particles
 * - 8D: live 360° circular orbital ring synced to the exact 8D audio LFO pan!
 * - 9D: counter-rotating dual-sphere galaxy matrix!
 *
 * Touch/drag horizontally anywhere on the visualizer to seek seamlessly!
 */
class AuraVisualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onSeekListener: ((progressFraction: Float) -> Unit)? = null

    private var palette: ThemePalette = ThemePalettes.forTheme(AppTheme.MINT_NEO)
    private var spatialMode: SpatialMode = SpatialMode.D3
    private var progress: Float = 0f
    private var isPlaying = false
    private var frameDelayMs = 25L
    private var animPhase = 0f

    private val pathA = Path()
    private val pathB = Path()
    private val pathC = Path()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val ticker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            if (isPlaying) {
                animPhase += 0.09f
            } else {
                animPhase += 0.015f
                VisualizerBridge.decay()
            }
            invalidate()
            postDelayed(this, frameDelayMs)
        }
    }

    fun applyTheme(p: ThemePalette) {
        palette = p
        invalidate()
    }

    fun setSpatialMode(mode: SpatialMode) {
        spatialMode = mode
        invalidate()
    }

    fun setPlaybackState(playing: Boolean, progressFraction: Float) {
        isPlaying = playing
        progress = progressFraction.coerceIn(0f, 1f)
    }

    fun setFrameDelay(delayMs: Long) {
        frameDelayMs = delayMs.coerceAtLeast(16L)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (width <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val f = (event.x / width.toFloat()).coerceIn(0f, 1f)
                progress = f
                onSeekListener?.invoke(f)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 10f || h <= 10f) return

        val bass = (if (isPlaying) VisualizerBridge.bassEnergy else 0.06f).coerceIn(0.03f, 1f)
        val mid = (if (isPlaying) VisualizerBridge.midEnergy else 0.05f).coerceIn(0.03f, 1f)
        val high = (if (isPlaying) VisualizerBridge.highEnergy else 0.04f).coerceIn(0.02f, 1f)

        when (spatialMode) {
            SpatialMode.OFF -> drawMinimalLine(canvas, w, h, mid)
            SpatialMode.D2 -> draw2DBars(canvas, w, h, bass, mid)
            SpatialMode.D3 -> draw3DRibbonWave(canvas, w, h, bass, mid, high)
            SpatialMode.D4 -> draw4DRipples(canvas, w, h, bass, mid)
            SpatialMode.D5 -> draw5DCinema(canvas, w, h, bass, mid, high)
            SpatialMode.D6 -> draw6DHexPrism(canvas, w, h, bass, mid, high)
            SpatialMode.D7 -> draw7DAurora(canvas, w, h, bass, mid, high)
            SpatialMode.D8 -> draw8DOrbitWave(canvas, w, h, bass, mid, high)
            SpatialMode.D9 -> draw9DSphereMatrix(canvas, w, h, bass, mid, high)
        }
    }

    private fun drawMinimalLine(canvas: Canvas, w: Float, h: Float, mid: Float) {
        val cy = h * 0.5f
        val px = w * progress
        strokePaint.strokeWidth = 5f
        strokePaint.color = palette.divider
        canvas.drawLine(0f, cy, w, cy, strokePaint)
        strokePaint.color = palette.accent
        canvas.drawLine(0f, cy, px, cy, strokePaint)
        dotPaint.color = palette.accent
        canvas.drawCircle(px, cy, 8f + mid * 6f, dotPaint)
    }

    private fun draw2DBars(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float) {
        val count = 28
        val gap = w / (count + 1)
        val barW = (gap * 0.55f).coerceAtLeast(3f)
        val cy = h * 0.5f
        for (i in 0 until count) {
            val frac = i.toFloat() / count
            val idx = i % VisualizerBridge.BAND_COUNT
            val raw = VisualizerBridge.bands[idx]
            val env = sin(frac * PI).toFloat()
            val amp = ((raw * 0.9f + 0.14f * (bass + mid) * 0.5f) * env + 0.08f).coerceIn(0.06f, 0.92f)
            val bh = amp * h * 0.78f
            val x = gap * (i + 1)
            strokePaint.strokeWidth = barW
            strokePaint.color = if (frac <= progress) palette.accent else ThemePalettes.blendColors(palette.waveColorA, palette.accentSecondary, 0.45f)
            strokePaint.alpha = if (frac <= progress) 245 else 150
            canvas.drawLine(x, cy - bh * 0.5f, x, cy + bh * 0.5f, strokePaint)
        }
    }

    /**
     * Signature glowing 3D silk ribbon wave directly matching Photos 2 & 3!
     */
    private fun draw3DRibbonWave(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float, high: Float) {
        val cy = h * 0.52f
        val maxAmp = h * 0.42f * (0.35f + 0.65f * (bass * 0.55f + mid * 0.45f))
        val steps = 48

        pathA.reset()
        pathB.reset()
        pathC.reset()

        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * w
            val window = sin(t * PI).toFloat().let { it * it }
            val wf = VisualizerBridge.waveform[(i * VisualizerBridge.WAVE_POINTS / (steps + 1)) % VisualizerBridge.WAVE_POINTS]
            val s1 = sin(t * 14f - animPhase * 1.4f) * 0.55f + sin(t * 7f + animPhase) * 0.45f
            val s2 = cos(t * 11f - animPhase * 1.1f) * 0.6f + sin(t * 5f - animPhase * 0.7f) * 0.4f
            val y1 = cy - (s1 * maxAmp + wf * maxAmp * 0.65f) * window
            val y2 = cy + (s2 * maxAmp * 0.85f + wf * maxAmp * 0.45f) * window
            val y3 = cy + sin(t * 18f + animPhase * 1.7f) * maxAmp * (0.28f + high * 0.35f) * window

            if (i == 0) {
                pathA.moveTo(x, y1)
                pathB.moveTo(x, y2)
                pathC.moveTo(x, y3)
            } else {
                pathA.lineTo(x, y1)
                pathB.lineTo(x, y2)
                pathC.lineTo(x, y3)
            }
        }

        // Filled translucent ribbon body between upper & lower wave
        val ribbon = Path(pathA)
        for (i in steps downTo 0) {
            val t = i.toFloat() / steps
            val x = t * w
            val window = sin(t * PI).toFloat().let { it * it }
            val wf = VisualizerBridge.waveform[(i * VisualizerBridge.WAVE_POINTS / (steps + 1)) % VisualizerBridge.WAVE_POINTS]
            val s2 = cos(t * 11f - animPhase * 1.1f) * 0.6f + sin(t * 5f - animPhase * 0.7f) * 0.4f
            val y2 = cy + (s2 * maxAmp * 0.85f + wf * maxAmp * 0.45f) * window
            ribbon.lineTo(x, y2)
        }
        ribbon.close()

        fillPaint.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(
                Color.argb(40, Color.red(palette.waveColorA), Color.green(palette.waveColorA), Color.blue(palette.waveColorA)),
                Color.argb(170, Color.red(palette.waveColorA), Color.green(palette.waveColorA), Color.blue(palette.waveColorA)),
                Color.argb(185, Color.red(palette.waveColorB), Color.green(palette.waveColorB), Color.blue(palette.waveColorB)),
                Color.argb(45, Color.red(palette.waveColorB), Color.green(palette.waveColorB), Color.blue(palette.waveColorB))
            ),
            floatArrayOf(0f, progress.coerceIn(0.15f, 0.85f), (progress + 0.1f).coerceIn(0.25f, 0.95f), 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(ribbon, fillPaint)

        strokePaint.strokeWidth = 3.2f
        strokePaint.color = palette.waveColorA
        strokePaint.alpha = 230
        canvas.drawPath(pathA, strokePaint)

        strokePaint.strokeWidth = 2.2f
        strokePaint.color = palette.waveColorB
        strokePaint.alpha = 200
        canvas.drawPath(pathB, strokePaint)

        strokePaint.strokeWidth = 1.6f
        strokePaint.color = Color.WHITE
        strokePaint.alpha = 135
        canvas.drawPath(pathC, strokePaint)

        // Subtle glowing playhead dot
        val px = w * progress
        dotPaint.color = palette.waveColorB
        dotPaint.alpha = 120
        canvas.drawCircle(px, cy, 10f + bass * 6f, dotPaint)
        dotPaint.color = Color.WHITE
        dotPaint.alpha = 255
        canvas.drawCircle(px, cy, 4.5f, dotPaint)
    }

    private fun draw4DRipples(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rings = 4
        for (rIdx in 0 until rings) {
            val phase = ((animPhase * 0.35f + rIdx.toFloat() / rings) % 1f)
            val rx = w * (0.14f + phase * 0.36f)
            val ry = h * (0.14f + phase * (0.34f + bass * 0.14f))
            strokePaint.strokeWidth = (1f - phase) * 5f + 1.2f
            strokePaint.color = if (rIdx % 2 == 0) palette.waveColorA else palette.accent
            strokePaint.alpha = ((1f - phase) * (150 + mid * 90)).toInt().coerceIn(20, 255)
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, strokePaint)
        }
        drawMinimalLine(canvas, w, h, mid)
    }

    private fun draw5DCinema(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float, high: Float) {
        val points = arrayOf(
            w * 0.12f to h * 0.50f,
            w * 0.31f to h * 0.25f,
            w * 0.50f to h * 0.50f,
            w * 0.69f to h * 0.25f,
            w * 0.88f to h * 0.50f
        )
        val energies = floatArrayOf(mid, high, bass, high, mid)
        strokePaint.strokeWidth = 2.4f
        for (i in points.indices) {
            val (px, py) = points[i]
            val radius = 8f + energies[i] * (h * 0.32f)
            strokePaint.color = if (i == 2) palette.accent else palette.waveColorA
            strokePaint.alpha = 155
            canvas.drawCircle(px, py, radius, strokePaint)
            dotPaint.color = if (i == 2) palette.accent else Color.WHITE
            dotPaint.alpha = 230
            canvas.drawCircle(px, py, 5f + energies[i] * 5f, dotPaint)
            if (i < points.size - 1) {
                val (nx, ny) = points[i + 1]
                strokePaint.alpha = 90
                canvas.drawLine(px, py, nx, ny, strokePaint)
            }
        }
        drawMinimalLine(canvas, w, h, mid)
    }

    private fun draw6DHexPrism(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float, high: Float) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxR = h * (0.34f + bass * 0.16f)
        for (layer in 0..2) {
            pathA.reset()
            val rot = animPhase * (if (layer == 1) -0.9f else 0.7f) + layer * 0.4f
            val rX = maxR * (1.55f - layer * 0.32f)
            val rY = maxR * (0.95f - layer * 0.18f)
            for (k in 0..6) {
                val a = rot + k * (PI / 3.0)
                val x = cx + cos(a).toFloat() * rX
                val y = cy + sin(a).toFloat() * rY
                if (k == 0) pathA.moveTo(x, y) else pathA.lineTo(x, y)
            }
            strokePaint.strokeWidth = 2.8f - layer * 0.6f
            strokePaint.color = when (layer) {
                0 -> palette.waveColorA
                1 -> palette.accent
                else -> Color.WHITE
            }
            strokePaint.alpha = (180 - layer * 25 + (high * 50).toInt()).coerceIn(60, 255)
            canvas.drawPath(pathA, strokePaint)
        }
        drawMinimalLine(canvas, w, h, mid)
    }

    private fun draw7DAurora(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float, high: Float) {
        draw3DRibbonWave(canvas, w, h, bass, mid, high)
        // Floating concert spark particles rising softly
        val count = 16
        for (i in 0 until count) {
            val seed = i * 1.37f
            val x = ((sin(seed * 3.1f + animPhase * 0.25f) * 0.46f + 0.5f) * w)
            val y = h - (((animPhase * 0.22f + i * 0.13f) % 1f) * h)
            val sz = 2.5f + (i % 3) * 1.4f + high * 3f
            dotPaint.color = if (i % 2 == 0) Color.WHITE else palette.accent
            dotPaint.alpha = ((y / h) * 190f).toInt().coerceIn(30, 220)
            canvas.drawCircle(x, y, sz, dotPaint)
        }
    }

    private fun draw8DOrbitWave(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float, high: Float) {
        val cy = h * 0.5f
        val orbit = VisualizerBridge.orbitPhaseRad
        val panX = sin(orbit.toDouble()).toFloat()
        val orbX = w * (0.5f + panX * 0.42f)
        val orbY = cy - cos(orbit.toDouble()).toFloat() * h * 0.26f

        // Smooth figure-8 / orbital track
        strokePaint.strokeWidth = 2.2f
        strokePaint.color = palette.waveColorA
        strokePaint.alpha = 95
        canvas.drawOval(w * 0.08f, cy - h * 0.30f, w * 0.92f, cy + h * 0.30f, strokePaint)

        // Glowing trailing wave
        draw3DRibbonWave(canvas, w, h, bass * 0.7f, mid, high)

        // Exact live 8D audio source marker (left <-> right around your head!)
        dotPaint.color = palette.accent
        dotPaint.alpha = 115
        canvas.drawCircle(orbX, orbY, 15f + bass * 8f, dotPaint)
        dotPaint.color = Color.WHITE
        dotPaint.alpha = 255
        canvas.drawCircle(orbX, orbY, 6f, dotPaint)
    }

    private fun draw9DSphereMatrix(canvas: Canvas, w: Float, h: Float, bass: Float, mid: Float, high: Float) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val a1 = VisualizerBridge.orbitPhaseRad
        val a2 = VisualizerBridge.counterOrbitRad

        // Two counter-rotating 3D orbital ellipses
        strokePaint.strokeWidth = 2.4f
        strokePaint.color = palette.waveColorA
        strokePaint.alpha = 145
        canvas.save()
        canvas.rotate(14f, cx, cy)
        canvas.drawOval(w * 0.07f, cy - h * 0.34f, w * 0.93f, cy + h * 0.34f, strokePaint)
        canvas.restore()

        strokePaint.color = palette.accent
        strokePaint.alpha = 165
        canvas.save()
        canvas.rotate(-14f, cx, cy)
        canvas.drawOval(w * 0.11f, cy - h * 0.28f, w * 0.89f, cy + h * 0.28f, strokePaint)
        canvas.restore()

        // Counter-rotating sphere nodes
        val n1x = cx + sin(a1.toDouble()).toFloat() * w * 0.42f
        val n1y = cy - cos(a1.toDouble()).toFloat() * h * 0.30f
        val n2x = cx + sin(a2.toDouble()).toFloat() * w * 0.37f
        val n2y = cy + cos(a2.toDouble()).toFloat() * h * 0.25f

        drawMinimalLine(canvas, w, h, mid)

        dotPaint.color = Color.WHITE
        dotPaint.alpha = 240
        canvas.drawCircle(n1x, n1y, 7f + bass * 6f, dotPaint)
        dotPaint.color = palette.accent
        dotPaint.alpha = 240
        canvas.drawCircle(n2x, n2y, 7f + high * 6f, dotPaint)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(ticker)
        post(ticker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }
}
