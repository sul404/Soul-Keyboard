package com.example.myapplication.keyboard

import com.example.myapplication.settings.KeyboardOptions

/** Each pointer owns its original key and gesture: overlapping fingers never cancel each other. */
class TouchTracker {
    private data class Touch(val x: Float, val y: Float, val key: KeySpec?, val zone: ZoneActions, val zoneIndex: Int,
        var direction: SwipeDirection? = null)
    private val touches = mutableMapOf<Int, Touch>()
    val activeKeyIds: Set<String> get() = touches.values.filter { it.direction in listOf(SwipeDirection.UP, SwipeDirection.DOWN) }.mapNotNull { it.key?.id }.toSet()

    fun horizontal(id: Int) = touches[id]?.direction in listOf(SwipeDirection.LEFT, SwipeDirection.RIGHT)
    fun zoneIndex(id: Int) = touches[id]?.zoneIndex ?: -1
    fun key(id: Int) = touches[id]?.key
    fun direction(id: Int) = touches[id]?.direction
    fun action(id: Int): KeyAction? {
        val touch = touches[id] ?: return null
        return when (touch.direction) {
            SwipeDirection.LEFT, SwipeDirection.RIGHT -> touch.zone.single(touch.direction!!)
            SwipeDirection.UP -> touch.key?.up
            SwipeDirection.DOWN -> touch.key?.down
            null -> touch.key?.tap
        }
    }
    fun stationary(id: Int) = touches[id]?.let { it.direction == null } == true

    fun down(id: Int, x: Float, y: Float, width: Float, height: Float, layout: KeyboardLayout, options: KeyboardOptions) {
        val gridX = x / width.coerceAtLeast(1f) * layout.columns
        val gridY = y / height.coerceAtLeast(1f) * layout.rows
        val key = layout.keys.firstOrNull { gridX >= it.x && gridX < it.x + it.width && gridY >= it.y && gridY < it.y + it.height }
        val zone = Gestures.zone(x, y, width, height, options.columns, options.splitZones)
        touches[id] = Touch(x, y, key, options.zones.getOrElse(zone) { ZoneActions() }, zone)
    }
    fun move(id: Int, x: Float, y: Float, threshold: Float) {
        val touch = touches[id] ?: return
        if (touch.direction == null) touch.direction = Gestures.direction(x - touch.x, y - touch.y, threshold)
    }
    fun up(id: Int, x: Float, y: Float, threshold: Float): KeyAction? {
        move(id, x, y, threshold)
        val touch = touches.remove(id) ?: return null
        return when (touch.direction) {
            SwipeDirection.LEFT, SwipeDirection.RIGHT -> touch.zone.single(touch.direction!!)
            SwipeDirection.UP -> touch.key?.up
            SwipeDirection.DOWN -> touch.key?.down
            null -> touch.key?.tap
        }
    }
    fun cancel() { touches.clear() }
}

object SwipeLabels {
    fun hint(key: KeySpec, action: KeyAction, locale: java.util.Locale = java.util.Locale.ROOT): String {
        if (action.type != ActionType.TEXT) return if (action.type == ActionType.NONE) "" else action.type.title
        val main = key.tap.text
        val text = action.text
        if (text.codePointCount(0, text.length) == 1 && main.codePointCount(0, main.length) == 1 &&
            main != text && main.uppercase(locale) == text &&
            Character.isUpperCase(text.codePointAt(0))) return ""
        return if (text.isNotEmpty() && Character.getType(text.codePointAt(0)) == Character.NON_SPACING_MARK.toInt()) "◌" + text else text
    }
}

