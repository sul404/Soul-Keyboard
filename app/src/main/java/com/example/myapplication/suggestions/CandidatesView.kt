package com.example.myapplication.suggestions

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.example.myapplication.keyboard.KeyboardTheme

class CandidatesView(context: Context) : LinearLayout(context) {
    internal val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val wordsScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(row, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }
    private val recent = TextView(context).apply {
        text = "—"
        gravity = Gravity.CENTER
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 12f
        setPadding(dp(6), 0, dp(6), 0)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }
    private var fontSize = 18f
    private var theme: KeyboardTheme? = null
    var onTranslate: () -> Unit = {}
    var translationEnabled = false
        set(value) { if (field != value) { field = value; shownWords = null; show(emptyList()) } }
    var onOpenEmoji: () -> Unit = {}
    var emojiMore = false
        set(value) { if (field != value) { field = value; shownWords = null; show(emptyList()) } }
    var onOpenDictionaries: () -> Unit = {}
    private var shownWords: List<String>? = null
    private var shownStatus = ""
    private var select: (String) -> Unit = {}
    private var pendingRender: Runnable? = null
    init {
        orientation = HORIZONTAL
        // This status stays on the physical right even on Arabic systems.
        layoutDirection = LAYOUT_DIRECTION_LTR
        addView(wordsScroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(recent, LayoutParams(dp(86), LayoutParams.MATCH_PARENT).apply { setMargins(dp(3), dp(4), dp(6), dp(4)) })
    }
    fun style(value: KeyboardTheme, size: Int) {
        if (theme != value || fontSize != size.toFloat()) shownWords = null
        if (theme != value) {
            recent.setTextColor(value.text)
            recent.background = GradientDrawable().apply {
                setColor(ColorUtils.blendARGB(value.background, value.key, .78f))
                setStroke(dp(1), ColorUtils.setAlphaComponent(value.text, 45))
                cornerRadius = dp(8).toFloat()
            }
        }
        theme = value
        fontSize = size.toFloat()
    }
    fun showRecent(value: String?) {
        recent.text = value ?: "—"
        recent.contentDescription = value
    }
    fun show(words: List<String>, status: String = "", onSelect: (String) -> Unit = {}) {
        pendingRender?.let(::removeCallbacks)
        pendingRender = null
        select = onSelect
        if (shownWords == words && shownStatus == status) return
        pendingRender = Runnable {
            pendingRender = null
            render(words, status)
        }.also { post(it) }
    }
    private fun render(words: List<String>, status: String) {
        shownWords = words.toList(); shownStatus = status
        row.removeAllViews()
        if (translationEnabled) row.addView(android.widget.ImageButton(context).apply {
            setImageResource(com.example.myapplication.R.drawable.ic_translate)
            imageTintList = android.content.res.ColorStateList.valueOf(theme?.suggestions ?: -1)
            background = null; contentDescription = "Translate sentence"; isSoundEffectsEnabled = false
            setPadding(8, 5, 8, 5); setOnClickListener { onTranslate() }
        }, LayoutParams(dp(40), -1))
        val items = if (emojiMore) listOf("More") else if (words.isEmpty() && status.isNotEmpty()) listOf(status) else words
        items.forEach { word ->
            row.addView(TextView(context).apply {
                text = word
                textSize = if (words.isEmpty()) minOf(fontSize, 14f) else fontSize
                setTextColor(theme?.suggestions ?: -1)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = if (emojiMore) Gravity.LEFT or Gravity.CENTER_VERTICAL else Gravity.CENTER
                setPadding(dp(10), 0, dp(10), 0)
                isClickable = true; isFocusable = true; isSoundEffectsEnabled = false
                setOnClickListener { if (emojiMore) onOpenEmoji() else if (words.isEmpty()) onOpenDictionaries() else select(word) }
                contentDescription = word
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, 1f))
        }
        wordsScroll.scrollTo(0, 0)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    override fun onDetachedFromWindow() {
        pendingRender?.let(::removeCallbacks)
        pendingRender = null
        super.onDetachedFromWindow()
    }
}
