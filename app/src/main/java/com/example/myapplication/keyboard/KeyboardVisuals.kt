package com.example.myapplication.keyboard

import android.graphics.*
import androidx.core.graphics.ColorUtils
import com.example.myapplication.settings.KeyboardOptions
import kotlin.math.floor

object PressFade {
    fun surface(base: Int, pressed: Int, fade: Int, strength: Float, keyOpacity: Int, highlightOpacity: Int): Int {
        val resting = ColorUtils.setAlphaComponent(base, Color.alpha(base) * keyOpacity / 100)
        val glow = if (strength > .6f) color(fade, pressed, (strength - .6f) / .4f) else fade
        return ColorUtils.compositeColors(ColorUtils.setAlphaComponent(glow,
            (255 * strength * highlightOpacity / 100).toInt().coerceIn(0, 255)), resting)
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

/** Cached low-resolution gradient, filtered when scaled; never sharp zone separators. */
class ZoneBackdrop {
    private var options: KeyboardOptions? = null
    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun configure(value: KeyboardOptions) {
        val previous = options
        options = value
        if (previous?.showZones == value.showZones && previous.columns == value.columns && previous.splitZones == value.splitZones &&
            previous.zoneColor == value.zoneColor && previous.colors.background == value.colors.background) return
        bitmap?.recycle(); bitmap = null
        if (!value.showZones) return
        val columns = value.columns; val rows = if (value.splitZones) 2 else 1
        val shades = colors(value.zoneColor, columns * rows)
        fun coordinate(t: Float, count: Int): Pair<Int, Float> {
            val position = (t * count - .5f).coerceIn(0f, count - 1f)
            val index = floor(position).toInt()
            val f = position - index
            return index to f * f * (3 - 2 * f)
        }
        bitmap = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) for (x in 0 until width) {
                val (col, tx) = coordinate(x.toFloat() / (width - 1), columns)
                val (row, ty) = coordinate((y.toFloat() / (height - 1)).let { if (it < Gestures.TOP_FRACTION) it * .5f / Gestures.TOP_FRACTION else .5f + (it - Gestures.TOP_FRACTION) * .5f / (1f - Gestures.TOP_FRACTION) }, rows)
                val right = (col + 1).coerceAtMost(columns - 1); val lower = (row + 1).coerceAtMost(rows - 1)
                val topColor = PressFade.color(shades[row * columns + col], shades[row * columns + right], tx)
                val bottomColor = PressFade.color(shades[lower * columns + col], shades[lower * columns + right], tx)
                setPixel(x, y, PressFade.color(value.colors.background, PressFade.color(topColor, bottomColor, ty), .72f))
            }
        }
    }
    fun draw(canvas: Canvas, width: Int, height: Int) {
        bitmap?.let { canvas.drawBitmap(it, null, Rect(0, 0, width, height), paint) }
    }
    companion object {
        fun colors(color: Int, count: Int): List<Int> {
            val hsv = FloatArray(3); Color.colorToHSV(color, hsv)
            return List(count) { index ->
                val fraction = if (count == 1) .5f else index.toFloat() / (count - 1)
                Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], (hsv[2] + (fraction - .5f) * .16f).coerceIn(0f, 1f)))
            }
        }
    }
}
