package com.auramusic.player.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.auramusic.player.model.AppTheme
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes

/**
 * Ultra-clean glowing pill seekbar inspired directly by Image 1 (coral bar + white halo thumb)
 * and Images 2 & 3 (sleek inset track + luminous active bar).
 */
class MiniWaveProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onSeekListener: ((fraction: Float) -> Unit)? = null
    private var progress = 0f
    private var palette = ThemePalettes.forTheme(AppTheme.GLASS_FROST)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun applyTheme(p: ThemePalette) {
        palette = p
        invalidate()
    }

    fun setProgressFraction(fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        if (kotlin.math.abs(f - progress) > 0.001f) {
            progress = f
            invalidate()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (width <= 0) return false
        val pad = 16f * resources.displayMetrics.density
        val usable = (width - pad * 2f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                progress = ((event.x - pad) / usable).coerceIn(0f, 1f)
                onSeekListener?.invoke(progress)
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
        val d = resources.displayMetrics.density
        val pad = 12f * d
        val cy = height * 0.5f
        val left = pad
        val right = (width - pad).coerceAtLeast(left + 1f)
        val px = left + (right - left) * progress

        trackPaint.strokeWidth = 4.5f * d
        trackPaint.color = palette.divider
        canvas.drawLine(left, cy, right, cy, trackPaint)

        fillPaint.strokeWidth = 5f * d
        fillPaint.color = palette.accent
        canvas.drawLine(left, cy, px, cy, fillPaint)

        // Glowing circular thumb halo
        thumbPaint.color = Color.argb(95, 255, 255, 255)
        canvas.drawCircle(px, cy, 11f * d, thumbPaint)
        thumbPaint.color = Color.WHITE
        canvas.drawCircle(px, cy, 6.5f * d, thumbPaint)
        thumbPaint.color = palette.accent
        canvas.drawCircle(px, cy, 3f * d, thumbPaint)
    }
}
