package com.example.myapplication

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Looper
import android.text.InputType
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import com.example.myapplication.ime.SoulInputMethodService
import java.time.Duration
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import com.example.myapplication.keyboard.KeyHighlightStyle
import com.example.myapplication.keyboard.PressFade
import com.example.myapplication.settings.KeyboardOptions
import com.example.myapplication.settings.KeyboardPreferences
import com.example.myapplication.settings.SoulThemes
import com.example.myapplication.suggestions.CandidatesView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalculatorAppearanceTest {
    @Test fun roundedKeySurfaceShowsTheResultAndRestoresFeedbackAfterwards() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bar = CandidatesView(activity)
        bar.style(KeyboardOptions())
        val end = bar.getChildAt(1) as TextView
        var insertions = 0
        bar.showRecent("×")
        assertFalse(end.isClickable)
        end.measure(MeasureSpec.makeMeasureSpec(86, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(32, MeasureSpec.EXACTLY))
        end.layout(0, 0, 86, 32)
        val surface = Bitmap.createBitmap(86, 32, Bitmap.Config.ARGB_8888)
        end.draw(Canvas(surface))
        assertEquals(0, Color.alpha(surface.getPixel(0, 0)))
        assertEquals(255 * 25 / 100, Color.alpha(surface.getPixel(12, 16)))
        bar.showCalculation("25") { insertions++ }
        assertEquals("25", end.text.toString())
        assertTrue(end.performClick())
        assertEquals(1, insertions)
        bar.showCalculation(null)
        assertEquals("×", end.text.toString())
        assertFalse(end.isClickable)
    }

    @Test fun keyboardWaitsThenInsertsAtTheEndOfTheFormulaAfterMovingBack() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        KeyboardPreferences(activity).let { it.save(it.load().copy(suggestions = false)) }
        val service = Robolectric.buildService(SoulInputMethodService::class.java).create().get()
        try {
            val editor = EditText(activity).apply { setText("5×5 "); setSelection(4) }
            val connection = object : BaseInputConnection(editor, true) {
                override fun getEditable() = editor.text
            }
            val info = EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT
                initialSelStart = 4
                initialSelEnd = 4
            }
            ReflectionHelpers.setField(service, "mStartedInputConnection", connection)
            ReflectionHelpers.setField(service, "mInputEditorInfo", info)
            service.onStartInput(info, false)
            val root = service.onCreateInputView() as ViewGroup
            activity.setContentView(root)
            service.onStartInputView(info, false)
            val strip = (root.getChildAt(0) as ViewGroup).getChildAt(0) as CandidatesView
            val end = strip.getChildAt(1) as TextView
            val main = shadowOf(Looper.getMainLooper())
            fun waitForCalculation() {
                ReflectionHelpers.getField<Future<*>?>(service, "calculationQuery")?.get(3, TimeUnit.SECONDS)
                main.idle()
            }

            main.idleFor(Duration.ofMillis(1000))
            waitForCalculation()
            assertFalse(end.isClickable)

            editor.setSelection(2)
            service.onUpdateSelection(4, 4, 2, 2, -1, -1)
            main.idleFor(Duration.ofMillis(999))
            assertFalse(end.isClickable)
            main.idleFor(Duration.ofMillis(1))
            waitForCalculation()
            assertEquals("25", end.text.toString())
            assertTrue(end.performClick())
            assertEquals("5×5=25 ", editor.text.toString())
        } finally { service.onDestroy() }
    }

    @Test fun outlineUsesTheSameFadeButDoesNotPaintTheCenter() {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val start = PressFade.highlight(Color.WHITE, Color.YELLOW, PressFade.level(100, 100, 200), 100)
        val end = PressFade.highlight(Color.WHITE, Color.YELLOW, PressFade.level(300, 100, 200), 100)
        PressFade.drawBorder(canvas, Paint(Paint.ANTI_ALIAS_FLAG), RectF(4f, 4f, 36f, 36f), 4f, 2f, start)
        assertEquals(Color.BLACK, bitmap.getPixel(20, 20))
        assertEquals(start, bitmap.getPixel(20, 5))
        assertEquals(0, Color.alpha(end))

        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val preferences = KeyboardPreferences(activity)
        val options = preferences.load()
        assertEquals(KeyHighlightStyle.FILL, options.highlightStyle)
        assertEquals(25, options.keyOpacity)
        assertEquals(60, options.highlightOpacity)
        preferences.save(options.copy(highlightStyle = KeyHighlightStyle.BORDER))
        assertEquals(KeyHighlightStyle.BORDER, preferences.load().highlightStyle)
        val blackGold = SoulThemes.presets.single { it.name == "Black & Gold" }
        val whiteGold = SoulThemes.presets.single { it.name == "White & Gold" }
        assertEquals(Color.rgb(223, 184, 103), blackGold.colors.text)
        assertEquals(Color.rgb(133, 96, 25), whiteGold.colors.text)
        assertTrue(SoulThemes.presets.none { it.name == "Midnight" || it.name == "Pure Black" })
        preferences.prefs.edit().remove("themeDefaults39").putString("themeName", "Midnight")
            .putString("selectedThemeTile", "preset:Midnight").putInt("keyOpacity", 50).putInt("highlightOpacity", 77).commit()
        val migrated = preferences.load()
        assertEquals("Inkwell", migrated.colors.name)
        assertEquals(25, migrated.keyOpacity)
        assertEquals(77, migrated.highlightOpacity)
    }
}
