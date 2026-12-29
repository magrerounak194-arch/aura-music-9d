package com.auramusic.player.ui.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import com.auramusic.player.model.AppTheme

data class ThemePalette(
    val theme: AppTheme,
    val bgTop: Int,
    val bgMid: Int,
    val bgBottom: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val glassStroke: Int,
    val shadowLight: Int,
    val shadowDark: Int,
    val accent: Int,
    val accentSecondary: Int,
    val accentGlow: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val divider: Int,
    val chipActiveBg: Int,
    val chipActiveText: Int,
    val chipInactiveBg: Int,
    val chipInactiveText: Int,
    val controlBg: Int,
    val controlIcon: Int,
    val waveColorA: Int,
    val waveColorB: Int,
    val isGlassMode: Boolean,
    val isCircularArt: Boolean,
    val statusBarLightIcons: Boolean,
    val drawerScrim: Int,
    val orbColorA: Int,
    val orbColorB: Int,
    val orbColorC: Int
)

object ThemePalettes {

    fun forTheme(theme: AppTheme): ThemePalette = when (theme) {
        AppTheme.GLASS_FROST -> ThemePalette(
            theme = theme,
            bgTop = Color.parseColor("#8882E6"),
            bgMid = Color.parseColor("#AAA5F2"),
            bgBottom = Color.parseColor("#CEC4F5"),
            surface = Color.parseColor("#3BFFFFFF"),
            surfaceAlt = Color.parseColor("#52FFFFFF"),
            glassStroke = Color.parseColor("#88FFFFFF"),
            shadowLight = Color.parseColor("#70FFFFFF"),
            shadowDark = Color.parseColor("#44493FB8"),
            accent = Color.parseColor("#F25435"),          // Iconic coral-red play button!
            accentSecondary = Color.parseColor("#8A4FFF"),
            accentGlow = Color.parseColor("#88F25435"),
            textPrimary = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#ECEAFF"),
            divider = Color.parseColor("#38FFFFFF"),
            chipActiveBg = Color.parseColor("#F25435"),
            chipActiveText = Color.parseColor("#FFFFFF"),
            chipInactiveBg = Color.parseColor("#38FFFFFF"),
            chipInactiveText = Color.parseColor("#FFFFFF"),
            controlBg = Color.parseColor("#E6FFFFFF"),
            controlIcon = Color.parseColor("#2E2A5C"),
            waveColorA = Color.parseColor("#FFFFFF"),
            waveColorB = Color.parseColor("#F25435"),
            isGlassMode = true,
            isCircularArt = false,
            statusBarLightIcons = true,
            drawerScrim = Color.parseColor("#663C3499"),
            orbColorA = Color.parseColor("#805941F2"),
            orbColorB = Color.parseColor("#88EA6AC2"),
            orbColorC = Color.parseColor("#666BC8FF")
        )

        AppTheme.MINT_NEO -> ThemePalette(
            theme = theme,
            bgTop = Color.parseColor("#7CE2B7"),
            bgMid = Color.parseColor("#B6ECD0"),
            bgBottom = Color.parseColor("#DDF2BA"),
            surface = Color.parseColor("#B9EECF"),
            surfaceAlt = Color.parseColor("#C7F3D8"),
            glassStroke = Color.parseColor("#99FFFFFF"),
            shadowLight = Color.parseColor("#B5F2FFF7"),
            shadowDark = Color.parseColor("#7059A882"),
            accent = Color.parseColor("#34B86B"),          // Fresh emerald heart & highlight
            accentSecondary = Color.parseColor("#6E9E76"),
            accentGlow = Color.parseColor("#6634B86B"),
            textPrimary = Color.parseColor("#183B2A"),
            textSecondary = Color.parseColor("#33624C"),
            divider = Color.parseColor("#22183B2A"),
            chipActiveBg = Color.parseColor("#276E4A"),
            chipActiveText = Color.parseColor("#FFFFFF"),
            chipInactiveBg = Color.parseColor("#68FFFFFF"),
            chipInactiveText = Color.parseColor("#1C4532"),
            controlBg = Color.parseColor("#668A73"),
            controlIcon = Color.parseColor("#FFFFFF"),
            waveColorA = Color.parseColor("#FFFFFF"),
            waveColorB = Color.parseColor("#2A9E62"),
            isGlassMode = false,
            isCircularArt = true,
            statusBarLightIcons = false,
            drawerScrim = Color.parseColor("#30143B28"),
            orbColorA = Color.parseColor("#555CD8A4"),
            orbColorB = Color.parseColor("#55DDF69A"),
            orbColorC = Color.parseColor("#44FFFFFF")
        )

        AppTheme.ELECTRIC_VIOLET -> ThemePalette(
            theme = theme,
            bgTop = Color.parseColor("#5A34E6"),
            bgMid = Color.parseColor("#744CF7"),
            bgBottom = Color.parseColor("#4623BF"),
            surface = Color.parseColor("#6841F0"),
            surfaceAlt = Color.parseColor("#7650F5"),
            glassStroke = Color.parseColor("#55CBB8FF"),
            shadowLight = Color.parseColor("#669A7AFF"),
            shadowDark = Color.parseColor("#88281078"),
            accent = Color.parseColor("#FF4FA3"),          // Neon magenta-pink glow!
            accentSecondary = Color.parseColor("#9C7BFF"),
            accentGlow = Color.parseColor("#88FF4FA3"),
            textPrimary = Color.parseColor("#FFFFFF"),
            textSecondary = Color.parseColor("#DED6FF"),
            divider = Color.parseColor("#2BFFFFFF"),
            chipActiveBg = Color.parseColor("#FF4FA3"),
            chipActiveText = Color.parseColor("#FFFFFF"),
            chipInactiveBg = Color.parseColor("#442B0E8C"),
            chipInactiveText = Color.parseColor("#F0EBFF"),
            controlBg = Color.parseColor("#1F0E54"),
            controlIcon = Color.parseColor("#FFFFFF"),
            waveColorA = Color.parseColor("#FFFFFF"),
            waveColorB = Color.parseColor("#FF4FA3"),
            isGlassMode = false,
            isCircularArt = true,
            statusBarLightIcons = true,
            drawerScrim = Color.parseColor("#551D0A5C"),
            orbColorA = Color.parseColor("#669C4DFF"),
            orbColorB = Color.parseColor("#55FF4FA3"),
            orbColorC = Color.parseColor("#553AD2FF")
        )
    }

