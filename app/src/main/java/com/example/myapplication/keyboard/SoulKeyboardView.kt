package com.example.myapplication.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.example.myapplication.settings.KeyboardOptions
import kotlin.math.roundToInt

class SoulKeyboardView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {
    var onAction: (KeyAction) -> Unit = {}
    private var keyLayout = DefaultKeyboardLayouts.get("en")
    private var options = KeyboardOptions()
    private val touches = TouchTracker()
    private val holds = mutableMapOf<Int, Runnable>()
    private val held = mutableSetOf<Int>()
    private fun stopHold(id: Int) { holds.remove(id)?.let(::removeCallbacks) }
    private fun startHold(id: Int) {
        val key = touches.key(id) ?: return
        if (key.tap.type != ActionType.BACKSPACE && key.tap.type != ActionType.DELETE_WORD && key.tap.type != ActionType.SHIFT &&
            !(key.tap.type == ActionType.TEXT && key.tap.text == " ")) return
        val task = object : Runnable {
            override fun run() {
                if (!touches.stationary(id)) { stopHold(id); return }
                held += id
                flash(key.id)
                if (key.tap.type == ActionType.SHIFT) {
                    holds.remove(id); onAction(KeyAction(ActionType.CAPS_LOCK))
                } else {
                    onAction(key.tap)
                    if (holds[id] === this) postDelayed(this, if (key.tap.type == ActionType.DELETE_WORD) 120 else 65)
                }
            }
        }
        holds[id] = task
        postDelayed(task, android.view.ViewConfiguration.getLongPressTimeout().toLong())
    }
    private fun flash(id: String) {
        for (i in 0 until childCount) if (keyLayout.keys[i].id == id) (getChildAt(i) as SoulKeyView).flash(options.feedbackMillis)
    }

