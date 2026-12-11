package com.example.myapplication.keyboard

import com.example.myapplication.settings.KeyboardOptions

/** Each pointer owns its original key and gesture: overlapping fingers never cancel each other. */
class TouchTracker {
    private data class Touch(val x: Float, val y: Float, val key: KeySpec?, val zone: ZoneActions, val keyX: Float?, val keyY: Float?,
        var direction: SwipeDirection? = null, var endX: Float = x, var endY: Float = y)
    private val touches = mutableMapOf<Int, Touch>()
    val activeKeyIds: Set<String> get() = touches.values.filter { it.direction in listOf(SwipeDirection.UP, SwipeDirection.DOWN) }.mapNotNull { it.key?.id }.toSet()

    fun horizontal(id: Int) = touches[id]?.direction?.horizontal == true
    fun key(id: Int) = touches[id]?.key
    fun swipe(id: Int): SwipeCue? {
        val touch = touches[id] ?: return null
        val direction = touch.direction ?: return null
        return if (direction.horizontal && touch.key?.tap != KeyAction.text(" ")) SwipeCue((touch.x + touch.endX) / 2, (touch.y + touch.endY) / 2, direction)
        else SwipeCue(touch.keyX ?: return null, touch.keyY ?: return null, direction)
    }
    fun action(id: Int): KeyAction? = touches[id]?.action()
    private fun Touch.action(): KeyAction? = when (val dir = direction) {
        SwipeDirection.LEFT, SwipeDirection.RIGHT -> zone.single(dir)
        SwipeDirection.UP -> key?.up
        SwipeDirection.DOWN -> key?.down
        null -> key?.tap
    }
    fun stationary(id: Int) = touches[id]?.let { it.direction == null } == true

    fun down(id: Int, x: Float, y: Float, width: Float, height: Float, layout: KeyboardLayout, options: KeyboardOptions) {
        val gridX = x / width.coerceAtLeast(1f) * layout.columns
        val gridY = y / height.coerceAtLeast(1f) * layout.rows
        val key = layout.keys.firstOrNull { gridX >= it.x && gridX < it.x + it.width && gridY >= it.y && gridY < it.y + it.height }
        val zone = Gestures.zone(x, y, width, height, options.columns, options.splitZones)
        val actions = if (key?.tap == KeyAction.text(" ")) options.spaceSwipes else options.zones.getOrElse(zone) { ZoneActions() }
        touches[id] = Touch(x, y, key, actions, key?.let { (it.x + it.width / 2) * width / layout.columns },
            key?.let { (it.y + it.height / 2) * height / layout.rows })
    }
    fun move(id: Int, x: Float, y: Float, threshold: Float) {
        val touch = touches[id] ?: return
        touch.endX = x; touch.endY = y
        if (touch.direction == null) touch.direction = Gestures.direction(x - touch.x, y - touch.y, threshold)
    }
    fun up(id: Int, x: Float, y: Float, threshold: Float): KeyAction? {
        move(id, x, y, threshold)
        return touches.remove(id)?.action()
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

