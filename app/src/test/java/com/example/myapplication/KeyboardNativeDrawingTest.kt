package com.example.myapplication

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.*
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
class KeyboardNativeDrawingTest {
    @Test fun everyBundledIconAndLauncherInflatesAndDrawsNatively() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bitmap = Bitmap.createBitmap(648, 648, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        R.drawable::class.java.fields.filter { it.name.startsWith("ic_") }.forEach { field ->
            val drawable = activity.getDrawable(field.getInt(null))!!
            drawable.setBounds(0, 0, 648, 648)
            drawable.draw(canvas)
        }
        val logo = activity.getDrawable(R.mipmap.ic_launcher)!!
        bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
        logo.setBounds(0, 0, 648, 648); logo.draw(canvas)
        val folder = java.io.File("build/reports/native-drawing").apply { mkdirs() }
        java.io.File(folder, "logo.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    @Test fun allKeyboardIconsDrawOnNativeCanvas() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        for (language in listOf("en", "ar", "fr", "de", "ur", "numbers", "emoji")) {
            val view = SoulKeyboardView(activity)
            activity.setContentView(view)
            view.renderLayout(DefaultKeyboardLayouts.get(language), KeyboardOptions(showZones = true), enterLabel = "Search", locale = java.util.Locale.forLanguageTag(language))
            view.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 1080, 600)
            val bitmap = Bitmap.createBitmap(1080, 600, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            assertTrue(bitmap.getPixel(20, 20) != 0)
            val folder = java.io.File("build/reports/native-drawing").apply { mkdirs() }
            java.io.File(folder, "$language.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
