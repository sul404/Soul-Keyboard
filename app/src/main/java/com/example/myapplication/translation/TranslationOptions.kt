package com.example.myapplication.translation

import android.content.SharedPreferences
import android.view.inputmethod.EditorInfo
import com.example.myapplication.suggestions.SuggestionPrivacy

internal object TranslationOptions {
    fun enabled(prefs: SharedPreferences) = prefs.getBoolean("sentenceTranslation", true)

    // Earlier builds only had ML Kit. Preserve their choice until the user switches.
    fun usesSoul(prefs: SharedPreferences) =
        prefs.getBoolean("soulTranslation", !prefs.contains("sentenceTranslation") &&
            !prefs.contains("translateSource") && !prefs.contains("translateTarget"))

    fun setEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean("soulTranslation", usesSoul(prefs))
            .putBoolean("sentenceTranslation", enabled).apply()
    }

    fun available(prefs: SharedPreferences, editor: EditorInfo): Boolean {
        if (!enabled(prefs)) return false
        if (!usesSoul(prefs)) return SuggestionPrivacy.allowed(editor.inputType)
        // Soul only translates text entered in its own panel on an explicit tap.
        return SuggestionPrivacy.forSuggestions(editor.inputType) &&
            editor.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0
    }
}
