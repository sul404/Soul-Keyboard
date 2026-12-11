package com.example.myapplication.keyboard

import java.util.UUID

enum class ActionType(val title: String) {
    NONE("None"), TEXT("Type text"), SHIFT("Shift"), SHIFT_ONCE("Shift next letter"), CAPS_LOCK("Caps lock"), BACKSPACE("Backspace"),
    DELETE_WORD("Delete word"), ENTER("Enter / Done / Send"), NUMPAD("Numbers"),
    UNDO("Undo"), REDO("Redo"), SELECT_ALL("Select all"), COPY("Copy"), PASTE("Paste"),
    CLIPBOARD("Clipboard"), EMOJI("Emoji"), LANGUAGE("Next language"), PREVIOUS_LANGUAGE("Previous language"), LETTERS("Letters"),
    ONE_HAND_LEFT("One hand: left"), ONE_HAND_RIGHT("One hand: right"), ONE_HAND_OFF("Full width"),
    SETTINGS("Settings"), SYSTEM_KEYBOARD("System keyboard picker"),
    CUT("Cut"), PASTE_PLAIN("Paste plain text"), SELECT_WORD("Select word"),
    CURSOR_LEFT("Cursor left"), CURSOR_RIGHT("Cursor right"), CURSOR_UP("Cursor up"), CURSOR_DOWN("Cursor down"),
    LINE_START("Home / Start of line"), LINE_END("End / End of line"), FORWARD_DELETE("Delete next character"),
    NEWLINE("New line"), TAB("Tab"), HIDE_KEYBOARD("Hide keyboard")
}

