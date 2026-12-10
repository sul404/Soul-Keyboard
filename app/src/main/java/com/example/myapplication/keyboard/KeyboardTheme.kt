package com.example.myapplication.keyboard

data class KeyboardTheme(
    val name: String = "Pure Black", val background: Int = 0xFF000000.toInt(),
    val key: Int = 0xFF17191C.toInt(), val text: Int = 0xFFF4F5F7.toInt(),
    val accent: Int = 0xFFB1B5BB.toInt(), val suggestions: Int = 0xFFF4F5F7.toInt(),
    val pressed: Int = 0xFF5B6169.toInt(), val invertedText: Int = 0xFFFFFFFF.toInt(),
    val fadeColor: Int = pressed,
)
val keyboardThemes = listOf(KeyboardTheme())
