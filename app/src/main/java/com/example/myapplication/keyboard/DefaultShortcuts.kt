package com.example.myapplication.keyboard

object DefaultShortcuts {
    private fun empty(action: KeyAction) = action.type == ActionType.NONE || (action.type == ActionType.TEXT && action.text.isEmpty())
    fun apply(key: KeySpec): KeySpec {
        val up = when {
            key.tap.type == ActionType.ENTER -> ActionType.CLIPBOARD
            key.tap.type == ActionType.TEXT && key.tap.text == "." -> ActionType.PASTE
            else -> null
        }
        val down = when {
            key.tap.type == ActionType.ENTER -> ActionType.SELECT_ALL
            key.tap.type == ActionType.TEXT && key.tap.text == "." -> ActionType.COPY
            key.tap.type in listOf(ActionType.NUMPAD, ActionType.LETTERS) -> ActionType.UNDO
            key.tap.type == ActionType.BACKSPACE -> ActionType.REDO
            else -> null
        }
        return key.copy(up = if (up != null && empty(key.up)) KeyAction(up) else key.up,
            down = if (down != null && empty(key.down)) KeyAction(down) else key.down)
    }
}