data class KeyAction(val type: ActionType = ActionType.NONE, val text: String = "") {
    companion object { fun text(text: String) = KeyAction(ActionType.TEXT, text) }
}
data class KeySpec(
    val id: String = UUID.randomUUID().toString(), val label: String, val tap: KeyAction,
    val up: KeyAction = KeyAction(), val down: KeyAction = KeyAction(),
    val x: Float, val y: Float, val width: Float = 1f, val height: Float = 1f,
)
data class KeyboardLayout(val columns: Float, val rows: Float, val keys: List<KeySpec>, val rowGrids: Map<Int, RowGrid> = emptyMap()) {
    fun row(index: Int): RowGrid {
        rowGrids[index]?.let { return it }
        val items = keys.filter { it.y.toInt() == index }
        if (items.isEmpty()) return RowGrid(columns.toInt())
        val left = items.minOf { it.x }
        val cells = kotlin.math.ceil(items.maxOf { it.x + it.width } - left).toInt()
        return if (left + cells <= columns) RowGrid(cells, left) else RowGrid(columns.toInt())
    }
    fun validate(): String? {
        if (!columns.isFinite() || !rows.isFinite() || columns % 1f != 0f || rows % 1f != 0f || columns !in 4f..20f || rows !in 1f..10f) return "Invalid grid size"
        if (keys.isEmpty() || keys.size > 120) return "Use between 1 and 120 keys"
        if (keys.map { it.id }.distinct().size != keys.size) return "Duplicate key IDs"
        for ((index, grid) in rowGrids) {
            if (index !in 0 until rows.toInt() || grid.cells !in 1..columns.toInt() ||
                !grid.offset.isFinite() || grid.offset < 0 || grid.offset + grid.cells > columns)
                return "Row settings exceed the grid"
        }
        for (k in keys) {
            val grid = rowGrids[k.y.toInt()] ?: RowGrid(columns.toInt())
            if (!listOf(k.width, k.height, k.x, k.y).all { it.isFinite() })
                return "Key dimensions and position must be finite"
            if (k.x < grid.start(columns) - .001f || k.x + k.width > grid.start(columns) + grid.cells + .001f)
                return "A key exceeds the row bounds"
            if (!listOf(k.x, k.y, k.width, k.height).all { it.isFinite() } || k.x < 0 || k.y < 0 ||
                k.width < 0.1f || k.height < 0.1f || k.x + k.width > columns + 0.001f ||
                k.y + k.height > rows + 0.001f) return "A key is outside the grid"
            if (k.label.length > 30 || listOf(k.tap, k.up, k.down).any { it.text.length > 100 })
                return "Key text is too long"
        }
        for (i in keys.indices) for (j in i + 1 until keys.size) {
            val a = keys[i]; val b = keys[j]
            if (a.x < b.x + b.width - 0.001f && a.x + a.width > b.x + 0.001f &&
                a.y < b.y + b.height - 0.001f && a.y + a.height > b.y + 0.001f)
                return "Keys overlap"
        }
        return null
    }
}
object DefaultKeyboardLayouts {
    private val defaults by lazy { mapOf("en" to withRows(letters(false), "en"), "ar" to withRows(arabicMarks(letters(true)), "ar"), "numbers" to withRows(numbers())) }
    fun get(name: String): KeyboardLayout = defaults[name] ?: multilingual.getOrPut(name) { withRows(languageLayout(KeyboardLanguages.get(name)), name) }
    private fun withRows(layout: KeyboardLayout, language: String? = null): KeyboardLayout {
        val letterKeys = layout.keys.filter { it.tap.type == ActionType.TEXT && it.tap.text.any(Char::isLetter) && it.tap.text != " " }
        if (letterKeys.isEmpty()) return layout.copy(rowGrids = (0 until layout.rows.toInt()).associateWith { layout.row(it) })
        val arabic = language in listOf("ar", "fa", "ur")
        val wanted = (if (arabic) listOf("،", "'", "\"", ":") + if (language == "ar") listOf("پ", "ڤ") else emptyList() else listOf(",", "'", "\"", ":"))
        val existing = layout.keys.flatMap { listOf(it.tap.text, it.up.text, it.down.text) }.toSet()
        val pending = java.util.ArrayDeque(wanted.filter { it !in existing })
        val keys = layout.keys.map { key ->
            if (key !in letterKeys) key else {
                var result = key
                if (pending.isNotEmpty() && result.down.text.isEmpty() && result.down.type in listOf(ActionType.NONE, ActionType.TEXT)) result = result.copy(down = KeyAction.text(pending.removeFirst()))
                if (pending.isNotEmpty() && result.up.text.isEmpty() && result.up.type in listOf(ActionType.NONE, ActionType.TEXT)) result = result.copy(up = KeyAction.text(pending.removeFirst()))
                result
            }
        }
        // If accents occupy every lower-row slot, replace the least important
        // second-row symbols. Capitals, digits and language variants stay intact.
        val complete = keys.toMutableList()
        for (index in complete.indices.reversed()) {
            if (pending.isEmpty()) break
            val key = complete[index]
            if (key.y == 1f && key.down.type == ActionType.TEXT && key.down.text in symbolHints)
                complete[index] = key.copy(down = KeyAction.text(pending.removeFirst()))
        }
        return fillLetterRows(layout.copy(keys = complete))
    }
    /** Keep shorter letter rows centered at their natural one-cell key width. */
    private fun fillLetterRows(layout: KeyboardLayout): KeyboardLayout = layout.copy(
        rowGrids = (0 until layout.rows.toInt()).associateWith { layout.row(it) })
    private val multilingual = mutableMapOf<String, KeyboardLayout>()
    private fun bottom(columns: Float, y: Float, language: String): List<KeySpec> {
        val spaceLabel = KeyboardLanguages.get(language).title
        val specs = listOf(
            Triple("123", KeyAction(ActionType.NUMPAD), 2.5f),
            Triple(spaceLabel, KeyAction.text(" "), columns - 5f),
            Triple("Clipboard", KeyAction(ActionType.CLIPBOARD), 1f),
            Triple("←", KeyAction(ActionType.ENTER), 1.5f))
        var x = 0f
        return specs.map { (label, action, width) ->
            KeySpec(label = label, tap = action, x = x, y = y, width = width,
                up = when (action.type) {
                    ActionType.ENTER -> KeyAction(ActionType.SELECT_ALL)
                    ActionType.CLIPBOARD -> KeyAction(ActionType.PASTE)
                    ActionType.NUMPAD -> KeyAction(ActionType.SETTINGS)
                    else -> if (action.text == ".") KeyAction(ActionType.PASTE) else if (action.text == " ") KeyAction.text(".") else KeyAction()
                }, down = when (action.type) {
                    ActionType.CLIPBOARD -> KeyAction(ActionType.COPY)
                    ActionType.NUMPAD -> KeyAction(ActionType.UNDO)
                    ActionType.ENTER -> KeyAction(ActionType.SYSTEM_KEYBOARD)
                    else -> if (action.text == ".") KeyAction(ActionType.COPY) else if (action.text == " ") KeyAction.text(if (language in listOf("ar", "fa", "ur")) "؟" else "?") else KeyAction()
                }).also { x += width }
        }
    }
    private val digitHints = listOf("1","2","3","4","5","6","7","8","9","0","-","=")
    private val symbolHints = listOf("!","@","#","$","%","^","&","*","(",")","_","+")
    /** AOSP LatinIME row proportions; Turkish Q / Urdu phonetic use FlorisBoard's letter order. */
    private fun languageLayout(language: KeyboardLanguage): KeyboardLayout {
        val lines = language.lines.take(3)
        val columns = 12f
        val locale = java.util.Locale.forLanguageTag(language.id)
        val accents = KeyboardLanguages.accents(language.id)
        val noShift = language.id in listOf("fa", "he", "ur")
        val keys = mutableListOf<KeySpec>()
        lines.forEachIndexed { row, letters ->
            val control = if (row == 2) when { noShift -> .1f; language.id in listOf("ru", "uk") -> .108f; else -> .15f } else 0f
            val start = if (row == 2 && !noShift) control else if (row == 1 && letters.length == 9) .05f else 0f
            val end = if (row == 2) 1f - control else if (row == 1 && letters.length == 9) .95f else 1f
            val unit = (end - start) * columns / letters.length
            letters.forEachIndexed { i, letter ->
                val text = letter.toString()
                keys += KeySpec(label = text, tap = KeyAction.text(text),
                    up = KeyAction.text(if (text.uppercase(locale) != text) text.uppercase(locale) else accents[text].orEmpty()),
                    down = KeyAction.text(when (row) { 0 -> digitHints.getOrElse(i) { "" }; 1 -> symbolHints.getOrElse(i) { "" }; else -> accents.values.toList().getOrElse(i) { "" } }),
                    x = start * columns + unit * i, y = row.toFloat(), width = unit)
            }
            if (row == 2) {
                if (!noShift) keys += KeySpec(label = "∧", tap = KeyAction(ActionType.SHIFT), x = 0f, y = 2f, width = start * columns)
                keys += KeySpec(label = "⌫", tap = KeyAction(ActionType.BACKSPACE), up = KeyAction(ActionType.DELETE_WORD), down = KeyAction(ActionType.REDO), x = end * columns, y = 2f, width = control * columns)
            }
        }
        // Preserve script-specific letters outside the base rows as swipe characters.
        val variants = (accents.values + KeyboardLanguages.extraLetters(language.id)).distinct().filter { value -> keys.none { it.tap.text == value || it.up.text == value || it.down.text == value } }.iterator()
        val completed = keys.map { key ->
            if (variants.hasNext() && key.tap.type == ActionType.TEXT && key.up.text.isEmpty()) key.copy(up = KeyAction.text(variants.next()))
            else if (variants.hasNext() && key.y == 2f && key.tap.type == ActionType.TEXT && key.down.text.isEmpty()) key.copy(down = KeyAction.text(variants.next())) else key
        }
        return KeyboardLayout(columns, 4f, completed + bottom(columns, 3f, language.id))
    }
    fun arabicMarks(layout: KeyboardLayout): KeyboardLayout {
        val marks = mapOf("ض" to "َ", "ص" to "ً", "ث" to "ُ", "ق" to "ٌ", "ف" to "ِ", "غ" to "ٍ", "ع" to "ْ", "ش" to "ّ", "س" to "ـ", "ط" to "ٰ")
        val displaced = java.util.ArrayDeque<String>()
        val marked = layout.keys.map { key ->
            val mark = marks[key.tap.text]
            if (mark != null && key.up.type in listOf(ActionType.NONE, ActionType.TEXT) && (key.up.text.isEmpty() || key.up.text in listOf("'", "\"", ":", "پ", "ڤ"))) {
                if (key.up.text.isNotEmpty()) displaced.add(key.up.text)
                key.copy(up = KeyAction.text(mark))
            } else key
        }
        return layout.copy(keys = marked.map { key ->
            if (displaced.isNotEmpty() && key.tap.type == ActionType.TEXT && key.tap.text.any(Char::isLetter) && key.up.text.isEmpty() && key.up.type in listOf(ActionType.NONE, ActionType.TEXT)) key.copy(up = KeyAction.text(displaced.removeFirst())) else key
        })
    }

