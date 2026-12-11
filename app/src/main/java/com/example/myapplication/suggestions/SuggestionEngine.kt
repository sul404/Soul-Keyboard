package com.example.myapplication.suggestions

import java.text.Normalizer
import java.util.Locale
import juloo.cdict.Cdict

interface WordLookup {
    fun exact(word: String): String?
    fun prefixes(word: String, count: Int): List<String>
    fun corrections(word: String, count: Int): List<String>
    fun frequency(word: String): Int = 0
}
class NativeWordLookup(private val dictionary: Cdict) : WordLookup {
    override fun exact(word: String): String? = dictionary.find(word).let { if (it.found) dictionary.word(it.index) else null }
    override fun prefixes(word: String, count: Int) = dictionary.suffixes(dictionary.find(word), count).map(dictionary::word)
    override fun corrections(word: String, count: Int) = dictionary.distance(word, 1, count).map(dictionary::word)
    override fun frequency(word: String): Int = dictionary.find(word).let { if (it.found) dictionary.freq(it.index) else 0 }
}

object SuggestionEngine {
    // Small, built-in phrase hints. Previous words are read only for the active query and never stored.
    private val iraqi = mapOf(
        "شلون" to listOf("أكدر", "أعرف", "تريد", "صار", "جان", "الصحة"),
        "هسه" to listOf("أجي", "أرجع", "راح", "شنو", "وين", "أشوف"),
        "اني" to listOf("راح", "ما", "أكدر", "هسه", "موجود", "دا"),
        "انا" to listOf("راح", "ما", "أقدر", "بخير", "موجود", "دا"),
        "ما" to listOf("أدري", "أعرف", "أكدر", "صار", "كو", "أريد"),
        "شنو" to listOf("صار", "رأيك", "تريد", "السبب", "المشكلة"),
        "وين" to listOf("أنت", "صرت", "المكان", "نروح"),
        "راح" to listOf("أجي", "أشوف", "أرجع", "أروح", "أخلي"),
        "صباح" to listOf("الخير", "النور", "الورد"),
        "مساء" to listOf("الخير", "النور", "الورد"),
        "كلش" to listOf("حلو", "زين", "ممنون", "تعبان"),
        "إن" to listOf("شاء", "كنت"),
        "شاء" to listOf("الله"),
        "السلام" to listOf("عليكم"),
        "عليكم" to listOf("السلام"),
    )
    private val english = mapOf(
        "i" to listOf("am", "have", "can", "will", "want", "think"),
        "you" to listOf("are", "can", "have", "will", "know"),
        "good" to listOf("morning", "evening", "night", "luck"),
        "thank" to listOf("you", "everyone"),
        "would" to listOf("you", "like", "be", "have"),
        "see" to listOf("you", "it", "the"),
        "how" to listOf("are", "do", "did", "much", "many"),
    )

    fun suggest(typed: String, lookup: WordLookup, count: Int = 5, locale: Locale = Locale.ROOT,
        previous: String? = null): List<String> {
        if (typed.length > 48 || count <= 0) return emptyList()
        val query = normalize(typed, locale)
        val hints = when (locale.language) {
            "ar" -> iraqi
            "en" -> english
            else -> emptyMap()
        }
        val contextual = previous?.let { word -> hints[normalize(word, locale)] ?: hints[foldArabic(normalize(word, locale))] }.orEmpty()
        if (query.isEmpty()) return contextual.take(count)
        if (query.length < 2 && contextual.isEmpty()) return emptyList()

        val maxCandidates = count.coerceIn(1, 10) * 3
        val candidates = linkedMapOf<String, Int>()
        fun offer(word: String, score: Int) {
            if (score > (candidates[word] ?: Int.MIN_VALUE)) candidates[word] = score
        }
        if (query.length >= 2) {
            lookup.exact(query)?.let { offer(it, 1000) }
            lookup.prefixes(query, maxCandidates).forEachIndexed { i, word -> offer(word, 90 - i * 3) }
            if (query.length >= 3) {
                lookup.corrections(query, maxCandidates).forEachIndexed { i, word -> offer(word, 88 - i * 3) }
                val chars = query.toCharArray()
                for (i in 0 until minOf(chars.lastIndex, 12)) {
                    if (chars[i] == chars[i + 1]) continue
                    val alternative = chars.copyOf()
                    alternative[i] = chars[i + 1]
                    alternative[i + 1] = chars[i]
                    lookup.exact(alternative.concatToString())?.let { offer(it, 94) }
                }
            }
            if (locale.language == "ar") {
                val folded = foldArabic(query)
                if (folded != query) {
                    lookup.exact(folded)?.let { offer(it, 96) }
                    lookup.prefixes(folded, count.coerceAtMost(10)).forEachIndexed { i, word -> offer(word, 83 - i * 3) }
                }
            }
        }
        contextual.forEachIndexed { i, word ->
            val normalized = normalize(word, locale)
            val key = if (locale.language == "ar") foldArabic(normalized) else normalized
            val prefix = if (locale.language == "ar") foldArabic(query) else query
            if (key.startsWith(prefix)) offer(word, 110 - i * 3)
        }
        val uppercase = typed.any(Char::isLetter) && typed.filter(Char::isLetter).all(Char::isUpperCase)
        return candidates.entries.map { (word, score) -> word to score * 4 + lookup.frequency(word).coerceIn(0, 15) }
            .sortedByDescending { it.second }.asSequence().map { (word, _) ->
                when {
                    uppercase -> word.uppercase(locale)
                    typed.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.titlecase(locale) }
                    else -> word
                }
            }.distinct().take(count).toList()
    }

    private fun foldArabic(text: String): String = buildString(text.length) {
        for (letter in text) when (letter) {
            'أ', 'إ', 'آ', 'ٱ' -> append('ا')
            'ى' -> append('ي')
            'ـ' -> Unit
            else -> if (Character.getType(letter) != Character.NON_SPACING_MARK.toInt()) append(letter)
        }
    }

    fun normalize(text: String, locale: Locale = Locale.ROOT): String {
        // Preserve non-Latin dictionary spellings; Arabic normalization is a secondary lookup.
        if (text.any { it in '\u0370'..'\u06ff' }) return text.lowercase(locale)
        return Normalizer.normalize(text.lowercase(locale), Normalizer.Form.NFD)
            .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
    }
}
