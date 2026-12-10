package com.example.myapplication.keyboard

class ShiftState {
    enum class Mode { OFF, ONCE, LOCKED }
    var mode = Mode.OFF
        private set
    val active get() = mode != Mode.OFF
    fun tap() { mode = if (active) Mode.OFF else Mode.ONCE }
    fun once() { mode = if (mode == Mode.ONCE) Mode.OFF else Mode.ONCE }
    fun lock() { mode = if (mode == Mode.LOCKED) Mode.OFF else Mode.LOCKED }
    fun reset() { mode = Mode.OFF }
    fun typed(text: String) { if (mode == Mode.ONCE && text.any(Char::isLetter)) reset() }
}
