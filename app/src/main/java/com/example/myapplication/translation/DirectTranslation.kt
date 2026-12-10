package com.example.myapplication.translation

import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

/** Owns only the composing sentence, never the rest of the application's text. */
class DirectTranslation(private val connection: () -> InputConnection?) {
    private var editor: InputConnection? = null
    private var anchor = -1
    private var shown = ""
    private var active = false
    private var pendingSelection: Pair<Int, Int>? = null
    fun begin() {
        val c = connection() ?: return
        editor = c
        pendingSelection = c.getExtractedText(ExtractedTextRequest(), 0)?.let {
            (it.startOffset + it.selectionStart) to (it.startOffset + it.selectionEnd)
        }
    }
    private val expectedEnds = ArrayDeque<Int>()
    fun publish(value: String): Boolean {
        if (!active && value.isEmpty()) return true
        val c = connection() ?: return false
        if (active) {
            if (c !== editor || !c.getSelectedText(0).isNullOrEmpty()) return false
            val snapshot = c.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = 2048 }, 0)
            if (snapshot != null && anchor >= 0 && (snapshot.startOffset + snapshot.selectionStart != anchor + shown.length || snapshot.selectionStart != snapshot.selectionEnd)) return false
            if (shown.isNotEmpty() && c.getTextBeforeCursor(shown.length, 0)?.toString() != shown) return false
        } else {
            if (editor != null && c !== editor) return false
            val pending = pendingSelection
            val current = c.getExtractedText(ExtractedTextRequest(), 0)
            if (pending != null && current != null && pending !=
                ((current.startOffset + current.selectionStart) to (current.startOffset + current.selectionEnd))) return false
            c.finishComposingText()
            val snapshot = c.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = 2048 }, 0)
            anchor = snapshot?.let { it.startOffset + minOf(it.selectionStart, it.selectionEnd) } ?: -1
            editor = c
        }
        if (!c.setComposingText(value, 1)) return false
        shown = value; active = true
        if (anchor >= 0) { expectedEnds.addLast(anchor + value.length); while (expectedEnds.size > 32) expectedEnds.removeFirst() }
        return true
    }
    fun selection(start: Int, end: Int): Boolean {
        if (!active) return pendingSelection?.let { it == (start to end) } ?: true
        if (!active || anchor < 0) return true
        if (start != end) return false
        val index = expectedEnds.indexOf(start)
        if (index >= 0) { repeat(index + 1) { expectedEnds.removeFirst() }; return true }
        return start == anchor + shown.length
    }
    fun finish() { if (active) editor?.finishComposingText(); active = false; editor = null; pendingSelection = null; anchor = -1; shown = ""; expectedEnds.clear() }
}
