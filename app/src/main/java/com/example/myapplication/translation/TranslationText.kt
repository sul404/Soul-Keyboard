package com.example.myapplication.translation

/** Conservative model input cleanup; the user's editable source is never rewritten.
 * Deliberately avoids guessing unknown words, names, URLs, or ambiguous negation.
 */
internal object TranslationText {
    private val tokens = Regex("https?://\\S+|\\S+@\\S+|[\\p{L}\\p{M}]+")
    private val arabic = mapOf(
        "شلونك" to "كيف حالك", "شلونج" to "كيف حالك", "شلونكم" to "كيف حالكم",
        "شلون" to "كيف", "شنو" to "ماذا", "وين" to "أين", "هسه" to "الآن",
        "باچر" to "غداً", "باجر" to "غداً", "ليش" to "لماذا",
        "اريد" to "أريد", "اكدر" to "أستطيع", "أكدر" to "أستطيع",
        "احنه" to "نحن", "احنا" to "نحن", "اني" to "أنا",
        "شكراا" to "شكراً", "شكرااا" to "شكراً"
    )
    private val english = mapOf(
        "teh" to "the", "thier" to "their", "recieve" to "receive",
        "definately" to "definitely", "becuase" to "because", "tommorow" to "tomorrow",
        "helo" to "hello", "dont" to "don't", "cant" to "can't", "im" to "I'm"
    )
    fun prepare(source: String, language: String): String {
        val replacements = when (language) { "ar" -> arabic; "en" -> english; else -> return source }
        return tokens.replace(source) { match ->
            val word = match.value
            if (word.contains('@') || word.contains("://")) word else {
                val normalized = if (language == "ar") word.replace("ـ", "") else word.lowercase(java.util.Locale.ROOT)
                val replacement = replacements[normalized]
                when {
                    replacement == null -> word
                    language != "en" -> replacement
                    word.all { it.isUpperCase() } -> replacement.uppercase(java.util.Locale.ROOT)
                    word.first().isUpperCase() -> replacement.replaceFirstChar { it.uppercaseChar() }
                    else -> replacement
                }
            }
        }
    }
}
