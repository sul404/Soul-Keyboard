package com.example.myapplication

import android.app.Activity
import android.content.Context
import android.widget.GridView
import android.widget.TextView
import android.view.View
import android.view.ViewGroup
import com.example.myapplication.emoji.*
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SettingsAndEmojiRegressionTest {
    private lateinit var activity: Activity
    private lateinit var repository: EmojiRepository
    private val bytes get() = javaClass.getResource("/emoji-test.txt")!!.readBytes()
    @Before fun setup() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE).edit().clear().commit()
        repository = EmojiRepository.get(activity)
        repository.releaseMemory(); repository.setAutomatic(true)
    }
    @Test fun languageSelectionCyclesOnlyEnabledLanguagesAndCannotBeEmpty() {
        val store = KeyboardPreferences(activity)
        store.setLayoutEnabled("en", false)
        store.setLayoutEnabled("fr", true)
        store.setLayoutEnabled("tr", true)
        store.setLanguage("fr")
        assertEquals("fr", store.language())
        assertEquals("tr", store.nextLanguage("fr"))
        assertEquals("ar", store.nextLanguage("tr"))
        store.setLayoutEnabled("fr", false)
        store.setLayoutEnabled("tr", false)
        assertEquals("ar", store.language())
        store.setLayoutEnabled("ar", false)
        assertEquals(listOf("ar"), store.enabledLayouts())
    }
    @Test fun gridRowSettingsAndZeroBottomSpacePersist() {
        val store = KeyboardPreferences(activity)
        val original = DefaultKeyboardLayouts.get("en")
        val narrower = original.copy(keys = original.keys.map { if (it.y == 1f) it.copy(width = 1f) else it })
        val next = GridEditing.configureRow(narrower, 1, RowGrid(9, .5f, true))!!
        store.saveLayout("en", next)
        store.save(store.load().copy(bottomGapQuarters = 0))
        assertEquals(next, KeyboardPreferences(activity).layout("en"))
        assertEquals(0, KeyboardPreferences(activity).load().bottomGapQuarters)
        store.save(store.load().copy(bottomGapQuarters = 6))
        assertEquals(6, KeyboardPreferences(activity).load().bottomGapQuarters)
    }
    @Test fun oldJsonIsMigratedOnceAndBackupIsKept() {
        val store = KeyboardPreferences(activity)
        val old = """{"columns":10,"rows":4,"keys":[{"id":"custom","label":"mine","tap":{"type":"TEXT","text":"yes"},"x":0,"y":0,"width":1.2,"height":1}]}"""
        store.prefs.edit().putString("layout_en", old).commit()
        val layout = store.layout("en")
        assertEquals("yes", layout.keys.single().tap.text)
        assertEquals(1.25f, layout.keys.single().width)
        assertEquals(old, store.prefs.getString("layout_legacy_en", ""))
        assertEquals(layout, store.layout("en"))
    }
    @Test fun failedEmojiUpdateAndMemoryReleasePreserveInstalledCatalog() {
        val catalog = repository.update { bytes }
        assertTrue(repository.installed())
        assertEquals(catalog, repository.load())
        assertFalse(repository.updateDue())
        assertTrue(runCatching { repository.update { "<html>error</html>".toByteArray() } }.isFailure)
        assertEquals(catalog, repository.load())
        repository.remember("👍🏽")
        repository.releaseMemory()
        assertTrue(repository.installed())
        assertEquals(catalog, repository.load())
        assertEquals(listOf("👍🏽"), repository.recent())
        repository.setAutomatic(false)
        assertFalse(repository.updateDue(Long.MAX_VALUE))
    }
    @Test fun concurrentEmojiDownloadCannotOverwritePendingUpdate() {
        val installed = repository.update { bytes }
        val entered = CountDownLatch(1); val release = CountDownLatch(1)
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit<Boolean> {
                runCatching { repository.update { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); bytes } }.isFailure
            }
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            assertThrows(IllegalStateException::class.java) { repository.update { bytes } }
            assertEquals(installed, repository.load())
            release.countDown()
            assertFalse(result.get(10, TimeUnit.SECONDS))
            assertTrue(repository.installed())
        } finally { release.countDown(); worker.shutdownNow() }
    }
    @Test fun browserCommitsWholeEmojiAndHasWorkingLettersReturn() {
        val catalog = repository.update { bytes }
        val actions = mutableListOf<KeyAction>()
        val browser = EmojiBrowserView(activity, catalog, repository, keyboardThemes.first(), { actions += it })
        activity.setContentView(browser)
        browser.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
        browser.layout(0, 0, 1000, 400)
        val grid = browser.getChildAt(1) as GridView
        grid.performItemClick(grid.getChildAt(0), 0, 0)
        assertEquals(KeyAction.text(catalog.entries.first().text), actions.first())
        val bottom = browser.getChildAt(2) as ViewGroup
        (bottom.getChildAt(0) as TextView).performClick()
        assertEquals(ActionType.LETTERS, actions.last().type)
        assertEquals(catalog.entries.first().text, repository.recent().first())
        assertTrue(grid.childCount < catalog.entries.size)
    }
    @Test fun customLayoutsPersistLanguageAndSelectionWithoutReplacingDefault() {
        val store = KeyboardPreferences(activity)
        val first = store.createLayout("My Arabic", "ar")
        assertEquals("ar", store.layoutLanguage(first.id))
        assertEquals(first.id, store.activeLayout("ar"))
        assertEquals(DefaultKeyboardLayouts.get("ar"), store.layout(first.id))
        val second = store.createLayout("Second Arabic", "ar")
        store.useLayout(first.id)
        assertEquals(first.id, KeyboardPreferences(activity).activeLayout("ar"))
        store.deleteLayout(first.id)
        assertEquals("ar", store.activeLayout("ar"))
        assertTrue(store.profiles().any { it.id == second.id })
    }
    @Test fun customThemeAndHighlightDurationPersist() {
        val store = KeyboardPreferences(activity)
        val colors = KeyboardTheme(background = 1, key = 2, text = 3, accent = 4, suggestions = 5, pressed = 6, invertedText = 7)
        store.save(store.load().copy(colors = colors, feedbackMillis = 900))
        assertEquals(colors, KeyboardPreferences(activity).load().colors)
        assertEquals(900, KeyboardPreferences(activity).load().feedbackMillis)
    }

}
