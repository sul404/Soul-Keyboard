package com.example.myapplication.keyboard

import android.content.Context
import android.graphics.Canvas
import android.widget.LinearLayout
import com.example.myapplication.settings.KeyboardOptions

/** One backdrop across candidates, keyboard pages and bottom padding. */
class KeyboardPanel(context: Context) : LinearLayout(context) {
    private val clipping = android.graphics.Path()
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        clipping.reset()
        val radius = 18 * resources.displayMetrics.density
        clipping.addRoundRect(android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, android.graphics.Path.Direction.CW)
    }
    override fun draw(canvas: Canvas) {
        val count = canvas.save(); canvas.clipPath(clipping); super.draw(canvas); canvas.restoreToCount(count)
    }
    private val zones = ZoneBackdrop()
    init { orientation = VERTICAL; setWillNotDraw(false) }
    fun style(options: KeyboardOptions) { setBackgroundColor(options.colors.background); zones.configure(options); invalidate() }
    override fun onDraw(canvas: Canvas) { super.onDraw(canvas); zones.draw(canvas, width, height) }
}
