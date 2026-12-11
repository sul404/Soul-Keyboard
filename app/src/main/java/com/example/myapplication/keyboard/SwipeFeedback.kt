package com.example.myapplication.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import com.example.myapplication.settings.SettingsStrings
import kotlin.math.roundToInt

/** The cue is anchored to the path of the gesture in its source view. */
data class SwipeCue(val x: Float, val y: Float, val direction: SwipeDirection)

internal class SwipeFeedback(context: Context) {
    private val context = context
    private val density = context.resources.displayMetrics.density
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 3.1f
    }
    private val head = Path().apply { moveTo(-5f, -8f); lineTo(3f, 0f); lineTo(-5f, 8f) }
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 12 * density
        textAlign = Paint.Align.CENTER
    }
    private var cue: SwipeCue? = null
    private var label = ""
    private var fittedLabel = ""
    private var fittedWidth = 0
    private var started = 0L

    fun show(gesture: SwipeCue, action: ActionType) {
        if (action == ActionType.NONE) return
        cue = gesture
        started = SystemClock.uptimeMillis()
        label = SettingsStrings.text(context, action.title, context.resources.configuration.locales[0].language)
        fittedWidth = 0
    }

    fun clear() { cue = null }

    /** Returns true as long as another frame is needed. */
    fun draw(canvas: Canvas, width: Int, height: Int, theme: KeyboardTheme): Boolean {
        val gesture = cue ?: return false
        val elapsed = (SystemClock.uptimeMillis() - started).coerceAtLeast(0)
        if (elapsed >= 570 || width <= 0 || height <= 0) { clear(); return false }
        val scale = minOf(density, width / 100f, height / 54f)
        val x = gesture.x.coerceIn(20 * scale, width - 20 * scale)
        val y = gesture.y.coerceIn(12 * scale, height - 12 * scale)

        if (elapsed < 400) {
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
        }

        val labelOpacity = minOf((elapsed / 55f).coerceIn(0f, 1f), ((570 - elapsed) / 190f).coerceIn(0f, 1f))
        val sidePadding = 8 * density
        if (fittedWidth != width) {
            fittedLabel = TextUtils.ellipsize(label, text, (width - 4 * sidePadding).coerceAtLeast(1f), TextUtils.TruncateAt.END).toString()
            fittedWidth = width
        }
        val halfWidth = (text.measureText(fittedLabel) / 2 + sidePadding).coerceAtMost(width / 2f)
        val halfHeight = ((text.descent() - text.ascent()) / 2 + 4 * density).coerceAtMost(height / 2f)
        val labelX = x.coerceIn(halfWidth, width - halfWidth)
        val separation = 18 * scale + halfHeight
        val labelY = (if (y + separation + halfHeight <= height) y + separation else y - separation)
            .coerceIn(halfHeight, height - halfHeight)
        pill.color = theme.background
        pill.alpha = (230 * labelOpacity).roundToInt()
        canvas.drawRoundRect(labelX - halfWidth, labelY - halfHeight, labelX + halfWidth, labelY + halfHeight, halfHeight, halfHeight, pill)
        text.color = theme.text
        text.alpha = (255 * labelOpacity).roundToInt()
        canvas.drawText(fittedLabel, labelX, labelY - (text.ascent() + text.descent()) / 2, text)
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