    fun makeGradientBg(p: ThemePalette): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(p.bgTop, p.bgMid, p.bgBottom)
        )
    }

    fun makeGlassCard(p: ThemePalette, radiusDp: Float, context: Context, fillAlphaOverride: Int? = null): Drawable {
        val r = radiusDp * context.resources.displayMetrics.density
        val fill = if (fillAlphaOverride != null) {
            Color.argb(fillAlphaOverride, Color.red(p.surface), Color.green(p.surface), Color.blue(p.surface))
        } else {
            p.surface
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(fill)
            setStroke((1.1f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1), p.glassStroke)
        }
    }

    fun makeRoundedSurface(p: ThemePalette, radiusDp: Float, context: Context, color: Int = p.surface, stroke: Boolean = true): Drawable {
        val r = radiusDp * context.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(color)
            if (stroke) {
                setStroke((1f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1), p.glassStroke)
            }
        }
    }

    fun makeSheetDrawable(p: ThemePalette, topRadiusDp: Float, context: Context): Drawable {
        val r = topRadiusDp * context.resources.displayMetrics.density
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(p.surfaceAlt, p.surface)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setStroke((1f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1), p.glassStroke)
        }
    }

    /**
     * Soft dual-tone neumorphic / frosted circular button drawable.
     */
    fun makeCircleButton(
        fillColor: Int,
        strokeColor: Int,
        strokeWidthDp: Float,
        context: Context,
        shadowColor: Int = Color.TRANSPARENT,
        highlightColor: Int = Color.TRANSPARENT
    ): Drawable {
        val density = context.resources.displayMetrics.density
        return object : Drawable() {
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = strokeColor
                style = Paint.Style.STROKE
                strokeWidth = strokeWidthDp * density
            }
            private val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = highlightColor }
            private val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shadowColor }
            private val rect = RectF()

            override fun draw(canvas: Canvas) {
                val b = bounds
                val cx = b.exactCenterX()
                val cy = b.exactCenterY()
                val radius = (minOf(b.width(), b.height()) * 0.5f) - strokeWidthDp * density
                if (radius <= 2f) return
                val offset = 2.5f * density
                if (Color.alpha(highlightColor) > 0) {
                    canvas.drawCircle(cx - offset * 0.5f, cy - offset * 0.5f, radius, hiPaint)
                }
                if (Color.alpha(shadowColor) > 0) {
                    canvas.drawCircle(cx + offset * 0.6f, cy + offset * 0.6f, radius, shPaint)
                }
                rect.set(cx - radius, cy - radius, cx + radius, cy + radius)
                fillPaint.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    blendColors(fillColor, Color.WHITE, 0.14f),
                    blendColors(fillColor, Color.BLACK, 0.08f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, radius, fillPaint)
                if (Color.alpha(strokeColor) > 0 && strokeWidthDp > 0f) {
                    canvas.drawCircle(cx, cy, radius, strokePaint)
                }
            }

            override fun setAlpha(alpha: Int) {
                fillPaint.alpha = alpha
                strokePaint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                fillPaint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }

    fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val ir = 1f - r
        return Color.argb(
            (Color.alpha(c1) * ir + Color.alpha(c2) * r).toInt(),
            (Color.red(c1) * ir + Color.red(c2) * r).toInt(),
            (Color.green(c1) * ir + Color.green(c2) * r).toInt(),
            (Color.blue(c1) * ir + Color.blue(c2) * r).toInt()
        )
    }

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