    var sharedBackground = false
    private val backdrop = ZoneBackdrop()
    init { isSoundEffectsEnabled = false; isHapticFeedbackEnabled = false; layoutDirection = LAYOUT_DIRECTION_LTR; setWillNotDraw(false) }
    private var glowingZone = -1
    private var zoneStarted = 0L
    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!sharedBackground) backdrop.draw(canvas, width, height)
    }
    private var zoneDirection = SwipeDirection.RIGHT
    private val arrowPath = android.graphics.Path().apply {
        moveTo(-18f, -7f); lineTo(2f, -7f); lineTo(2f, -15f)
        quadTo(2f, -18f, 5f, -15f); lineTo(20f, -2f)
        quadTo(22f, 0f, 20f, 2f); lineTo(5f, 15f)
        quadTo(2f, 18f, 2f, 15f); lineTo(2f, 7f); lineTo(-18f, 7f)
        quadTo(-21f, 7f, -21f, 4f); lineTo(-21f, -4f); quadTo(-21f, -7f, -18f, -7f); close()
    }
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (glowingZone < 0 || !options.zoneFeedback) return
        val level = PressFade.level(android.os.SystemClock.uptimeMillis(), zoneStarted, 450)
        if (level <= 0) { glowingZone = -1; return }
        val cols = options.columns
        val cx = ((glowingZone % cols) + .5f) * width / cols
        val upper = options.splitZones && glowingZone < cols
        val cy = if (!options.splitZones) height * .5f else if (upper) height * Gestures.TOP_FRACTION / 2 else height * (1 + Gestures.TOP_FRACTION) / 2
        zonePaint.shader = null; zonePaint.color = options.colors.text; zonePaint.alpha = (102 * level).toInt()
        canvas.save(); canvas.translate(cx, cy)
        val scale = resources.displayMetrics.density * minOf(1.2f, height / (160f * resources.displayMetrics.density))
        canvas.scale(if (zoneDirection == SwipeDirection.LEFT) -scale else scale, scale)
        canvas.drawPath(arrowPath, zonePaint); canvas.restore(); postInvalidateOnAnimation()
    }
    private fun flashZone(index: Int, direction: SwipeDirection) {
        if (!options.zoneFeedback) return
        glowingZone = index; zoneDirection = direction; zoneStarted = android.os.SystemClock.uptimeMillis(); invalidate()
    }
    private fun startSwipeRepeat(id: Int) {
        val action = touches.action(id) ?: return
        if (action.type !in listOf(ActionType.BACKSPACE, ActionType.DELETE_WORD) || holds.containsKey(id)) return
        val task = object : Runnable {
            var count = 0
            override fun run() {
                if (touches.action(id) != action) { stopHold(id); return }
                held += id
                if (touches.horizontal(id)) flashZone(touches.zoneIndex(id), touches.direction(id)!!) else touches.key(id)?.let { flash(it.id) }
                onAction(action); count++
                if (holds[id] === this) postDelayed(this, if (action.type == ActionType.DELETE_WORD) 120L else if (count > 8) 40L else 65L)
            }
        }
        holds[id] = task; postDelayed(task, 300)
    }

    private var renderedLocale: java.util.Locale? = null
    private var renderedEnter = ""
    fun renderLayout(value: KeyboardLayout, settings: KeyboardOptions, caps: Boolean = false, enterLabel: String = "↵", locale: java.util.Locale = java.util.Locale.ROOT) {
        if (childCount > 0 && keyLayout == value && options == settings && renderedLocale == locale && renderedEnter == enterLabel) { updateCaps(caps); return }
        renderedLocale = locale; renderedEnter = enterLabel
        cancelTouches()
        keyLayout = value; options = settings; backdrop.configure(settings)
        val theme = settings.colors
        setBackgroundColor(if (sharedBackground) android.graphics.Color.TRANSPARENT else theme.background)
        removeAllViews()
        value.keys.forEach { key ->
            addView(SoulKeyView(context, key, theme, caps, enterLabel, locale, settings.keyOpacity, settings.highlightOpacity).apply {
                setOnClickListener { flash(key.id); onAction(key.tap) }
                if (key.tap.type == ActionType.SHIFT) setOnLongClickListener { onAction(KeyAction(ActionType.CAPS_LOCK)); true }
            })
        }
        requestLayout()
    }

    fun updateCaps(caps: Boolean) {
        for (i in 0 until childCount) (getChildAt(i) as SoulKeyView).setCaps(caps)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = resolveSize(dp(250), heightMeasureSpec)
        setMeasuredDimension(width, height)
        keyLayout.keys.forEachIndexed { i, key ->
            getChildAt(i)?.measure(
                MeasureSpec.makeMeasureSpec((width * key.width / keyLayout.columns).roundToInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((height * key.height / keyLayout.rows).roundToInt().coerceAtLeast(1), MeasureSpec.EXACTLY))
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        keyLayout.keys.forEachIndexed { i, key ->
            val x = (width * key.x / keyLayout.columns).roundToInt()
            val y = (height * key.y / keyLayout.rows).roundToInt()
            getChildAt(i)?.let { it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight) }
        }
    }

    // Own all physical pointers. Children remain clickable for accessibility, but never
    // lose a tap to Android's button touch-slop cancellation or gaps in key backgrounds.
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        val threshold = dp(options.swipeDistance).toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) cancelTouches()
                touches.down(event.getPointerId(index), event.getX(index), event.getY(index),
                    width.toFloat(), height.toFloat(), keyLayout, options)
                startHold(event.getPointerId(index))
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) {
                val id = event.getPointerId(i)
                val stationary = touches.stationary(id)
                touches.move(id, event.getX(i), event.getY(i), threshold)
                if (stationary && !touches.stationary(id)) { stopHold(id); startSwipeRepeat(id) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(index)
                val key = touches.key(id)
                val suppress = id in held
                stopHold(id); held.remove(id)
                touches.move(id, event.getX(index), event.getY(index), threshold)
                val horizontal = touches.horizontal(id)
                val zoneIndex = touches.zoneIndex(id)
                val direction = touches.direction(id) ?: SwipeDirection.RIGHT
                val release = touches.up(id, event.getX(index), event.getY(index), threshold)
                val action = if (suppress) null else release
                if (action != null) { if (horizontal) flashZone(zoneIndex, direction) else if (key != null) flash(key.id) }
                updatePressed()
                // Release state before invoking the service, which may schedule a layout switch.
                if (action != null) onAction(action)
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelTouches()
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        updatePressed()
        return true
    }

    private fun updatePressed() {
        val active = touches.activeKeyIds
        for (i in 0 until childCount) getChildAt(i).isPressed = keyLayout.keys[i].id in active
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    fun cancelTouches() { glowingZone = -1; holds.values.forEach(::removeCallbacks); holds.clear(); held.clear(); touches.cancel(); updatePressed() }
    override fun onDetachedFromWindow() { cancelTouches(); super.onDetachedFromWindow() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}

// Keys are constructed from layout data, never inflated from XML.
@SuppressLint("ViewConstructor")
private class SoulKeyView(context: Context, val key: KeySpec, private val theme: KeyboardTheme,
    private var caps: Boolean, private val enterLabel: String, private val locale: java.util.Locale, private val opacity: Int, private val highlightOpacity: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val top = SwipeLabels.hint(key, key.up, locale)
    private val bottom = SwipeLabels.hint(key, key.down, locale)
    private val mainIcon = KeyboardIcons.drawable(context, KeyboardIcons.resource(key.tap.type, enterLabel))
    private val upIcon = KeyboardIcons.drawable(context, KeyboardIcons.resource(key.up.type))
    private val downIcon = KeyboardIcons.drawable(context, KeyboardIcons.resource(key.down.type))
    private val scale = resources.displayMetrics.density
    private var glowStart = -1L
    private var glowDuration = 0
    fun flash(duration: Int) {
        if (key.tap.type == ActionType.SHIFT) return
        glowStart = android.os.SystemClock.uptimeMillis(); glowDuration = duration
        invalidate()
    }
    override fun onDetachedFromWindow() { glowStart = -1; super.onDetachedFromWindow() }

    init {
        isClickable = true; isFocusable = true; isSoundEffectsEnabled = false; isHapticFeedbackEnabled = false
        contentDescription = (if (key.tap.type == ActionType.TEXT)
            if (key.tap.text == " ") "Space" else key.label else key.tap.type.title) +
            (if (top.isEmpty()) "" else ", up: " + top) + (if (bottom.isEmpty()) "" else ", down: " + bottom)
    }
    fun setCaps(value: Boolean) { caps = value; invalidate() }
    override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val fade = PressFade.level(android.os.SystemClock.uptimeMillis(), glowStart, glowDuration)
        val strength = if (isPressed || (key.tap.type == ActionType.SHIFT && caps)) 1f else fade
        if (fade > 0) postInvalidateOnAnimation()
        paint.color = PressFade.surface(theme.key, theme.pressed, theme.fadeColor, strength, opacity, highlightOpacity)
        canvas.drawRoundRect(2 * scale, 2 * scale, width - 2 * scale, height - 2 * scale, minOf(12 * scale, height * .24f), minOf(12 * scale, height * .24f), paint)
        paint.alpha = 255
        val label = when {
            key.tap.type == ActionType.LANGUAGE -> locale.language.uppercase(java.util.Locale.ROOT).take(2)
            key.tap.type == ActionType.ENTER -> enterLabel
            key.tap.type == ActionType.SHIFT -> "∧"
            caps && key.tap.type == ActionType.TEXT -> key.label.uppercase(locale)
            else -> key.label
        }
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textAlign = Paint.Align.CENTER
        paint.color = PressFade.color(theme.text, theme.invertedText, strength)
        val baseSize = if (label.length > 3) 14f else 21f
        paint.textSize = minOf(baseSize * scale, height * if (top.isNotEmpty() || bottom.isNotEmpty()) 0.40f else 0.55f)
        val available = (width - 8 * scale).coerceAtLeast(1f)
        if (paint.measureText(label) > available) paint.textSize *= available / paint.measureText(label)
        if (!KeyboardIcons.draw(canvas, mainIcon, width / 2f, height / 2f, minOf(23 * scale, height * .43f, width - 8 * scale), paint.color))
            canvas.drawText(label, width / 2f, height / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        paint.typeface = Typeface.DEFAULT
        paint.color = PressFade.color(theme.accent, theme.invertedText, strength)
        paint.textSize = minOf(10 * scale, height * 0.20f)
        fun drawHint(text: String, y: Float) {
            val short = if (text.length > 6) text.take(5) + "…" else text
            canvas.drawText(short, width / 2f, y, paint)
        }
        if (!KeyboardIcons.draw(canvas, upIcon, width / 2f, 8 * scale, minOf(12 * scale, height * .22f), paint.color) && top.isNotEmpty()) drawHint(top, 4 * scale - paint.ascent())
        if (!KeyboardIcons.draw(canvas, downIcon, width / 2f, height - 8 * scale, minOf(12 * scale, height * .22f), paint.color) && bottom.isNotEmpty()) drawHint(bottom, height - 5 * scale - paint.descent())
    }
}

