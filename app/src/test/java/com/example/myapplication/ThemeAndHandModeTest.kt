package com.example.myapplication

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.myapplication.settings.*
import com.example.myapplication.keyboard.*
import com.example.myapplication.suggestions.*
import com.example.myapplication.ime.SoulInputMethodService
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ThemeAndHandModeTest {
    private lateinit var activity: Activity
    @Before fun setup() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE).edit().clear().commit()
    }
    @Test fun themeRoundTripAndInvalidFileDoNotAlterOptions() {
        assertEquals(9, SoulThemes.presets.size)
        SoulThemes.presets.forEach { theme ->
            assertEquals(theme, SoulThemes.decode(SoulThemes.encode(theme)))
            val custom = theme.apply(KeyboardOptions()).copy(highlightOpacity = 29, keyOpacity = 3)
            val saved = SoulThemes.current("Personal", custom)
            assertEquals(saved, SoulThemes.decode(SoulThemes.encode(saved)))
            assertEquals(29, saved.apply(KeyboardOptions()).highlightOpacity)
        }
        assertTrue(runCatching { SoulThemes.decode("{}") }.isFailure)
        assertTrue(runCatching { SoulThemes.decode(SoulThemes.encode(SoulThemes.presets[0]).replace("\"version\": 1", "\"version\": 20")) }.isFailure)
    }
    @Test fun independentHighlightWorksWithInvisibleKeys() {
        val pressed = Color.CYAN
        assertEquals(pressed, PressFade.surface(Color.BLACK, pressed, pressed, 1f, 0, 100))
        assertEquals(0, Color.alpha(PressFade.surface(Color.BLACK, pressed, pressed, 0f, 0, 100)))
        assertEquals(Color.BLACK, PressFade.surface(Color.BLACK, pressed, pressed, 1f, 100, 0))
        assertTrue(Color.alpha(PressFade.surface(Color.BLACK, pressed, pressed, .5f, 0, 100)) in 120..130)
    }
    @Test fun normalMessagingFlagsAllowSuggestionsButPasswordsNeverDo() {
        val flags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        assertTrue(SuggestionPrivacy.forSuggestions(flags)); assertFalse(SuggestionPrivacy.allowed(flags))
        listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD).forEach { assertFalse(SuggestionPrivacy.forSuggestions(flags or it)) }
    }
    @Test fun moreOnlyAppearsOnEmojiAndOneHandActionsAdjustActualPanel() {
        val service = Robolectric.buildService(SoulInputMethodService::class.java).create().get()
        try {
            val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
            ReflectionHelpers.setField(service, "mInputEditorInfo", info)
            service.onStartInput(info, false)
            val root = service.onCreateInputView() as FrameLayout
            activity.setContentView(root); service.onStartInputView(info, false)
            val body = root.getChildAt(0) as LinearLayout
            val bar = body.getChildAt(0) as CandidatesView
            val keyboard = body.getChildAt(1) as SoulKeyboardView
            assertEquals(View.VISIBLE, bar.visibility)
            keyboard.onAction(KeyAction(ActionType.ONE_HAND_LEFT)); shadowOf(Looper.getMainLooper()).idle()
            assertEquals(Gravity.LEFT, (body.layoutParams as FrameLayout.LayoutParams).gravity)
            assertTrue(body.layoutParams.width < service.resources.displayMetrics.widthPixels)
            keyboard.onAction(KeyAction(ActionType.ONE_HAND_RIGHT)); shadowOf(Looper.getMainLooper()).idle()
            assertEquals(Gravity.RIGHT, (body.layoutParams as FrameLayout.LayoutParams).gravity)
            keyboard.onAction(KeyAction(ActionType.ONE_HAND_OFF)); shadowOf(Looper.getMainLooper()).idle()
            assertEquals(service.resources.displayMetrics.widthPixels, body.layoutParams.width)
            keyboard.onAction(KeyAction(ActionType.EMOJI)); shadowOf(Looper.getMainLooper()).idle()
            assertTrue(bar.emojiMore)
            assertEquals("More", ((bar.getChildAt(0) as LinearLayout).getChildAt(0) as TextView).text.toString())
            keyboard.onAction(KeyAction(ActionType.LETTERS)); shadowOf(Looper.getMainLooper()).idle()
            assertFalse(bar.emojiMore)
        } finally { service.onDestroy() }
    }
    @Test fun stockZonesVisibleAndPreferencesKeepCustomChoices() {
        val store = KeyboardPreferences(activity)
        val first = store.load(); assertTrue(first.showZones); assertTrue(first.splitZones); assertEquals(4, first.zones.size)
        store.save(first.copy(showZones = false, highlightOpacity = 23, oneHand = "left"))
        assertFalse(store.load().showZones); assertEquals(23, store.load().highlightOpacity); assertEquals("left", store.load().oneHand)
    }
}
