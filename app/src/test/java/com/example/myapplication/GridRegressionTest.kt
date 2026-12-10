package com.example.myapplication

import com.example.myapplication.keyboard.*
import com.example.myapplication.emoji.EmojiCatalog
import com.example.myapplication.suggestions.DictionaryFiles
import org.junit.Assert.*
import org.junit.Test

class GridRegressionTest {
    private fun key(id: String, x: Float, y: Float = 0f, width: Float = 1f) =
        KeySpec(id = id, label = id, tap = KeyAction.text(id), x = x, y = y, width = width)
    @Test fun everyLanguageAndPageUsesQuarterWidthsAndHasAllControls() {
        for (name in KeyboardLanguages.all.map { it.id } + listOf("numbers", "emoji")) {
            val layout = DefaultKeyboardLayouts.get(name)
            assertNull(name, layout.validate())
            assertTrue(name, layout.keys.all { GridEditing.isQuarter(it.width) && it.height == 1f })
            assertTrue(name, layout.keys.any { it.tap.type == ActionType.ENTER })
            if (name != "emoji") assertTrue(name, layout.keys.any { it.tap.type == ActionType.BACKSPACE })
        }
        KeyboardLanguages.all.forEach { language -> assertNotNull(DictionaryFiles.entry(language.dictionary!!)) }
    }
    @Test fun freeWidthsAreAllowedAndVariableHeightsAreRejected() {
        val layout = KeyboardLayout(4f, 3f, listOf(key("a", 0f)))
        assertNull(layout.copy(keys = listOf(key("a", 0f, width = 1.2f))).validate())
        assertNotNull(layout.copy(keys = listOf(key("a", 0f).copy(height = 2f))).validate())
        assertNull(layout.copy(keys = listOf(key("a", 0f, width = .25f))).validate())
    }
    @Test fun dropOnOccupiedCellSwapsKeys() {
        val layout = KeyboardLayout(4f, 3f, listOf(key("a", 0f), key("b", 1f)))
        val next = GridEditing.drop(layout, "a", 1.5f, .5f)!!
        assertEquals(1f, next.keys.first { it.id == "a" }.x)
        assertEquals(0f, next.keys.first { it.id == "b" }.x)
        assertEquals(layout, GridEditing.drop(next, "a", .5f, .5f))
    }
    @Test fun differentWidthsSwapAndNeighboursSlideWithoutOverlap() {
        val layout = KeyboardLayout(4f, 3f, listOf(key("a", 0f, width = 2f), key("b", 2f), key("c", 3f)))
        val next = GridEditing.drop(layout, "a", 2.5f, .5f)!!
        assertNull(next.validate())
        assertEquals(listOf("b", "a", "c"), next.keys.sortedBy { it.x }.map { it.id })
        assertEquals(2f, next.keys.first { it.id == "a" }.width)
    }
    @Test fun crossRowSwapRetainsEveryKeyOnce() {
        val layout = KeyboardLayout(4f, 3f, listOf(key("a", 0f, width = 2f), key("b", 2f),
            key("c", 0f, 1f), key("d", 1f, 1f)), mapOf(0 to RowGrid(4), 1 to RowGrid(4)))
        val next = GridEditing.drop(layout, "a", .5f, 1.5f)!!
        assertNull(next.validate())
        assertEquals(layout.keys.map { it.id }.toSet(), next.keys.map { it.id }.toSet())
        assertEquals(1f, next.keys.first { it.id == "a" }.y)
        assertEquals(0f, next.keys.first { it.id == "c" }.y)
    }
    @Test fun impossibleSwapAndOutOfGridDropDoNotChangeLayout() {
        val layout = KeyboardLayout(4f, 3f, listOf(key("a", 0f, width = 2f), key("b", 0f, 1f), key("c", 1f, 1f, 3f)))
        assertNull(GridEditing.drop(layout, "a", .5f, 1.5f))
        assertNull(GridEditing.drop(layout, "a", -1f, 0f))
        assertEquals(2f, layout.keys.first().width)
    }
    @Test fun rowConfigurationPacksFromRequestedSideAndRejectsInsufficientSpace() {
        val layout = KeyboardLayout(10f, 3f, listOf(key("a", 0f), key("b", 1f)))
        val result = GridEditing.configureRow(layout, 0, RowGrid(4, .5f, true))!!
        assertEquals(5.5f, result.keys.first().x)
        assertEquals(6.5f, result.keys.last().x)
        assertNull(GridEditing.configureRow(layout, 0, RowGrid(1)))
        assertNull(GridEditing.configureRow(layout, 0, RowGrid(10, .25f)))
        assertEquals(3f, GridEditing.maxWidth(result, result.keys.last()))
    }
    @Test fun resizingStopsAtTheNextKeyAndRowBoundary() {
        val layout = KeyboardLayout(8f, 3f, listOf(key("a", 1f), key("b", 3.25f)), mapOf(0 to RowGrid(6, 1f)))
        assertEquals(2.25f, GridEditing.maxWidth(layout, layout.keys.first()))
        assertEquals(3.75f, GridEditing.maxWidth(layout, layout.keys.last()))
    }
    @Test fun legacyMigrationPreservesActionsAndIdsWithoutReintroducingDeletedKeys() {
        val old = KeyboardLayout(10f, 4f, listOf(key("space", 4.2f, 3f, 3.6f).copy(up = KeyAction.text("?")),
            key("x", 7.8f, 3f, .8f), key("enter", 8.6f, 3f, 1.4f).copy(height = .7f)))
        val migrated = GridEditing.migrate(old)
        assertNull(migrated.validate())
        assertEquals(old.keys.map { it.id }.toSet(), migrated.keys.map { it.id }.toSet())
        assertEquals("?", migrated.keys.first { it.id == "space" }.up.text)
        assertTrue(migrated.keys.all { it.width * 4 % 1f == 0f && it.height == 1f })
    }
    @Test fun officialUnicodeSnapshotParsesFlagsSkinTonesAndJoinedSequences() {
        val catalog = EmojiCatalog.parse(javaClass.getResource("/emoji-test.txt")!!.readText())
        assertTrue(catalog.entries.size > 3000)
        assertTrue(catalog.groups.size >= 9)
        assertTrue(catalog.entries.any { it.text == "😀" })
        assertTrue(catalog.entries.any { it.text == "👍🏽" })
        assertTrue(catalog.entries.any { it.text == "🇮🇶" })
        assertTrue(catalog.entries.any { it.text.contains('\u200d') })
        assertEquals(catalog.entries.size, catalog.entries.map { it.text }.distinct().size)
        assertTrue(catalog.entries.all { it.name.isNotBlank() })
    }
    @Test fun emojiParserRejectsHtmlTruncationAndInvalidCodePoints() {
        for (text in listOf("<html>error</html>", "# Version: 18.0", "# Version: 18.0\n# group: Test\n110000 ; fully-qualified # bad E1.0 bad")) {
            assertTrue(runCatching { EmojiCatalog.parse(text) }.isFailure)
        }
    }
}
