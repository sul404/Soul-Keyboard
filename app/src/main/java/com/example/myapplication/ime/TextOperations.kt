package com.example.myapplication.ime

object TextOperations {
    fun wordDeletion(before: String, after: String): Pair<Int, Int> {
        val left = wordBeforeCursor(before).length
        val right = wordAfterCursor(after).length
        return if (left > 0 || right > 0) left to right else previousWordLength(before) to 0
    }

    fun isWord(codePoint: Int): Boolean = Character.isLetterOrDigit(codePoint) ||
        Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt() ||
        codePoint == '\''.code || codePoint == '’'.code

    /** UTF-16 length of the preceding word and any trailing separators. */
    fun previousWordLength(text: String): Int {
        var index = text.length
        while (index > 0 && !isWord(text.codePointBefore(index)))
            index -= Character.charCount(text.codePointBefore(index))
        while (index > 0 && isWord(text.codePointBefore(index)))
            index -= Character.charCount(text.codePointBefore(index))
        return text.length - index
    }
    fun wordBeforeCursor(text: String): String {
        var index = text.length
        while (index > 0 && isWord(text.codePointBefore(index)))
            index -= Character.charCount(text.codePointBefore(index))
        return text.substring(index)
    }
    fun previousContextWord(before: String, current: String): String? {
        val boundary = before.dropLast(current.length)
        if (boundary.lastOrNull() !in listOf(' ', '\t', '\u00a0')) return null
        return wordBeforeCursor(boundary.trimEnd(' ', '\t', '\u00a0')).takeIf { it.isNotEmpty() }
    }

    fun wordAfterCursor(text: String): String {
        var index = 0
        while (index < text.length && isWord(text.codePointAt(index)))
            index += Character.charCount(text.codePointAt(index))
        return text.substring(0, index)
    }
}

