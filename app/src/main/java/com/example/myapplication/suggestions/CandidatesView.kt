package com.example.myapplication.suggestions

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.myapplication.keyboard.KeyboardTheme

class CandidatesView(context: Context) : HorizontalScrollView(context) {
    private val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private var fontSize = 18f
    private var theme: KeyboardTheme? = null
    var onTranslate: () -> Unit = {}
    var translationEnabled = false
        set(value) { if (field != value) { field = value; shownWords = null }; show(emptyList()) }
    var onOpenEmoji: () -> Unit = {}
    var emojiMore = false
        set(value) { if (field != value) { field = value; shownWords = null }; show(emptyList()) }
    var onOpenDictionaries: () -> Unit = {}
    private var shownWords: List<String>? = null
    private var shownStatus = ""
    private var select: (String) -> Unit = {}
    private var pendingRender: Runnable? = null
    init {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }
    fun style(value: KeyboardTheme, size: Int) { if (theme != value || fontSize != size.toFloat()) shownWords = null; theme = value; fontSize = size.toFloat(); setBackgroundColor(android.graphics.Color.TRANSPARENT) }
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
        }, LinearLayout.LayoutParams((40 * resources.displayMetrics.density).toInt(), -1))
        val items = if (emojiMore) listOf("More") else if (words.isEmpty() && status.isNotEmpty()) listOf(status) else words
        items.forEach { word ->
            row.addView(TextView(context).apply {
                text = word
                textSize = if (words.isEmpty()) minOf(fontSize, 14f) else fontSize
                setTextColor(theme?.suggestions ?: -1)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = if (emojiMore) Gravity.LEFT or Gravity.CENTER_VERTICAL else Gravity.CENTER
                val padding = (12 * resources.displayMetrics.density).toInt()
                setPadding(padding, 0, padding, 0)
                isClickable = true; isFocusable = true; isSoundEffectsEnabled = false
                setOnClickListener { if (emojiMore) onOpenEmoji() else if (words.isEmpty()) onOpenDictionaries() else select(word) }
                contentDescription = word
            }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, 1f))
        }
        scrollTo(0, 0)
    }
    override fun onDetachedFromWindow() {
        pendingRender?.let(::removeCallbacks)
        pendingRender = null
        super.onDetachedFromWindow()
    }
}

