package com.example.myapplication.keyboard

data class KeyboardLanguage(val id: String, val title: String, val lines: List<String>, val dictionary: String? = null)

object KeyboardLanguages {
    private fun language(id: String, title: String, rows: String, dictionary: String? = id) =
        KeyboardLanguage(id, title, rows.split("/"), dictionary)
    val all = listOf(
        language("en", "English", "qwertyuiop/asdfghjkl/zxcvbnm", "en_US"),
        language("ar", "العربية", "ضصثقفغعهخحج/شسيبلاتنمكط/ئءؤرىةوزظ"),
        language("fr", "Français", "azertyuiop/qsdfghjklm/wxcvbn'", "fr"),
        language("de", "Deutsch", "qwertzuiop/asdfghjkl/yxcvbnm"),
        language("es", "Español", "qwertyuiop/asdfghjklñ/zxcvbnm"),
        language("pt", "Português", "qwertyuiop/asdfghjkl/zxcvbnm", "pt_BR"),
        language("it", "Italiano", "qwertyuiop/asdfghjkl/zxcvbnm"),
        language("tr", "Türkçe", "qwertyuıopğü/asdfghjklşi/zxcvbnmöç"),
        language("fa", "فارسی", "ضصثقفغعهخحج/شسیبلاتنمکگ/ظطژزرذدپوچ", "fa_IR"),
        language("ur", "اردو", "قوعرتےءیہپ/اسدفگحجکل/ذشچطبنم", "ur"),
        language("ru", "Русский", "йцукенгшщзх/фывапролджэ/ячсмитьбю", "ru"),
        language("uk", "Українська", "йцукенгшщзх/фівапролджє/ячсмитьбю", "uk"),
        language("el", "Ελληνικά", ";ςερτυθιοπ/ασδφγηξκλ/ζχψωβνμ", "el"),
        language("he", "עברית", "'-קראטוןםפ/שדגכעיחלךף/זסבהנמצתץ", "iw"),
        language("nl", "Nederlands", "qwertyuiop/asdfghjkl/zxcvbnm"),
        language("sv", "Svenska", "qwertyuiopå/asdfghjklöä/zxcvbnm"),
    )
    fun get(id: String) = all.firstOrNull { it.id == id } ?: all.first()
    fun extraLetters(id: String): List<String> = when (id) {
        "ur" -> listOf("ں", "ھ", "ث", "خ", "ض", "ص", "ظ", "غ", "ژ", "ز", "ئ", "ٹ", "ڈ", "ڑ", "ۃ")
        "uk" -> listOf("ї", "ґ")
        else -> emptyList()
    }
    fun accents(id: String): Map<String, String> = when (id) {
        "de" -> mapOf("a" to "ä", "o" to "ö", "u" to "ü", "s" to "ß")
        "fr" -> mapOf("e" to "é", "a" to "à", "u" to "ù", "c" to "ç", "i" to "î", "o" to "ô")
        "es" -> mapOf("a" to "á", "e" to "é", "i" to "í", "o" to "ó", "u" to "ú")
        "pt" -> mapOf("c" to "ç", "a" to "ã", "e" to "ê", "i" to "í", "o" to "õ", "u" to "ú")
        "it" -> mapOf("a" to "à", "e" to "è", "i" to "ì", "o" to "ò", "u" to "ù")
        "ru" -> mapOf("е" to "ё", "ь" to "ъ")
        "uk" -> mapOf("ь" to "’")
        "fa" -> mapOf("ا" to "آ", "و" to "ؤ", "ی" to "ئ", "ه" to "ٔ")
        "ur" -> mapOf("ا" to "آ", "و" to "ؤ", "ی" to "ئ", "ہ" to "ۃ", "د" to "ڈ", "ر" to "ڑ", "ت" to "ٹ")
        "el" -> mapOf("α" to "ά", "ε" to "έ", "η" to "ή", "ι" to "ί", "ο" to "ό", "υ" to "ύ", "ω" to "ώ")
        else -> emptyMap()
    }
}
