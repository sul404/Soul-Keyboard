package com.example.myapplication

import android.text.InputType
import com.example.myapplication.ime.TextOperations
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.KeyboardOptions
import com.example.myapplication.suggestions.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class KeyboardRegressionTest {
    private val layout = DefaultKeyboardLayouts.get("en")
    private val options = KeyboardOptions()
    private fun TouchTracker.downAt(id: Int, label: String) {
        val key = layout.keys.first { it.label == label }
        down(id, (key.x + key.width / 2) * 100, (key.y + key.height / 2) * 100, 1000f, 400f, layout, options)
    }
    private fun TouchTracker.upAt(id: Int, label: String): KeyAction? {
        val key = layout.keys.first { it.label == label }
        return up(id, (key.x + key.width / 2) * 100, (key.y + key.height / 2) * 100, 24f)
    }
    @Test fun allDefaultLayoutsHaveValidNonOverlappingKeys() {
        listOf("en", "ar", "numbers", "emoji").forEach { assertNull(it, DefaultKeyboardLayouts.get(it).validate()) }
    }
    @Test fun defaultLettersIncludeBasicControlsAndNumbersUseFixedKeyHeight() {
        assertTrue(layout.keys.any { it.tap.type == ActionType.SHIFT })
        listOf("en", "ar").forEach { name ->
            val keys = DefaultKeyboardLayouts.get(name).keys
            assertTrue(keys.any { it.tap.type == ActionType.BACKSPACE })
            assertTrue(keys.any { it.tap.type == ActionType.ENTER })
        }
        val numbers = DefaultKeyboardLayouts.get("numbers")
        assertEquals(1f, numbers.keys.first { it.label == "+" }.height)
        assertEquals(1, numbers.keys.count { it.tap.type == ActionType.ENTER })
        assertEquals(2f, numbers.keys.first { it.label == "0" }.width)
    }
    @Test fun overlappingTwoFingerTypingCommitsBothPointers() {
        val tracker = TouchTracker()
        tracker.downAt(3, "a")
        tracker.downAt(7, "s")
        assertEquals("a", tracker.upAt(3, "a")?.text)
        assertEquals("s", tracker.upAt(7, "s")?.text)
        assertTrue(tracker.activeKeyIds.isEmpty())
    }
    @Test fun reverseReleaseOrderDoesNotLoseEitherFinger() {
        val tracker = TouchTracker()
        tracker.downAt(10, "q"); tracker.downAt(20, "w")
        assertEquals("w", tracker.upAt(20, "w")?.text)
        assertEquals("q", tracker.upAt(10, "q")?.text)
    }
    @Test fun backgroundMarginsStillBelongToTheKey() {
        val tracker = TouchTracker()
        tracker.down(0, 1f, 1f, 1000f, 400f, layout, options)
        assertEquals("q", tracker.up(0, 1f, 1f, 24f)?.text)
    }
    @Test fun twoRightSwipesAreTwoImmediateWordDeletes() {
        val tracker = TouchTracker()
        repeat(2) {
            tracker.down(0, 700f, 200f, 1000f, 400f, layout, options)
            assertEquals(ActionType.DELETE_WORD, tracker.up(0, 750f, 200f, 24f)?.type)
        }
    }
    @Test fun eachPointerKeepsItsOwnSwipeAndKey() {
        val tracker = TouchTracker()
        tracker.downAt(0, "q"); tracker.downAt(1, "a")
        tracker.move(0, 50f, 0f, 24f)
        assertEquals("Q", tracker.up(0, 50f, 0f, 24f)?.text)
        assertEquals("a", tracker.upAt(1, "a")?.text)
    }
    @Test fun cancelNeverCommitsOldPointers() {
        val tracker = TouchTracker()
        tracker.downAt(0, "q"); tracker.cancel()
        assertNull(tracker.upAt(0, "q"))
    }
    @Test fun zonesUseGestureOriginAndRespectHorizontalSplit() {
        assertEquals(0, Gestures.zone(20f, 20f, 400f, 200f, 2, true))
        assertEquals(3, Gestures.zone(390f, 190f, 400f, 200f, 2, true))
        val tracker = TouchTracker()
        tracker.down(0, 700f, 200f, 1000f, 400f, layout, options)
        assertEquals(ActionType.BACKSPACE, tracker.up(0, 300f, 200f, 24f)?.type)
    }
    @Test fun onlyTheCapitalVersionOfTheSameLetterIsHidden() {
        val a = layout.keys.first { it.label == "a" }
        assertEquals("", SwipeLabels.hint(a, KeyAction.text("A")))
        assertEquals("B", SwipeLabels.hint(a, KeyAction.text("B")))
        assertEquals("@", SwipeLabels.hint(a, KeyAction.text("@")))
        val arabic = DefaultKeyboardLayouts.get("ar").keys.first { it.label == "ا" }
        assertEquals("أ", SwipeLabels.hint(arabic, arabic.up))
    }
    @Test fun deletionAndWordBoundsHandleArabicAndSupplementaryCharacters() {
        assertEquals(7, TextOperations.previousWordLength("hello world  "))
        assertEquals(5, TextOperations.previousWordLength("مرحبا عالم "))
        assertEquals("عالم", TextOperations.wordBeforeCursor("مرحبا عالم"))
        assertEquals("board", TextOperations.wordAfterCursor("board next"))
        assertEquals(5, TextOperations.previousWordLength("hi 😀"))
    }
    @Test fun staleCandidatesCannotReplaceTextAtAnotherCursorOrSession() {
        val snapshot = CandidateSnapshot(4, 10, "hel", "lo")
        assertTrue(snapshot.matches(4, 10, 10, "hel", "lo"))
        assertFalse(snapshot.matches(5, 10, 10, "hel", "lo"))
        assertFalse(snapshot.matches(4, 11, 11, "hel", "lo"))
        assertFalse(snapshot.matches(4, 10, 12, "hel", "lo"))
        assertFalse(snapshot.matches(4, 10, 10, "new", "lo"))
    }
    @Test fun passwordsAndNoSuggestionFieldsAreExcluded() {
        assertTrue(SuggestionPrivacy.allowed(InputType.TYPE_CLASS_TEXT))
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            assertFalse(SuggestionPrivacy.allowed(InputType.TYPE_CLASS_TEXT or variation))
        assertFalse(SuggestionPrivacy.allowed(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(SuggestionPrivacy.allowed(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
    }
    @Test fun suggestionsDeduplicateAndInterleaveCompletionAndCorrection() {
        val lookup = object : WordLookup {
            override fun exact(word: String) = "hello"
            override fun prefixes(word: String, count: Int) = listOf("hello", "help", "helmet")
            override fun corrections(word: String, count: Int) = listOf("hello", "held", "hell")
        }
        assertEquals(listOf("Hello", "Help", "Held", "Helmet", "Hell"), SuggestionEngine.suggest("Hel", lookup))
        assertTrue(SuggestionEngine.suggest("h", lookup).isEmpty())
    }
    @Test fun dictionaryDownloadIsGzipDecodedThenVerified() {
        val data = byteArrayOf(68, 105, 99, 1, 0)
        val compressed = ByteArrayOutputStream()
        GZIPOutputStream(compressed).use { it.write(data) }
        val decoded = DictionaryFiles.decompress(ByteArrayInputStream(compressed.toByteArray()))
        val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        assertArrayEquals(data, decoded)
        DictionaryFiles.verify(decoded, sha)
        assertTrue(runCatching { DictionaryFiles.verify(decoded, "0".repeat(64)) }.isFailure)
        assertTrue(runCatching { DictionaryFiles.readLimited(ByteArrayInputStream(ByteArray(10)), 5) }.isFailure)
    }
}

