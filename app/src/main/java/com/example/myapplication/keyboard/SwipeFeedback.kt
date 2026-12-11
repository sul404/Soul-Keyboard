package com.example.myapplication.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import kotlin.math.roundToInt

/** The cue is anchored to the path of the gesture in its source view. */
data class SwipeCue(val x: Float, val y: Float, val direction: SwipeDirection)

internal class SwipeFeedback(context: Context) {
    private val density = context.resources.displayMetrics.density
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 3.1f
    }
    private val head = Path().apply { moveTo(-5f, -8f); lineTo(3f, 0f); lineTo(-5f, 8f) }
    private var cue: SwipeCue? = null
    private var started = 0L

    fun show(gesture: SwipeCue) {
        cue = gesture
        started = SystemClock.uptimeMillis()
    }

    fun clear() { cue = null }

    /** Returns true as long as another frame is needed. */
    fun draw(canvas: Canvas, width: Int, height: Int, theme: KeyboardTheme): Boolean {
        val gesture = cue ?: return false
        val elapsed = (SystemClock.uptimeMillis() - started).coerceAtLeast(0)
        if (elapsed >= 400 || width <= 0 || height <= 0) { clear(); return false }
        val scale = minOf(density, width / 100f, height / 54f)
        val x = gesture.x.coerceIn(20 * scale, width - 20 * scale)
        val y = gesture.y.coerceIn(12 * scale, height - 12 * scale)

        val t = elapsed / 400f
        val angle = when (gesture.direction) {
            SwipeDirection.RIGHT -> 0f
            SwipeDirection.DOWN -> 90f
            SwipeDirection.LEFT -> 180f
            SwipeDirection.UP -> 270f
        }
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angle)
        canvas.scale(scale, scale)
        canvas.translate(-4 + 16 * easeOut(t), 0f)
        stroke.color = theme.text
        for (i in 3 downTo 0) {
            val opacity = when (i) { 0 -> 244; 1 -> 125; 2 -> 65; else -> 33 }
            stroke.alpha = (opacity * envelope(t, if (i == 0) .18f else .28f)).roundToInt()
            canvas.save()
            canvas.translate(8f - i * 11f, 0f)
            canvas.drawPath(head, stroke)
            canvas.restore()
        }
        canvas.restore()
        return true
    }

    private fun envelope(t: Float, attack: Float): Float {
        if (t < attack) return easeOut(t / attack)
        val tail = (1 - t) / (1 - attack)
        return tail * tail
    }

    private fun easeOut(t: Float): Float {
        val remaining = 1 - t
        return 1 - remaining * remaining * remaining
    }
}
