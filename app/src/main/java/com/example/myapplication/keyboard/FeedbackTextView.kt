package com.example.myapplication.keyboard

import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.TextView

/** Shared feedback and hold-repeat for controls in the emoji browser. */
class FeedbackTextView(context: Context) : TextView(context) {
    init { isSoundEffectsEnabled = false; isHapticFeedbackEnabled = false }
    private var icon: android.graphics.drawable.Drawable? = null
    private var topIcon: android.graphics.drawable.Drawable? = null
    private var bottomIcon: android.graphics.drawable.Drawable? = null
    fun setIcons(main: Int, top: Int = 0, bottom: Int = 0) {
        icon = KeyboardIcons.drawable(context, main); topIcon = KeyboardIcons.drawable(context, top); bottomIcon = KeyboardIcons.drawable(context, bottom)
        if (icon != null) text = ""
        invalidate()
    }
    private var colors = KeyboardTheme()
    private var base = colors.background
    private var duration = com.example.myapplication.settings.DEFAULT_KEY_FEEDBACK_MILLIS
    private var glowStart = -1L
    private var opacity = 100
    private var highlightOpacity = 100
    private var highlightStyle = KeyHighlightStyle.FILL
    private val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val bounds = android.graphics.RectF()
    private var repeated = false
    private var cancelled = false
    private var repeatAction: (() -> Unit)? = null
    private val repeat = object : Runnable {
        override fun run() {
            if (!isPressed || cancelled) return
            repeated = true; repeatAction?.invoke(); flash()
            postDelayed(this, 65)
        }
    }
    fun style(theme: KeyboardTheme, background: Int, millis: Int, keyOpacity: Int = 100, highlight: Int = 100, mode: KeyHighlightStyle = KeyHighlightStyle.FILL) {
        colors = theme; base = background; duration = millis; opacity = keyOpacity; highlightOpacity = highlight; highlightStyle = mode
        glowStart = -1; setTextColor(theme.text); invalidate()
    }
    fun enableRepeat(action: () -> Unit) { repeatAction = action }
    fun flash() { glowStart = android.os.SystemClock.uptimeMillis(); invalidate() }
    override fun onDraw(canvas: Canvas) {
        val fade = PressFade.level(android.os.SystemClock.uptimeMillis(), glowStart, duration)
        val strength = if (isPressed) 1f else fade
        if (fade > 0) postInvalidateOnAnimation()
        val inside = if (highlightStyle == KeyHighlightStyle.FILL) strength else 0f
        val background = PressFade.surface(base, colors.pressed, colors.fadeColor, inside, opacity, highlightOpacity)
        canvas.drawColor(background)
        val textColor = PressFade.color(colors.text, colors.invertedText, inside)
        if (currentTextColor != textColor) setTextColor(textColor)
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        if (highlightStyle == KeyHighlightStyle.BORDER) {
            bounds.set(density, density, width - density, height - density)
            PressFade.drawBorder(canvas, borderPaint, bounds, 8 * density, density,
                PressFade.highlight(colors.pressed, colors.fadeColor, strength, highlightOpacity))
        }
        KeyboardIcons.draw(canvas, icon, width / 2f, height / 2f, minOf(22 * density, height * .5f), textColor)
        val hint = PressFade.color(colors.accent, colors.invertedText, inside)
        KeyboardIcons.draw(canvas, topIcon, width / 2f, 6 * density, 10 * density, hint)
        KeyboardIcons.draw(canvas, bottomIcon, width / 2f, height - 6 * density, 10 * density, hint)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (repeatAction == null) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { repeated = false; cancelled = false; isPressed = true; postDelayed(repeat, ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_MOVE -> if (event.x !in 0f..width.toFloat() || event.y !in 0f..height.toFloat()) {
                cancelled = true; isPressed = false; removeCallbacks(repeat)
            }
            MotionEvent.ACTION_UP -> { removeCallbacks(repeat); isPressed = false; if (!cancelled && !repeated) performClick(); if (!cancelled) flash() }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(repeat); cancelled = true; isPressed = false }
        }
        invalidate(); return true
    }
    override fun performClick(): Boolean = super.performClick()
    override fun onDetachedFromWindow() { removeCallbacks(repeat); isPressed = false; glowStart = -1; super.onDetachedFromWindow() }
}