    private fun letters(arabic: Boolean): KeyboardLayout {
        val lines = if (arabic) listOf(
            listOf("ض","ص","ث","ق","ف","غ","ع","ه","خ","ح","ج"),
            listOf("ش","س","ي","ب","ل","ا","ت","ن","م","ك","ط"),
            listOf("ذ","ء","ؤ","ر","ى","ة","و","ز","ظ","د"),
        ) else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").map { it.map(Char::toString) }
        val columns = if (arabic) 11f else 10f
        val keys = lines.flatMapIndexed { row, letters ->
            val keyWidth = 1f
            val offset = if (arabic && row == 2) 0f else (columns - letters.size) / 2f
            letters.mapIndexed { i, letter ->
                val upper = when (letter) {
                    "ج" -> "چ"; "ك" -> "گ"; "ا" -> "أ"; "ل" -> "لا"; "ه" -> "ة"; "و" -> "ؤ"; "ي" -> "ئ"; "لا" -> "لأ"
                    else -> if (!arabic) letter.uppercase() else ""
                }
                KeySpec(label = letter, tap = KeyAction.text(letter),
                    up = KeyAction.text(upper),
                    down = KeyAction.text(if (arabic && letter == "ظ") "،" else if (arabic && letter == "د") ":" else when (row) { 0 -> digitHints.getOrElse(i) { "" }; 1 -> symbolHints.getOrElse(i) { "" }
                        else -> ((if (arabic) listOf("إ", "آ", "ئ", "لا", "لإ", "أ", "ؤ") else emptyList()) + symbolHints.drop(lines[1].size)).getOrElse(i) { "" } }), x = offset + i * keyWidth, y = row.toFloat(), width = keyWidth)
            }
        }
        val controls = mutableListOf(KeySpec(label = "⌫", tap = KeyAction(ActionType.BACKSPACE),
            up = KeyAction(ActionType.DELETE_WORD), down = KeyAction(ActionType.REDO), x = columns - if (arabic) 1f else 1.5f, y = 2f, width = if (arabic) 1f else 1.5f))
        if (!arabic) controls += KeySpec(label = "∧", tap = KeyAction(ActionType.SHIFT), x = 0f, y = 2f, width = 1.5f)
        return KeyboardLayout(columns, 4f, keys + controls + bottom(columns, 3f, if (arabic) "ar" else "en"))
    }
    private fun numbers(): KeyboardLayout {
        val keys = mutableListOf<KeySpec>()
        fun symbol(text: String, x: Float, y: Float, up: String, down: String = "", width: Float = 1f, height: Float = 1f) {
            keys += KeySpec(label = text, tap = KeyAction.text(if (text == "−") "-" else text),
                up = KeyAction.text(up), down = if (down.isEmpty()) KeyAction() else KeyAction.text(down),
                x = x, y = y, width = width, height = height)
        }
        val common = listOf(listOf("@", "#", "!", "?"), listOf("(", ")", "'", "\""),
            listOf(",", "&", ":", ";"), listOf("_", "%", "×", "÷"))
        val secondary = listOf(listOf("$", "€", "£", "¥"), listOf("[", "]", "{", "}"),
            listOf("<", ">", "«", "»"), listOf("~", "`", "x", "y"))
        common.forEachIndexed { row, values ->
            values.forEachIndexed { col, text ->
                val alternate = when (text) { "×" -> "*"; "÷" -> "/"; else -> "" }
                symbol(text, col.toFloat(), row.toFloat(), secondary[row][col], alternate)
            }
        }
        val digitHeight = 1.25f
        val numberHints = listOf(listOf("^", "°", "²"), listOf("⁄", "·", "±"), listOf("³", "√", "π"))
        listOf("789", "456", "123").forEachIndexed { row, digits -> digits.forEachIndexed { col, digit ->
            symbol(digit.toString(), 4f + col, row * digitHeight, numberHints[row][col], height = digitHeight)
        } }
        symbol("0", 4f, 3 * digitHeight, "∞", width = 2f, height = digitHeight)
        symbol(".", 6f, 3 * digitHeight, "…", height = digitHeight)
        symbol("+", 7f, 0f, "≈", "|")
        symbol("−", 7f, 1f, "–", "′")
        symbol("=", 7f, 2f, "≠", "\\")
        keys += KeySpec(label = "⌫", tap = KeyAction(ActionType.BACKSPACE), up = KeyAction(ActionType.DELETE_WORD),
            down = KeyAction(ActionType.REDO), x = 7f, y = 3f)
        keys += KeySpec(label = "↵", tap = KeyAction(ActionType.ENTER), up = KeyAction(ActionType.SELECT_ALL),
            down = KeyAction(ActionType.SYSTEM_KEYBOARD), x = 7f, y = 4f)
        keys += KeySpec(label = "ABC", tap = KeyAction(ActionType.LETTERS), up = KeyAction(ActionType.SETTINGS),
            down = KeyAction(ActionType.UNDO), x = 0f, y = 4f, width = 2f)
        keys += KeySpec(label = "Space", tap = KeyAction.text(" "), up = KeyAction.text("."), down = KeyAction.text("?"),
            x = 2f, y = 4f, width = 2f)
        val used = keys.flatMap { listOf(it.tap.text, it.up.text) }.toSet()
        val extra = listOf("⁄", "·", "↑", "↓", "←", "→", "↔", "↕", "¢", "₹", "₩", "₽", "₿", "§", "¶", "•", "‰", "‱", "¡", "¿", "†", "‡", "©", "®", "™", "¬", "∑", "∏", "∫", "∂", "∆", "∈", "∉", "∩", "∪").filterNot { it in used }.iterator()
        val expanded = keys.map { if (it.tap.type == ActionType.TEXT && it.down.type == ActionType.NONE && extra.hasNext()) it.copy(down = KeyAction.text(extra.next())) else it }
        return KeyboardLayout(8f, 5f, expanded)
    }
}
