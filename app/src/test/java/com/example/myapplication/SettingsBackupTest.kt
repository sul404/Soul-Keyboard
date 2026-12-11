package com.example.myapplication

import android.content.Context
import com.example.myapplication.keyboard.KeyAction
import com.example.myapplication.settings.KeyboardPreferences
import com.example.myapplication.settings.LayoutDraft
import com.example.myapplication.settings.LayoutDraftStore
import com.example.myapplication.settings.SettingsBackup
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SettingsBackupTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test fun restoresAnActiveCustomLayoutDraftAndAppearanceWithoutTouchingOmittedClipboard() {
        val store = KeyboardPreferences(context)
        val options = store.load().copy(vibrationStrength = 71, showZones = false)
        store.save(options)
        store.prefs.edit().putString("appThemeChoice", "silver").commit()
        val profile = store.createLayout("المفضلة", "ar")
        val base = store.layout(profile.id)
        val edited = base.copy(keys = base.keys.mapIndexed { index, key ->
            if (index == 0) key.copy(tap = KeyAction.text("🙂")) else key
        })
        store.saveLayout(profile.id, edited)
        val studio = LayoutDraftStore(context)
        val draft = LayoutDraft(profile.id, "مسودة", "ar", edited)
        studio.save(draft)
        studio.openId = profile.id
        prefs("soul_emoji").edit().putString("recent", "🙂\n✨").putBoolean("automatic", false).commit()

        val backup = SettingsBackup.read(SettingsBackup.encode(context, false).inputStream())
        assertFalse(backup.includesClipboard)
        store.prefs.edit().clear().putInt("theme", 2).commit()
        prefs("soul_layout_studio").edit().clear().commit()
        prefs("soul_emoji").edit().putString("version", "Installed pack").remove("recent").commit()
        val clipboard = prefs("clipboard_history")
        clipboard.edit().putString("items", "[\"keep me\"]").commit()
        SettingsBackup.restore(context, backup)

        assertEquals(profile.id, store.activeLayout("ar"))
        assertEquals(edited, store.layout(profile.id))
        assertEquals(draft.copy(layout = edited.copy(rowGrids = emptyMap())), studio.read(profile.id))
        assertEquals(profile.id, studio.openId)
        assertEquals(71, store.load().vibrationStrength)
        assertFalse(store.load().showZones)
        assertEquals("silver", store.prefs.getString("appThemeChoice", null))
        assertFalse(store.prefs.contains("theme"))
        assertEquals("🙂\n✨", prefs("soul_emoji").getString("recent", null))
        assertEquals("Installed pack", prefs("soul_emoji").getString("version", null))
        assertEquals("[\"keep me\"]", clipboard.getString("items", null))
    }

    @Test fun rejectsWrongKnownPreferenceTypeBeforeChangingSettings() {
        val store = KeyboardPreferences(context)
        store.load()
        store.prefs.edit().putInt("soundVolume", 47).commit()
        val data = JSONObject(SettingsBackup.encode(context, false).decodeToString())
        data.getJSONObject("preferences").getJSONObject("soul_keyboard")
            .put("soundVolume", JSONObject().put("type", "string").put("value", "0"))
        assertTrue(runCatching { SettingsBackup.read(data.toString().byteInputStream()) }.isFailure)
        assertEquals(47, store.load().soundVolume)
    }
}
