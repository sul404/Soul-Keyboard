package com.example.myapplication.keyboard

import android.content.Context
import android.graphics.Canvas
import android.view.View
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
    private val backdrop = KeyboardBackdrop()
    private val swipeFeedback = SwipeFeedback(context)
    private var options = KeyboardOptions()
    init { orientation = VERTICAL; setWillNotDraw(false) }

    fun style(options: KeyboardOptions) {
        this.options = options
        setBackgroundColor(options.colors.background)
        backdrop.configure(options)
        if (!options.zoneFeedback) swipeFeedback.clear()
        invalidate()
    }

    fun typed() { if (backdrop.typed()) invalidate() }

    fun showSwipe(source: View, cue: SwipeCue, action: ActionType) {
        if (!options.zoneFeedback) return
        // Both the letter view and the emoji panel are direct children of this backdrop.
        swipeFeedback.show(cue.copy(x = cue.x + source.left, y = cue.y + source.top), action)
        invalidate()
    }

    fun clearSwipe() { swipeFeedback.clear(); invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (backdrop.draw(canvas, width, height)) postInvalidateOnAnimation()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (swipeFeedback.draw(canvas, width, height, options.colors)) postInvalidateOnAnimation()
    }
}
