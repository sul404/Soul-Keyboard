package com.example.myapplication.emoji

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import com.example.myapplication.keyboard.ActionType
import com.example.myapplication.keyboard.Gestures
import com.example.myapplication.keyboard.KeyAction
import com.example.myapplication.keyboard.SwipeCue
import com.example.myapplication.keyboard.SwipeDirection
import com.example.myapplication.keyboard.ZoneActions
import com.example.myapplication.settings.KeyboardOptions
import kotlin.math.roundToInt

/** Keeps the same gesture surface while the emoji catalog loads or refreshes. */
internal class EmojiSwipePanel(
    context: Context,
    private val options: KeyboardOptions,
    private val onSwipe: (SwipeCue, KeyAction) -> Unit,
) : FrameLayout(context) {
    private val threshold = (options.swipeDistance * resources.displayMetrics.density).roundToInt().toFloat()
    private var startX = 0f
    private var startY = 0f
    private var zone: ZoneActions? = null
    private var bottomSwipe: EmojiBrowserView.BottomSwipe? = null
    private var claimed: KeyAction? = null
    private var claimedDirection = SwipeDirection.RIGHT

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                claimed = null
                val browser = getChildAt(0) as? EmojiBrowserView
                bottomSwipe = browser?.bottomSwipeAt(startX, startY)
                val tabHeight = browser?.categoryStripHeight ?: 0
                zone = if (startY < tabHeight) null else options.zones.getOrNull(
                    Gestures.zone(startX, startY, width.toFloat(), height.toFloat(), options.columns, options.splitZones)
                )
                if (bottomSwipe?.space == true) zone = options.spaceSwipes
            }
            MotionEvent.ACTION_POINTER_DOWN -> { zone = null; bottomSwipe = null }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val direction = zone?.let { Gestures.direction(event.x - startX, event.y - startY, threshold) }
                if (direction != null) {
                    claimedDirection = direction
                    claimed = when (direction) {
                        SwipeDirection.LEFT, SwipeDirection.RIGHT -> zone?.single(direction)
                        SwipeDirection.UP -> bottomSwipe?.up
                        SwipeDirection.DOWN -> bottomSwipe?.down
                    }?.takeUnless { it.type == ActionType.NONE }
                    zone = null
                    if (claimed != null) {
                        // End the grid tap or bottom-key hold before consuming the swipe.
                        val cancel = MotionEvent.obtain(event)
                        cancel.action = MotionEvent.ACTION_CANCEL
                        super.dispatchTouchEvent(cancel)
                        cancel.recycle()
                    }
                }
            }
        }
        val swipe = claimed
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            zone = null
            claimed = null
            if (event.actionMasked == MotionEvent.ACTION_UP && swipe != null) {
                val key = bottomSwipe
                val cue = if (key != null && (key.space || !claimedDirection.horizontal)) SwipeCue(key.x, key.y, claimedDirection)
                    else SwipeCue((startX + event.x) / 2, (startY + event.y) / 2, claimedDirection)
                onSwipe(cue, swipe)
            }
            bottomSwipe = null
        }
        return swipe != null || super.dispatchTouchEvent(event) || zone != null
    }
}
