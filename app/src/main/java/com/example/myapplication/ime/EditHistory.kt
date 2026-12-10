package com.example.myapplication.ime

import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

/** Five bounded, in-memory edits for the current editor only. Never persists text. */
class EditHistory {
    private data class State(val text: String, val start: Int, val end: Int)
    private data class Edit(val before: State, val after: State)
    private val undo = ArrayDeque<Edit>()
    private val redo = ArrayDeque<Edit>()
    private var cached: State? = null
    private val expectedSelections = ArrayDeque<Pair<Int, Int>>()
    fun clear() { undo.clear(); redo.clear(); cached = null; expectedSelections.clear() }
    fun selection(start: Int, end: Int) {
        val pair = start to end
        val index = expectedSelections.indexOf(pair)
        if (index >= 0) repeat(index + 1) { expectedSelections.removeFirst() }
        else if (cached?.let { it.start != start || it.end != end } == true) { cached = null; expectedSelections.clear() }
    }
    private fun record(before: State, after: State) {
        if (before.text == after.text) return
        if (undo.lastOrNull()?.after?.text?.let { it != before.text } == true) { undo.clear(); redo.clear() }
        redo.clear(); undo.addLast(Edit(before, after)); while (undo.size > 5) undo.removeFirst()
        cached = after; expectedSelections.addLast(after.start to after.end)
        while (expectedSelections.size > 32) expectedSelections.removeFirst()
    }
    /** Predict ordinary edits locally; host text is verified again before Undo/Redo. */
    fun insert(c: InputConnection?, allowed: Boolean, value: String) {
        if (c == null) return
        if (!allowed) { clear(); c.commitText(value, 1); return }
        val before = cached ?: read(c)
        val ok = c.commitText(value, 1)
        if (before == null || !ok) { clear(); return }
        val left = minOf(before.start, before.end); val right = maxOf(before.start, before.end)
        val text = before.text.replaceRange(left, right, value)
        if (text.length > 32768) { clear(); return }
        record(before, State(text, left + value.length, left + value.length))
    }
    fun delete(c: InputConnection?, allowed: Boolean, word: Boolean): Boolean {
        if (c == null || !allowed) return false
        val before = read(c) ?: return false
        var left = minOf(before.start, before.end); var right = maxOf(before.start, before.end)
        val selected = left != right
        if (!selected) {
            if (word) {
                val counts = com.example.myapplication.ime.TextOperations.wordDeletion(before.text.substring(0,left), before.text.substring(left))
                left -= counts.first; right += counts.second
            } else if (left > 0) {
                val iterator = android.icu.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
                iterator.setText(before.text); left = iterator.preceding(left).coerceAtLeast(0)
            }
        }
        if (left == right) return true
        val ok = if (selected) c.commitText("", 1) else c.deleteSurroundingText(before.start-left, right-before.end)
        if (!ok) { clear(); return false }
        record(before, State(before.text.removeRange(left,right), left,left)); return true
    }
    fun observed(value: android.view.inputmethod.ExtractedText?) {
        val text = value?.text?.toString()
        if (value == null || value.partialStartOffset >= 0 || value.startOffset != 0 || text == null) { cached = null; return }
        // Framework updates may describe an earlier key in the current burst.
        if (text != cached?.text && undo.none { it.before.text == text || it.after.text == text }) {
            cached = null; expectedSelections.clear()
        }
    }
    private fun read(c: InputConnection): State? {
        val value = runCatching { c.getExtractedText(ExtractedTextRequest().apply { token = 618; hintMaxChars = 32769; hintMaxLines = 10000 }, InputConnection.GET_EXTRACTED_TEXT_MONITOR) }.getOrNull() ?: return null
        val text = value.text?.toString() ?: return null
        if (value.startOffset != 0 || value.partialStartOffset >= 0 || text.length > 32768 || value.selectionStart !in 0..text.length || value.selectionEnd !in 0..text.length) return null
        return State(text, value.selectionStart, value.selectionEnd)
    }
    fun edit(c: InputConnection?, allowed: Boolean, operation: () -> Unit) {
        if (c == null || !allowed) { clear(); operation(); return }
        val before = cached ?: read(c)
        operation()
        val after = read(c)
        if (before == null || after == null) { clear(); return }
        record(before, after)
    }
    fun restore(c: InputConnection?, forward: Boolean): Boolean {
        if (c == null) return false
        val source = if (forward) redo else undo
        val target = if (forward) undo else redo
        val edit = source.lastOrNull() ?: return false
        val expected = if (forward) edit.before else edit.after
        val desired = if (forward) edit.after else edit.before
        if (read(c)?.text != expected.text) { clear(); return false }
        c.beginBatchEdit()
        val ok = try {
            c.finishComposingText()
            if (!c.setSelection(0, expected.text.length)) false
            else if (!c.commitText(desired.text, 1)) false
            else c.setSelection(desired.start, desired.end)
        } finally { c.endBatchEdit() }
        if (ok) { source.removeLast(); target.addLast(edit); cached = desired; expectedSelections.clear(); expectedSelections.addLast(desired.start to desired.end) } else clear()
        return ok
    }
}
