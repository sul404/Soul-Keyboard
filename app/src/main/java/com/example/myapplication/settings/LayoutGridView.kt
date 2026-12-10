package com.example.myapplication.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.example.myapplication.keyboard.*

/** One touch owner for the editor. Moving key children cannot consume the release event. */
class LayoutGridView(context: Context) : View(context) {
    private var layout = DefaultKeyboardLayouts.get("en")
    var swapMode = true
    private var preview: KeyboardLayout? = null
    private var lastDestination: Pair<Int, Int>? = null
    var onEdit: (KeySpec) -> Unit = {}
    var onDrop: (String, Float, Float) -> Unit = { _, _, _ -> }
    private val animated = mutableMapOf<String, android.graphics.RectF>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var selected: KeySpec? = null
    private var dragging = false
    private var startX = 0f; private var startY = 0f
    private var currentX = 0f; private var currentY = 0f
    private val hold = Runnable { if (selected != null) { dragging = true; parent?.requestDisallowInterceptTouchEvent(true); invalidate() } }
    init { isClickable = true; contentDescription = "Layout grid. Tap to edit; hold and drag to swap keys." }
    private var theme = KeyboardTheme()
    fun bind(value: KeyboardLayout, colors: KeyboardTheme = KeyboardTheme()) { layout = value; theme = colors; invalidate() }
    private val icons = mutableMapOf<Int, android.graphics.drawable.Drawable?>()
    override fun onDraw(canvas: Canvas) {
        val drawing = preview ?: layout
        val cell = width / drawing.columns; val rowHeight = height / drawing.rows
        paint.strokeWidth = resources.displayMetrics.density
        for (row in 0 until drawing.rows.toInt()) {
            val grid = drawing.row(row); val left = grid.start(layout.columns) * cell
            paint.color = theme.accent
            for (i in 0..grid.cells) canvas.drawLine(left + i * cell, row * rowHeight, left + i * cell, (row + 1) * rowHeight, paint)
            canvas.drawLine(left, row * rowHeight, left + grid.cells * cell, row * rowHeight, paint)
            canvas.drawLine(left, (row + 1) * rowHeight, left + grid.cells * cell, (row + 1) * rowHeight, paint)
        }
        fun drawKey(key: KeySpec, moving: Boolean) {
            val targetX = key.x * cell + if (moving) currentX - startX else 0f
            val targetY = key.y * rowHeight + if (moving) currentY - startY else 0f
            val point = animated.getOrPut(key.id) { android.graphics.RectF(targetX, targetY, 0f, 0f) }
            if (dragging && !moving) {
                point.left += (targetX - point.left) * .4f; point.top += (targetY - point.top) * .4f
                if (kotlin.math.abs(targetX-point.left) + kotlin.math.abs(targetY-point.top) > .5f) postInvalidateOnAnimation()
            } else { point.left = targetX; point.top = targetY }
            val x = point.left; val y = point.top
            val pad = resources.displayMetrics.density * 2
            paint.color = if (moving) theme.pressed else theme.key
            canvas.drawRoundRect(x + pad, y + pad, x + cell * key.width - pad, y + rowHeight - pad, 6 * pad, 6 * pad, paint)
            paint.color = if (moving) theme.invertedText else theme.text; paint.textAlign = Paint.Align.CENTER
            paint.textSize = minOf(16 * resources.displayMetrics.scaledDensity, rowHeight * .4f)
            val available = (cell * key.width - 4 * pad).coerceAtLeast(1f)
            if (paint.measureText(key.label) > available) paint.textSize *= available / paint.measureText(key.label)
            val resource = com.example.myapplication.keyboard.KeyboardIcons.resource(key.tap.type)
            val icon = icons.getOrPut(resource) { com.example.myapplication.keyboard.KeyboardIcons.drawable(context, resource) }
            if (!com.example.myapplication.keyboard.KeyboardIcons.draw(canvas, icon, x + cell * key.width / 2, y + rowHeight / 2, minOf(22 * resources.displayMetrics.density, rowHeight * .5f), paint.color))
                canvas.drawText(key.label, x + cell * key.width / 2, y + rowHeight / 2 - (paint.ascent() + paint.descent()) / 2, paint)
        }
        drawing.keys.filterNot { dragging && it.id == selected?.id }.forEach { drawKey(it, false) }
        if (dragging) selected?.let {
            paint.color = theme.accent; paint.alpha = 90
            preview?.keys?.firstOrNull { key -> key.id == it.id }?.let { target -> canvas.drawRoundRect(target.x*cell, target.y*rowHeight, (target.x+target.width)*cell, (target.y+1)*rowHeight, 6f,6f,paint) }
            paint.alpha = 220; drawKey(it, true); paint.alpha = 255
        }
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                reset()
                startX = event.x; startY = event.y; currentX = event.x; currentY = event.y
                selected = layout.keys.firstOrNull { event.x / width * layout.columns >= it.x && event.x / width * layout.columns < it.x + it.width &&
                    event.y / height * layout.rows >= it.y && event.y / height * layout.rows < it.y + 1 }
                if (selected != null) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                currentX = event.x; currentY = event.y
                if (!dragging && (kotlin.math.abs(currentX - startX) > ViewConfiguration.get(context).scaledTouchSlop ||
                    kotlin.math.abs(currentY - startY) > ViewConfiguration.get(context).scaledTouchSlop)) {
                    // Immediate movement also drags; no dead gesture between tap and long press.
                    removeCallbacks(hold); dragging = selected != null
                }
                if (dragging) {
                    val x = currentX / width * layout.columns; val y = currentY / height * layout.rows
                    val destination = (x * 8).toInt() to (y * 4).toInt()
                    if (lastDestination != destination) { lastDestination = destination; preview = selected?.let { GridEditing.place(layout, it.id, x, y, swapMode) } }
                }
                postInvalidateOnAnimation()
            }
            MotionEvent.ACTION_UP -> {
                val key = selected; val moved = dragging
                val x = event.x / width * layout.columns; val y = event.y / height * layout.rows
                reset()
                if (key != null) { if (moved) onDrop(key.id, x, y) else { performClick(); onEdit(key) } }
            }
            MotionEvent.ACTION_CANCEL -> reset()
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    private fun reset() { preview = null; lastDestination = null; removeCallbacks(hold); selected = null; dragging = false; parent?.requestDisallowInterceptTouchEvent(false); invalidate() }
    override fun onDetachedFromWindow() { reset(); super.onDetachedFromWindow() }
}
