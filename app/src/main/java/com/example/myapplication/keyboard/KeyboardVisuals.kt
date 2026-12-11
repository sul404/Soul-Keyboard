package com.example.myapplication.keyboard

import android.graphics.*
import androidx.core.graphics.ColorUtils
import com.example.myapplication.settings.KeyboardOptions

enum class KeyHighlightStyle { FILL, BORDER }

object PressFade {
    fun keyCorner(height: Int, density: Float) = minOf(12 * density, height * .24f)
    fun surface(base: Int, pressed: Int, fade: Int, strength: Float, keyOpacity: Int, highlightOpacity: Int): Int {
        val resting = ColorUtils.setAlphaComponent(base, Color.alpha(base) * keyOpacity / 100)
        return ColorUtils.compositeColors(highlight(pressed, fade, strength, highlightOpacity), resting)
    }

    fun highlight(pressed: Int, fade: Int, strength: Float, opacity: Int): Int {
        val glow = if (strength > .6f) color(fade, pressed, (strength - .6f) / .4f) else fade
        return ColorUtils.setAlphaComponent(glow, (255 * strength * opacity / 100).toInt().coerceIn(0, 255))
    }

    fun drawBorder(canvas: Canvas, paint: Paint, rect: RectF, radius: Float, density: Float, color: Int) {
        val stroke = 1.6f * density
        if (Color.alpha(color) == 0 || rect.width() <= stroke || rect.height() <= stroke) return
        val inset = stroke / 2
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = color
        val corner = (radius - inset).coerceAtLeast(0f)
        canvas.drawRoundRect(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset, corner, corner, paint)
        paint.style = Paint.Style.FILL
    }
    fun level(now: Long, started: Long, duration: Int): Float {
        if (started < 0 || duration <= 0) return 0f
        val t = ((now - started).toFloat() / duration).coerceIn(0f, 1f)
        return 1f - t * t * (3f - 2f * t)
    }
    fun keyColor(base: Int, pressed: Int, fade: Int, strength: Float): Int {
        if (strength >= 1f) return pressed
        if (strength <= 0f) return base
        if (pressed == fade) return color(base, pressed, strength)
        return if (strength > .6f) color(fade, pressed, (strength - .6f) / .4f)
            else color(base, fade, strength / .6f)
    }
    fun color(from: Int, to: Int, level: Float) = ColorUtils.blendARGB(from, to, level.coerceIn(0f, 1f))
}

object KeyboardGeometry {
    fun bottomGap(height: Int, quarters: Int) = height * quarters / 16
    fun total(height: Int, quarters: Int, suggestions: Int) = height + bottomGap(height, quarters) + suggestions
}

/** Fixed light pools breathe in place; only their intensity changes during typing. */
internal class KeyboardBackdrop {
    private val basePaint = Paint(Paint.DITHER_FLAG)
    private val lightPaint = Paint(Paint.DITHER_FLAG)
    private var palette: Pair<Int, Int>? = null
    private var animated = false
    private var widthCache = 0
    private var heightCache = 0
    private var leftLight: Shader? = null
    private var rightLight: Shader? = null
    private var started = 0L
    private var from = .30f
    private var to = .30f

    fun configure(options: KeyboardOptions) {
        val next = if (options.showZones) options.colors.background to options.zoneColor else null
        val animate = options.animateGradient && next != null &&
            (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled())
        if (palette != next) {
            widthCache = 0
            heightCache = 0
        }
        if (animated != animate || palette != next) {
            started = 0
            to = .30f
        }
        palette = next
        animated = animate
    }

    fun typed(now: Long = android.os.SystemClock.uptimeMillis()): Boolean {
        if (!animated || (started != 0L && now - started < DURATION)) return false
        from = to
        to = if (to < .5f) .70f else .30f
        started = now
        return true
    }

    fun draw(canvas: Canvas, width: Int, height: Int, now: Long = android.os.SystemClock.uptimeMillis()): Boolean {
        val (background, base) = palette ?: return false
        if (width <= 0 || height <= 0) return false
        if (width != widthCache || height != heightCache) {
            widthCache = width
            heightCache = height
            val hsv = FloatArray(3)
            Color.colorToHSV(base, hsv)
            val brightness = hsv[2]
            fun tint(delta: Float): Int {
                hsv[2] = (brightness + delta).coerceIn(0f, 1f)
                return PressFade.color(background, Color.HSVToColor(hsv), .72f)
            }
            basePaint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                PressFade.color(background, tint(.025f), .92f),
                PressFade.color(background, tint(-.07f), .32f), Shader.TileMode.CLAMP)
            val light = tint(.145f)
            val transparent = ColorUtils.setAlphaComponent(light, 0)
            val radius = maxOf(width * .68f, height * .9f)
            leftLight = RadialGradient(width * .24f, height * .26f, radius, light, transparent, Shader.TileMode.CLAMP)
            rightLight = RadialGradient(width * .82f, height * .68f, radius, light, transparent, Shader.TileMode.CLAMP)
        }
        val fraction = if (started == 0L) 1f else ((now - started) / DURATION.toFloat()).coerceIn(0f, 1f)
        val mix = from + (to - from) * fraction * fraction * (3 - 2 * fraction)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), basePaint)
        lightPaint.shader = leftLight
        lightPaint.alpha = (65 + 125 * (1 - mix)).toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), lightPaint)
        lightPaint.shader = rightLight
        lightPaint.alpha = (65 + 125 * mix).toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), lightPaint)
        return fraction < 1
    }

    private companion object { const val DURATION = 950L }
}
