package com.example.myapplication.ime

import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import com.example.myapplication.keyboard.ActionType

/** Use the receiving editor's history, with standard Ctrl shortcuts as a fallback. */
object EditorCommands {
    fun perform(connection: InputConnection?, type: ActionType): Boolean {
        if (connection == null) return false
        if (type == ActionType.NEWLINE) return connection.commitText("\n", 1)
        if (type == ActionType.TAB) return connection.commitText("\t", 1)
        if (type == ActionType.SELECT_WORD) {
            val snapshot = connection.getExtractedText(android.view.inputmethod.ExtractedTextRequest().apply { hintMaxChars = 4096 }, 0) ?: return false
            val text = snapshot.text?.toString() ?: return false
            val start = minOf(snapshot.selectionStart, snapshot.selectionEnd)
            val end = maxOf(snapshot.selectionStart, snapshot.selectionEnd)
            if (start !in 0..text.length || end !in 0..text.length) return false
            val left = TextOperations.wordBeforeCursor(text.substring(0, start)).length
            val right = TextOperations.wordAfterCursor(text.substring(end)).length
            return connection.setSelection(snapshot.startOffset + start - left, snapshot.startOffset + end + right)
        }
        val navigation = when (type) {
            ActionType.CURSOR_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
            ActionType.CURSOR_RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
            ActionType.CURSOR_UP -> KeyEvent.KEYCODE_DPAD_UP
            ActionType.CURSOR_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
            ActionType.LINE_START -> KeyEvent.KEYCODE_MOVE_HOME
            ActionType.LINE_END -> KeyEvent.KEYCODE_MOVE_END
            ActionType.FORWARD_DELETE -> KeyEvent.KEYCODE_FORWARD_DEL
            else -> null
        }
        if (navigation != null) return key(connection, navigation)
        val (id, key) = when (type) {
            ActionType.CUT -> android.R.id.cut to KeyEvent.KEYCODE_X
            ActionType.PASTE_PLAIN -> android.R.id.pasteAsPlainText to KeyEvent.KEYCODE_V
            ActionType.UNDO -> android.R.id.undo to KeyEvent.KEYCODE_Z
            ActionType.REDO -> android.R.id.redo to KeyEvent.KEYCODE_Z
            ActionType.SELECT_ALL -> android.R.id.selectAll to KeyEvent.KEYCODE_A
            ActionType.COPY -> android.R.id.copy to KeyEvent.KEYCODE_C
            ActionType.PASTE -> android.R.id.paste to KeyEvent.KEYCODE_V
            else -> return false
        }
        if (connection.performContextMenuAction(id)) return true
        val meta = KeyEvent.META_CTRL_ON or if (type in listOf(ActionType.REDO, ActionType.PASTE_PLAIN)) KeyEvent.META_SHIFT_ON else 0
        return key(connection, key, meta)
    }
    private fun key(connection: InputConnection, key: Int, meta: Int = 0): Boolean {
        val time = android.os.SystemClock.uptimeMillis()
        val down = connection.sendKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, key, 0, meta))
        val up = connection.sendKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_UP, key, 0, meta))
        return down && up
    }
}
