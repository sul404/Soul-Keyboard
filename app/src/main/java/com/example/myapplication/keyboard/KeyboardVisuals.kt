package com.example.myapplication.keyboard

import android.graphics.*
import androidx.core.graphics.ColorUtils
import com.example.myapplication.settings.KeyboardOptions
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.cos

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

/** A single theme-colored gradient. Gestures do not affect its geometry or palette. */
internal class KeyboardBackdrop {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val matrix = Matrix()
    private var shader: LinearGradient? = null
    private var palette: Pair<Int, Int>? = null
    private var animated = false
    private var pulse = 0
    private var started = 0L
    private var from = Pose()
    private var to = Pose()

    private data class Pose(val x: Float = .43f, val y: Float = .5f, val angle: Float = 24f) {
        fun toward(other: Pose, amount: Float) = Pose(
            x + (other.x - x) * amount,
            y + (other.y - y) * amount,
            angle + (other.angle - angle) * amount,
        )
    }

    fun configure(options: KeyboardOptions) {
        val newPalette = if (options.showZones) options.colors.background to options.zoneColor else null
        val animate = options.animateGradient && newPalette != null &&
            (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled())
        if (animated != animate || palette != newPalette) {
            started = 0L
            pulse = 0
            to = Pose()
        }
        animated = animate
        if (palette == newPalette) return
        palette = newPalette
        shader = newPalette?.let { (background, base) ->
            val hsv = FloatArray(3)
            Color.colorToHSV(base, hsv)
            val value = hsv[2]
            fun tint(delta: Float): Int {
                hsv[2] = (value + delta).coerceIn(0f, 1f)
                return PressFade.color(background, Color.HSVToColor(hsv), .76f)
            }
            LinearGradient(-1f, 0f, 1f, 0f, intArrayOf(tint(-.10f), tint(.10f), tint(-.10f)), null, Shader.TileMode.CLAMP)
        }
        paint.shader = shader
    }

    fun typed(now: Long = android.os.SystemClock.uptimeMillis()): Boolean {
        if (!animated) return false
        from = pose(now)
        pulse = (pulse + 1) % 8
        val phase = pulse * (Math.PI.toFloat() / 4)
        to = Pose(.5f - .30f * cos(phase), .5f + .24f * sin(phase), 24f + 15f * sin(phase))
        started = now
        return true
    }

    private fun pose(now: Long): Pose {
        if (started == 0L || now - started >= 290) return to
        val t = ((now - started) / 290f).coerceIn(0f, 1f)
        return from.toward(to, t * t * (3 - 2 * t))
    }

    fun draw(canvas: Canvas, width: Int, height: Int, now: Long = android.os.SystemClock.uptimeMillis()): Boolean {
        val gradient = shader ?: return false
        if (width <= 0 || height <= 0) return false
        val current = pose(now)
        matrix.setScale(hypot(width.toFloat(), height.toFloat()) * .82f, 1f)
        matrix.postRotate(current.angle)
        matrix.postTranslate(width * current.x, height * current.y)
        gradient.setLocalMatrix(matrix)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        return started != 0L && now - started < 290
    }
}
