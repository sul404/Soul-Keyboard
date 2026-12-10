package com.example.myapplication.suggestions

import java.text.Normalizer
import java.util.Locale
import juloo.cdict.Cdict

interface WordLookup {
    fun exact(word: String): String?
    fun prefixes(word: String, count: Int): List<String>
    fun corrections(word: String, count: Int): List<String>
}
class NativeWordLookup(private val dictionary: Cdict) : WordLookup {
    override fun exact(word: String): String? = dictionary.find(word).let { if (it.found) dictionary.word(it.index) else null }
    override fun prefixes(word: String, count: Int) = dictionary.suffixes(dictionary.find(word), count).map(dictionary::word)
    override fun corrections(word: String, count: Int) = dictionary.distance(word, 1, count).map(dictionary::word)
}

object SuggestionEngine {
    /** Exact match, frequent completions, then distance-one corrections, interleaved. */
    fun suggest(typed: String, lookup: WordLookup, count: Int = 5, locale: Locale = Locale.ROOT): List<String> {
        if (typed.length !in 2..48) return emptyList()
        val query = normalize(typed, locale)
        val results = linkedSetOf<String>()
        lookup.exact(query)?.let(results::add)
        val prefixes = lookup.prefixes(query, count)
        val corrections = if (query.length >= 3) lookup.corrections(query, count) else emptyList()
        for (i in 0 until count) {
            prefixes.getOrNull(i)?.let(results::add)
            corrections.getOrNull(i)?.let(results::add)
        }
        val uppercase = typed.any(Char::isLetter) && typed.filter(Char::isLetter).all(Char::isUpperCase)
        return results.take(count).map { result ->
            when {
                uppercase -> result.uppercase(locale)
                typed.first().isUpperCase() -> result.replaceFirstChar { it.titlecase(locale) }
                else -> result
            }
        }.distinct()
    }
    fun normalize(text: String, locale: Locale = Locale.ROOT): String {
        // Latin aliases in upstream dictionaries tolerate case and omitted accents.
        // Preserve Arabic letters/marks, which have no Latin substitution mapping.
        if (text.any { it in '\u0370'..'\u06ff' }) return text.lowercase(locale)
        return Normalizer.normalize(text.lowercase(locale), Normalizer.Form.NFD)
            .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
    }
}

