package com.example.myapplication.suggestions

import android.text.InputType

object SuggestionPrivacy {
    // Some ordinary messaging editors request NO_SUGGESTIONS. The user's toggle
    // governs Soul's own strip, while credential fields remain excluded.
    fun forSuggestions(inputType: Int): Boolean = allowed(inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS.inv())

    fun forEmojiHistory(inputType: Int, imeOptions: Int): Boolean =
        forSuggestions(inputType) && imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0

    fun forClipboard(inputType: Int, imeOptions: Int): Boolean {
        if (imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
        val kind = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (kind) {
            InputType.TYPE_CLASS_TEXT -> variation !in setOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
            InputType.TYPE_CLASS_NUMBER -> variation != InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> true
        }
    }

    fun allowed(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        if (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0) return false
        return inputType and InputType.TYPE_MASK_VARIATION !in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        )
    }
}

