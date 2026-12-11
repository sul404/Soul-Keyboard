package com.example.myapplication.keyboard
import kotlin.math.abs
enum class SwipeDirection { LEFT, RIGHT, UP, DOWN;
    val horizontal get() = this == LEFT || this == RIGHT
}
object Gestures {
    fun direction(dx: Float, dy: Float, threshold: Float): SwipeDirection? {
        if (abs(dx) >= threshold && abs(dx) > abs(dy) * 1.2f)
            return if (dx < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
        if (abs(dy) >= threshold && abs(dy) > abs(dx) * 1.2f)
            return if (dy < 0) SwipeDirection.UP else SwipeDirection.DOWN
        return null
    }
    const val TOP_FRACTION = .32f
    fun zone(x: Float, y: Float, width: Float, height: Float, columns: Int, split: Boolean): Int {
        val col = ((x / width.coerceAtLeast(1f)) * columns).toInt().coerceIn(0, columns - 1)
        return col + if (split && y >= height * TOP_FRACTION) columns else 0
    }
}
data class ZoneActions(
    val left: KeyAction = KeyAction(), val right: KeyAction = KeyAction(),
) {
    fun single(direction: SwipeDirection) = if (direction == SwipeDirection.LEFT) left else right
}
fun defaultSpaceSwipes() = ZoneActions(KeyAction(ActionType.PREVIOUS_LANGUAGE), KeyAction(ActionType.LANGUAGE))

internal val oldLowerLeftZone = ZoneActions(KeyAction(ActionType.CAPS_LOCK), KeyAction(ActionType.SHIFT_ONCE))
internal val lowerLeftZone = ZoneActions(KeyAction(ActionType.EMOJI), KeyAction(ActionType.NUMPAD))

fun defaultZones(columns: Int, split: Boolean): List<ZoneActions> = List(columns * if (split) 2 else 1) { index ->
    when {
        split && index < columns && index == columns - 1 -> ZoneActions(KeyAction(ActionType.UNDO), KeyAction(ActionType.REDO))
        split && index == 0 -> ZoneActions(KeyAction(ActionType.ONE_HAND_LEFT), KeyAction(ActionType.ONE_HAND_RIGHT))
        else -> when (index % columns) {
        0 -> if (columns == 1) ZoneActions(KeyAction(ActionType.BACKSPACE), KeyAction(ActionType.DELETE_WORD))
        else lowerLeftZone
        columns - 1 -> ZoneActions(KeyAction(ActionType.BACKSPACE), KeyAction(ActionType.DELETE_WORD))
        else -> ZoneActions()
        }
    }
}

