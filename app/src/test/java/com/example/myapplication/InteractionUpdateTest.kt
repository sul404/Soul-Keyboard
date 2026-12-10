package com.example.myapplication

import com.example.myapplication.keyboard.*
import com.example.myapplication.ime.TextOperations
import org.junit.Assert.*
import org.junit.Test

class InteractionUpdateTest {
    @Test fun arabicMatchesReferenceRowsAndBottomPattern() {
        val layout = DefaultKeyboardLayouts.get("ar")
        assertEquals(11f, layout.columns)
        assertEquals("ضصثقفغعهخحج", layout.keys.filter { it.y == 0f }.sortedBy { it.x }.joinToString("") { it.label })
        assertEquals("شسيبلاتنمكط", layout.keys.filter { it.y == 1f }.sortedBy { it.x }.joinToString("") { it.label })
        assertEquals("ذءؤرىةوزظد⌫", layout.keys.filter { it.y == 2f }.sortedBy { it.x }.joinToString("") { it.label })
        assertEquals(listOf("123", "AR", "العربية", "Clipboard", "←"), layout.keys.filter { it.y == 3f }.sortedBy { it.x }.map { it.label })
    }
    @Test fun languageBottomRowsChangeOnlySpaceWidth() {
        val expected = DefaultKeyboardLayouts.get("en").keys.filter { it.y == 3f }.sortedBy { it.x }
        KeyboardLanguages.all.forEach { language ->
            val layout = DefaultKeyboardLayouts.get(language.id)
            val row = layout.keys.filter { it.y == layout.rows - 1 }.sortedBy { it.x }
            assertEquals(expected.map { it.tap.type }, row.map { it.tap.type })
            row.forEachIndexed { index, key ->
                if (key.tap.text == " ") assertEquals(layout.columns - 5, key.width)
                else assertEquals(expected[index].width, key.width)
            }
            assertEquals(layout.columns.toDouble(), row.sumOf { it.width.toDouble() }, .001)
        }
    }
    @Test fun defaultRowOffsetIsReportedAndRowsMoveWithTheirSettings() {
        val layout = DefaultKeyboardLayouts.get("en")
        assertEquals(RowGrid(9, .5f), layout.row(1))
        val moved = GridEditing.moveRow(layout, 1, 0)!!
        assertEquals(layout.row(1), moved.row(0))
        assertEquals("asdfghjkl", moved.keys.filter { it.y == 0f }.sortedBy { it.x }.joinToString("") { it.label })
        assertEquals(layout, GridEditing.moveRow(moved, 0, 1))
    }
    @Test fun addTopAndBottomThenDeleteRestoresAllKeyCoordinates() {
        val original = DefaultKeyboardLayouts.get("ar")
        val top = GridEditing.insertRow(original, true)!!
        assertTrue(top.keys.all { it.y >= 1 })
        assertEquals(original, GridEditing.deleteRow(top, 0))
        val bottom = GridEditing.insertRow(original, false)!!
        assertEquals(original.keys, bottom.keys)
        assertEquals(original, GridEditing.deleteRow(bottom, 4))
        val removed = GridEditing.deleteRow(original, 1)!!
        assertNull(removed.validate())
        assertEquals(original.keys.size - 11, removed.keys.size)
        assertEquals(original.keys.filter { it.y == 2f }.map { it.id }, removed.keys.filter { it.y == 1f }.map { it.id })
    }
    @Test fun shiftIsOneShotUnlessLockedAndPunctuationDoesNotConsumeIt() {
        val shift = ShiftState()
        shift.tap(); assertTrue(shift.active)
        shift.typed(" "); shift.typed("."); assertTrue(shift.active)
        shift.typed("a"); assertFalse(shift.active)
        shift.lock(); shift.typed("abc"); assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.tap(); assertFalse(shift.active)
    }
    @Test fun deleteWordIncludesBothSidesOfCursorWithUnicodeMarks() {
        assertEquals(3 to 5, TextOperations.wordDeletion("one key", "board two"))
        assertEquals(0 to 8, TextOperations.wordDeletion("one ", "keyboard two"))
        assertEquals(8 to 0, TextOperations.wordDeletion("one keyboard", " two"))
        assertEquals(10 to 0, TextOperations.wordDeletion("one keyboard  ", ""))
        assertEquals(2 to 3, TextOperations.wordDeletion("مر", "حبًا".take(3)))
    }
}
