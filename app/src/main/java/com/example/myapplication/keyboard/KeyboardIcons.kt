package com.example.myapplication.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import com.example.myapplication.R

/** Bundled Lucide vectors, tinted by the current theme. */
object KeyboardIcons {
    fun resource(action: ActionType, enterLabel: String = "") = when (action) {
        ActionType.ONE_HAND_LEFT, ActionType.ONE_HAND_RIGHT, ActionType.ONE_HAND_OFF -> R.drawable.ic_hand
        ActionType.CLIPBOARD -> R.drawable.ic_clipboard
        ActionType.CURSOR_LEFT -> R.drawable.ic_arrow_left
        ActionType.CURSOR_RIGHT -> R.drawable.ic_arrow_right
        ActionType.CURSOR_UP -> R.drawable.ic_arrow_up
        ActionType.CURSOR_DOWN, ActionType.HIDE_KEYBOARD -> R.drawable.ic_arrow_down
        ActionType.LINE_START -> R.drawable.ic_home_line
        ActionType.LINE_END -> R.drawable.ic_end_line
        ActionType.CUT -> R.drawable.ic_cut
        ActionType.PASTE_PLAIN -> R.drawable.ic_clipboard_paste
        ActionType.SELECT_WORD -> R.drawable.ic_scan_text
        ActionType.FORWARD_DELETE -> R.drawable.ic_delete
        ActionType.NEWLINE -> R.drawable.ic_corner_down_left
        ActionType.TAB -> R.drawable.ic_tab
        ActionType.COPY -> R.drawable.ic_copy
        ActionType.PASTE -> R.drawable.ic_clipboard_paste
        ActionType.SELECT_ALL -> R.drawable.ic_scan_text
        ActionType.UNDO -> R.drawable.ic_undo_2
        ActionType.REDO -> R.drawable.ic_redo_2
        ActionType.SETTINGS -> R.drawable.ic_settings
        ActionType.SYSTEM_KEYBOARD -> R.drawable.ic_keyboard
        ActionType.BACKSPACE, ActionType.DELETE_WORD -> R.drawable.ic_delete
        ActionType.SHIFT, ActionType.SHIFT_ONCE, ActionType.CAPS_LOCK -> R.drawable.ic_chevron_up
        ActionType.EMOJI -> R.drawable.ic_smile
        ActionType.ENTER -> when (enterLabel) {
            "Search" -> R.drawable.ic_search
            "Send" -> R.drawable.ic_send
            "Done" -> R.drawable.ic_check
            "Next", "Go" -> R.drawable.ic_arrow_right
            else -> R.drawable.ic_corner_down_left
        }
        else -> 0
    }
    fun drawable(context: Context, id: Int): Drawable? = if (id == 0) null else context.getDrawable(id)?.mutate()
    fun draw(canvas: Canvas, icon: Drawable?, cx: Float, cy: Float, size: Float, color: Int): Boolean {
        if (icon == null) return false
        icon.setTint(color)
        icon.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
        icon.draw(canvas); return true
    }
}

internal class SpaceSwipeHints(context: Context, actions: ZoneActions) {
    private val left = if (actions.left.type != ActionType.NONE) KeyboardIcons.drawable(context, R.drawable.ic_arrow_left) else null
    private val right = if (actions.right.type != ActionType.NONE) KeyboardIcons.drawable(context, R.drawable.ic_arrow_right) else null

    fun draw(canvas: Canvas, width: Int, height: Int, density: Float, color: Int) {
        val inset = minOf(width * .15f, 16 * density)
        val size = minOf(13 * density, inset * 1.4f, height * .37f)
        KeyboardIcons.draw(canvas, left, inset, height / 2f, size, color)
        KeyboardIcons.draw(canvas, right, width - inset, height / 2f, size, color)
    }
}
