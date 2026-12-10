package com.example.myapplication.ime

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Size from the actual IME window; reserve only system insets not already consumed by its parent. */
class SafeKeyboardRoot(context: Context) : FrameLayout(context) {
    private var safe = Insets.NONE
    private var hand = "off"
    private var widthFraction = 1f
    private var handFraction = .5f
    init {
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            // Apply safe padding before the first measure, not only after first layout.
            val loc = IntArray(2); getLocationInWindow(loc)
            val parentWidth = rootView.width
            val left = (safe.left - loc[0]).coerceAtLeast(0)
            val right = if (parentWidth > 0 && width > 0) (safe.right - (parentWidth - loc[0] - width)).coerceAtLeast(0) else safe.right
            if (paddingLeft != left || paddingRight != right || paddingBottom != safe.bottom) setPadding(left, 0, right, safe.bottom)
            requestLayout()
            insets
        }
    }
    fun configure(mode: String, fraction: Float, oneHandFraction: Float) { hand = mode; widthFraction = fraction; handFraction = oneHandFraction; requestLayout() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); ViewCompat.requestApplyInsets(this) }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = (MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight).coerceAtLeast(1)
        val fraction = widthFraction * if (hand == "off") 1f else handFraction
        getChildAt(0)?.let { body ->
            val width = (available * fraction).toInt().coerceAtLeast(1)
            val gravity = when (hand) { "left" -> Gravity.LEFT; "right" -> Gravity.RIGHT; else -> Gravity.CENTER_HORIZONTAL }
            val lp = body.layoutParams as LayoutParams
            if (lp.width != width || lp.gravity != gravity) { lp.width = width; lp.gravity = gravity; body.layoutParams = lp }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val location = IntArray(2); getLocationInWindow(location)
        val left = (safe.left - location[0]).coerceIn(0, width / 3)
        val right = (safe.right - (rootView.width - location[0] - width)).coerceIn(0, width / 3)
        val bottom = (safe.bottom - (rootView.height - location[1] - height)).coerceAtLeast(0)
        if (paddingLeft != left || paddingRight != right || paddingBottom != bottom) {
            setPadding(left, 0, right, bottom)
            // A request made during layout can be deferred by the IME window.
            post { if (isAttachedToWindow) requestLayout() }
        }
    }
}
