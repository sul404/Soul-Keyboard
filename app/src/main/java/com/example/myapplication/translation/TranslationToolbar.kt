package com.example.myapplication.translation

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.ImageButton
import android.widget.LinearLayout
import com.example.myapplication.keyboard.KeyboardTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Draw progress over the existing controls without resizing the keyboard or blocking edits. */
internal class TranslationToolbar(
    context: Context,
    theme: KeyboardTheme,
    private val field: View
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        strokeCap = Paint.Cap.ROUND
        color = theme.text
    }
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val clear = theme.text and 0x00ffffff
        shader = LinearGradient(-1f, 0f, 1f, 0f,
            intArrayOf(clear, theme.accent, theme.text, theme.accent, clear),
            null, Shader.TileMode.CLAMP)
        alpha = 205
    }
    private var action: ImageButton? = null
    private var originalLabel: CharSequence? = null
    private var phase = 0f
    private var showing = false
    private val animation = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedFraction
            invalidate()
        }
    }
    private val reveal = Runnable {
        val button = action ?: return@Runnable
        if (!isAttachedToWindow || !isShown || windowVisibility != VISIBLE) return@Runnable
        showing = true
        button.imageAlpha = 0
        val motion = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
            else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        phase = if (motion) 0f else 0.5f
        if (motion) animation.start()
        invalidate()
    }

    fun beginLoading(button: ImageButton, label: String) {
        endLoading()
        action = button
        originalLabel = button.contentDescription
        button.contentDescription = label
        // Only delay painting. Cached or local answers can appear immediately.
        if (isAttachedToWindow && isShown) postDelayed(reveal, 150L)
    }

    fun endLoading() {
        val button = action ?: return
        hideProgress()
        button.contentDescription = originalLabel
        originalLabel = null
        action = null
    }

    private fun hideProgress() {
        removeCallbacks(reveal)
        if (!showing) return
        showing = false
        animation.cancel()
        action?.imageAlpha = 255
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (action == null) return
        hideProgress()
        if (isVisible) postDelayed(reveal, 150L)
    }

    override fun onDetachedFromWindow() {
        hideProgress()
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!showing) return
        val button = action ?: return
        val x = (button.left + button.right) * 0.5f
        val y = (button.top + button.bottom) * 0.5f
        val r = minOf(8f * density, minOf(button.width, button.height) * 0.33f)
        val angle = phase * 2 * PI
        val sweep = 148f - 86f * cos(angle).toFloat()
        val head = phase * 360f - 90f
        ring.alpha = 45
        canvas.drawCircle(x, y, r, ring)
        ring.alpha = 255
        canvas.drawArc(x - r, y - r, x + r, y + r, head - sweep, sweep, false, ring)
        canvas.drawPoint(x + r * sin(angle).toFloat(), y - r * cos(angle).toFloat(), ring)

        val span = field.width - 20f * density
        if (span <= 0f) return
        val left = field.left + 10f * density
        val half = span * 0.28f
        val t = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - phase else phase
        val center = left - half + (span + 2f * half) * t
        val bottom = field.bottom - density
        val saved = canvas.save()
        canvas.clipRect(left, field.top.toFloat(), left + span, bottom)
        canvas.translate(center, bottom)
        canvas.scale(half, 1f)
        canvas.drawRect(-1f, -1.5f * density, 1f, 0f, light)
        canvas.restoreToCount(saved)
    }
}
