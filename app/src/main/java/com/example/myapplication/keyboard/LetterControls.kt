package com.example.myapplication.keyboard

/** Hide controls without moving or resizing any surviving key. Saved layouts stay intact. */
object LetterControls {
    fun hide(layout: KeyboardLayout): KeyboardLayout = layout.copy(keys = layout.keys.filterNot {
        it.tap.type in setOf(ActionType.SHIFT, ActionType.SHIFT_ONCE, ActionType.CAPS_LOCK, ActionType.BACKSPACE)
    })
}
