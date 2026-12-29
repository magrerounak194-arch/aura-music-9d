package com.auramusic.player.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import com.auramusic.player.audio.VisualizerBridge
import com.auramusic.player.model.AppTheme
import com.auramusic.player.model.SpatialMode
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import kotlin.math.cos
import kotlin.math.sin

/**
 * Decorative outer halo wrapping the Now Playing album cover:
 * - Glass Frost: translucent rounded-square glass border halo (Photo 1!)
 * - Mint Neo / Electric Violet: thick concentric raised neumorphic circle ring (Photos 2 & 3!)
 * - Plus a live pulsing bass ring & 8D/9D orbiting sound indicator dot!
 */
class AlbumHaloView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private var palette: ThemePalette = ThemePalettes.forTheme(AppTheme.GLASS_FROST)
    private var spatialMode: SpatialMode = SpatialMode.D3
    private var isPlaying = false
    private var frameDelayMs = 30L

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()

    private val ticker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            if (isPlaying) invalidate()
            postDelayed(this, frameDelayMs)
        }
    }

    init {
        setWillNotDraw(false)
    }

    fun applyTheme(p: ThemePalette) {
        palette = p
        invalidate()
    }

    fun setSpatialMode(mode: SpatialMode) {
        spatialMode = mode
        invalidate()
    }

    fun setPlaying(playing: Boolean) {
        isPlaying = playing
        invalidate()
    }

    fun setFrameDelay(ms: Long) {
        frameDelayMs = ms.coerceAtLeast(16L)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val density = resources.displayMetrics.density
        val bass = if (isPlaying) VisualizerBridge.bassEnergy else 0f

        if (palette.isCircularArt) {
            val baseR = minOf(w, h) * 0.45f
            val pulse = bass * 8f * density

            // Outer soft neumorphic shadow & highlight
            shadowPaint.color = palette.shadowDark
            canvas.drawCircle(cx + 6f * density, cy + 8f * density, baseR + 4f * density, shadowPaint)
            shadowPaint.color = palette.shadowLight
            canvas.drawCircle(cx - 5f * density, cy - 6f * density, baseR + 2f * density, shadowPaint)

            // Raised ring halo
            ringPaint.color = palette.surfaceAlt
            canvas.drawCircle(cx, cy, baseR + 2f * density, ringPaint)

            // Live audio-reactive outer stroke ring
            strokePaint.strokeWidth = 2.5f * density
            strokePaint.color = if (isPlaying) palette.accent else palette.glassStroke
            strokePaint.alpha = if (isPlaying) (110 + bass * 130).toInt().coerceIn(80, 240) else 140
            canvas.drawCircle(cx, cy, baseR + 6f * density + pulse * 0.5f, strokePaint)
        } else {
            val inset = 12f * density
            val cr = 34f * density
            rect.set(inset, inset, w - inset, h - inset)

            // Frosted outer glass frame (Photo 1 signature!)
            ringPaint.color = Color.argb(68, 255, 255, 255)
            canvas.drawRoundRect(rect, cr, cr, ringPaint)
            strokePaint.strokeWidth = 1.6f * density
            strokePaint.color = Color.argb(175, 255, 255, 255)
            canvas.drawRoundRect(rect, cr, cr, strokePaint)

            if (isPlaying && bass > 0.04f) {
                val p = bass * 6f * density
                rect.set(inset - p, inset - p, w - inset + p, h - inset + p)
                strokePaint.color = palette.accent
                strokePaint.alpha = (bass * 120).toInt().coerceIn(25, 130)
                canvas.drawRoundRect(rect, cr + p * 0.5f, cr + p * 0.5f, strokePaint)
            }
        }

        super.dispatchDraw(canvas)

        // Live orbiting 8D / 9D audio dot circling the album cover!
        if (isPlaying && (spatialMode == SpatialMode.D8 || spatialMode == SpatialMode.D9)) {
            val r = minOf(w, h) * 0.485f
            val a = VisualizerBridge.orbitPhaseRad.toDouble()
            val ox = cx + sin(a).toFloat() * r
            val oy = cy - cos(a).toFloat() * r
            orbitPaint.color = palette.accent
            orbitPaint.alpha = 135
            canvas.drawCircle(ox, oy, 11f * density, orbitPaint)
            orbitPaint.color = Color.WHITE
            orbitPaint.alpha = 255
            canvas.drawCircle(ox, oy, 4.5f * density, orbitPaint)

            if (spatialMode == SpatialMode.D9) {
                val a2 = VisualizerBridge.counterOrbitRad.toDouble()
                val ox2 = cx + sin(a2).toFloat() * (r * 0.96f)
                val oy2 = cy - cos(a2).toFloat() * (r * 0.96f)
                orbitPaint.color = palette.accentSecondary
                orbitPaint.alpha = 180
                canvas.drawCircle(ox2, oy2, 7f * density, orbitPaint)
            }
        }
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
