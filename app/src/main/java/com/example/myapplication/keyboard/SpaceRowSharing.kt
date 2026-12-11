package com.example.myapplication.keyboard

/** Copy the space row; only Space absorbs differences in grid width. */
object SpaceRowSharing {
    fun copy(source: KeyboardLayout, target: KeyboardLayout, language: String, numbers: Boolean): KeyboardLayout? {
        if (numbers) return null // The numeric keypad has its own fixed row structure.
        val space = source.keys.singleOrNull { it.tap == KeyAction.text(" ") && it.y == source.rows - 1 } ?: return null
        val destination = target.keys.lastOrNull { it.tap == KeyAction.text(" ") }?.y ?: return null
        val delta = target.columns - source.columns
        if (space.width + delta < .1f) return null
        val row = source.row(space.y.toInt())
        val keys = source.keys.filter { it.y == space.y }.map { key ->
            val tap = when {
                key.tap.type == ActionType.LETTERS -> KeyAction(ActionType.NUMPAD)
                else -> key.tap
            }
            val label = when {
                key.tap.type == ActionType.LANGUAGE -> language.uppercase(java.util.Locale.ROOT)
                key.id == space.id && KeyboardLanguages.all.any { it.title == key.label } -> KeyboardLanguages.get(language).title
                tap.type != key.tap.type -> "123"
                else -> key.label
            }
            key.copy(id = java.util.UUID.randomUUID().toString(), label = label, tap = tap,
                x = key.x + if (key.x > space.x) delta else 0f, y = destination,
                width = key.width + if (key.id == space.id) delta else 0f)
        }
        return target.copy(keys = target.keys.filterNot { it.y == destination } + keys,
            rowGrids = target.rowGrids + (destination.toInt() to row.copy(cells = row.cells + delta.toInt())))
            .takeIf { it.validate() == null }
    }
}
