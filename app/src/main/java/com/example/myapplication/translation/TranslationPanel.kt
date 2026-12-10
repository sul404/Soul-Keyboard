package com.example.myapplication.translation

import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.*
import com.example.myapplication.R
import com.example.myapplication.ime.TextOperations
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.SettingsStrings
import com.google.mlkit.nl.translate.*

/** Keeps source text in memory while updating the composing sentence directly in the host. */
class TranslationPanel(context: Context, theme: KeyboardTheme, initialLanguage: String,
    private val publish: (String) -> Boolean, private val finish: () -> Unit, private val enter: () -> Unit, private val closePanel: () -> Unit, private val settings: () -> Unit) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private var source = prefs.getString("translateSource", initialLanguage)?.takeIf { it in TranslationModels.languages } ?: "en"
    private var target = prefs.getString("translateTarget", if (source == "en") "ar" else "en")?.takeIf { it in TranslationModels.languages } ?: "en"
    private var client: Translator? = null
    private var generation = 0
    private var configuration = 0
    private var ready = false
    private var disposed = false
    private var translating = false
    private var output = ""
    private val undo = ArrayDeque<String>()
    private val redo = ArrayDeque<String>()
    private var restoring = false
    private var clearing = false
    private var enterPending = false
    private val runTranslation = Runnable { translate() }
    private val input = EditText(context).apply {
        textSize = 14f; setTextColor(theme.text); setHintTextColor(theme.accent)
        hint = tr("Type a sentence…"); setSingleLine(true)
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(12).toFloat(); setColor(theme.key)
        }
        showSoftInputOnFocus = false; setPadding(dp(8), 0, dp(8), 0)
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        setSingleLine(true)
        filters = arrayOf(android.text.InputFilter.LengthFilter(2000))
    }
    private val result = TextView(context).apply { textSize = 13f; setTextColor(theme.suggestions); maxLines = 2; setPadding(dp(8), 0, dp(8), 0) }
    private val sourceButton = Button(context)
    private val targetButton = Button(context)
    private lateinit var download: ImageButton
    private lateinit var commit: ImageButton
    init {
        orientation = VERTICAL; setBackgroundColor(theme.background)
        val toolbar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        fun icon(resource: Int, title: String, block: () -> Unit): ImageButton = ImageButton(context).apply {
            setImageResource(resource); imageTintList = android.content.res.ColorStateList.valueOf(theme.text)
            background = null; setPadding(dp(5), dp(7), dp(5), dp(7)); contentDescription = tr(title); if (android.os.Build.VERSION.SDK_INT >= 26) tooltipText = tr(title)
            isSoundEffectsEnabled = false; setOnClickListener { block() }
            toolbar.addView(this, LayoutParams(dp(28), -1))
        }
        icon(R.drawable.ic_arrow_left, "Close translation") { closePanel() }
        fun languageButton(button: Button, from: Boolean) {
            button.textSize = 12f; button.setTextColor(theme.text); button.background = null; button.minWidth = 0; button.minimumWidth = 0; button.setPadding(0,0,0,0)
            toolbar.addView(button, LayoutParams(dp(30), -1))
            button.setOnClickListener {
                val menu = PopupMenu(context, button)
                TranslationModels.languages.forEachIndexed { i, code -> menu.menu.add(0, i, i, TranslationModels.name(code)) }
                menu.setOnMenuItemClickListener { item ->
                    val code = TranslationModels.languages[item.itemId]
                    if (from) source = code else target = code
                    configure(); true
                }; menu.show()
            }
        }
        languageButton(sourceButton, true)
        toolbar.addView(input, LayoutParams(0, -1, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
        languageButton(targetButton, false)
        download = icon(R.drawable.ic_download, "Download languages over Wi-Fi") { downloadModels() }
        icon(R.drawable.ic_settings, "Translation settings") {
            val menu = PopupMenu(context, targetButton)
            menu.menu.add(0, 0, 0, tr("Swap languages"))
            menu.menu.add(0, 1, 1, tr("Translation settings"))
            menu.setOnMenuItemClickListener {
                if (it.itemId == 0) { val previous = source; source = target; target = previous; configure() } else settings()
                true
            }; menu.show()
        }
        commit = icon(R.drawable.ic_check, "Finish sentence") { commit() }
        addView(toolbar, LayoutParams(-1, -1))
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (!restoring && !disposed) { undo.addLast(s.toString()); while (undo.size > 5) undo.removeFirst(); redo.clear() }
            }
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                generation++; output = ""; commit.isEnabled = false; handler.removeCallbacks(runTranslation)
                if (disposed || clearing) return
                enterPending = false
                if (s.isNullOrEmpty() && !publish("")) { closePanel(); return }
                if (ready) { result.text = ""; handler.postDelayed(runTranslation, 300) }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        configure()
    }
    private fun configure() {
        generation++; handler.removeCallbacks(runTranslation); client?.close(); client = null; ready = false; output = ""; commit.isEnabled = false
        sourceButton.text = source.uppercase(java.util.Locale.ROOT); sourceButton.contentDescription = TranslationModels.name(source)
        targetButton.text = target.uppercase(java.util.Locale.ROOT); targetButton.contentDescription = TranslationModels.name(target)
        prefs.edit().putString("translateSource", source).putString("translateTarget", target).apply()
        val token = ++configuration
        TranslationModels.installed { models, error ->
            if (!disposed && token == configuration) {
                ready = source == target || (models != null && source in models && target in models)
                download.visibility = if (ready) GONE else VISIBLE
                result.text = tr(error ?: if (ready) "" else "Download the selected languages to translate offline.")
                if (!ready) Toast.makeText(context, result.text, Toast.LENGTH_LONG).show()
                if (ready) { if (source != target) client = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()); translate() }
            }
        }
    }
    private fun downloadModels() {
        download.isEnabled = false; result.text = tr("Downloading over Wi-Fi…"); Toast.makeText(context, result.text, Toast.LENGTH_SHORT).show()
        val from = source; val to = target
        TranslationModels.download(from) { first ->
            if (!first) { if (!disposed) { download.isEnabled = true; result.text = tr("Download failed. Check Wi-Fi and try again."); Toast.makeText(context, result.text, Toast.LENGTH_LONG).show() }; return@download }
            TranslationModels.download(to) { ok -> if (!disposed) { download.isEnabled = true; if (ok) configure() else { result.text = tr("Download failed. Check Wi-Fi and try again."); Toast.makeText(context, result.text, Toast.LENGTH_LONG).show() } } }
        }
    }
    private fun translate() {
        if (disposed || !ready) return
        if (translating) return // completion schedules the newest sentence; no per-keystroke queue.
        val text = input.text.toString(); val token = generation
        if (text.isBlank()) { output = text; commit.isEnabled = true; if (enterPending) commit(); return }
        if (source == target) { output = text; if (!publish(text)) { closePanel(); return }; commit.isEnabled = true; if (enterPending) commit(); return }
        val translator = client ?: return
        translating = true
        translator.translate(TranslationText.prepare(text, source)).addOnCompleteListener { task ->
            translating = false
            if (!disposed && token == generation) {
                output = if (task.isSuccessful) task.result else ""
                result.text = if (task.isSuccessful) output else tr("Translation failed. Check the downloaded languages.")
                commit.isEnabled = task.isSuccessful
                if (task.isSuccessful) {
                    if (!publish(output)) { closePanel(); return@addOnCompleteListener }
                    if (enterPending) commit()
                } else { enterPending = false; Toast.makeText(context, result.text, Toast.LENGTH_LONG).show() }
            } else if (!disposed && ready) { handler.removeCallbacks(runTranslation); handler.postDelayed(runTranslation, 100) }
        }
    }
    private fun commit() {
        if (!commit.isEnabled) return
        val send = enterPending; enterPending = false
        finish(); clearing = true; input.setText(""); clearing = false; undo.clear(); redo.clear()
        if (send) enter()
    }
    fun consume(action: KeyAction, caps: Boolean, locale: java.util.Locale): Boolean {
        val text = input.text; val a = minOf(input.selectionStart, input.selectionEnd).coerceAtLeast(0); val b = maxOf(input.selectionStart, input.selectionEnd).coerceAtLeast(a)
        fun replace(value: String) { text.replace(a, b, value); input.setSelection((a + value.length).coerceAtMost(input.length())) }
        when (action.type) {
            ActionType.TEXT -> replace(if (caps) action.text.uppercase(locale) else action.text)
            ActionType.BACKSPACE, ActionType.DELETE_WORD -> {
                if (text.isEmpty()) { closePanel(); return false }
                if (a != b) replace("") else if (action.type == ActionType.DELETE_WORD) {
                    val (left, right) = TextOperations.wordDeletion(text.substring(0,a), text.substring(a)); text.delete(a-left, a+right); input.setSelection((a-left).coerceAtMost(input.length()))
                } else if (a > 0) {
                    val iterator = android.icu.text.BreakIterator.getCharacterInstance(); iterator.setText(text.toString()); val start = iterator.preceding(a).coerceAtLeast(0); text.delete(start,a); input.setSelection(start.coerceAtMost(input.length()))
                }
            }
            ActionType.NEWLINE -> replace("\n")
            ActionType.TAB -> replace("\t")
            ActionType.CUT -> if (a != b) {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text.substring(a, b))); replace("")
            }
            ActionType.SELECT_WORD -> {
                val left = TextOperations.wordBeforeCursor(text.substring(0, a)).length
                val right = TextOperations.wordAfterCursor(text.substring(b)).length
                input.setSelection(a - left, b + right)
            }
            ActionType.CURSOR_LEFT, ActionType.CURSOR_RIGHT, ActionType.CURSOR_UP, ActionType.CURSOR_DOWN,
            ActionType.LINE_START, ActionType.LINE_END, ActionType.FORWARD_DELETE -> {
                input.requestFocus()
                com.example.myapplication.ime.EditorCommands.perform(input.onCreateInputConnection(android.view.inputmethod.EditorInfo()), action.type)
            }
            ActionType.SELECT_ALL -> input.selectAll()
            ActionType.COPY -> if (a != b) context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text.substring(a, b)))

            ActionType.PASTE, ActionType.PASTE_PLAIN -> context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.let { replace(it.toString().take(2000)) }
            ActionType.ENTER -> {
                if (!ready) { Toast.makeText(context, tr("Download the selected languages to translate offline."), Toast.LENGTH_SHORT).show() }
                else { enterPending = true; if (commit.isEnabled) commit() else { handler.removeCallbacks(runTranslation); translate() } }
            }
            ActionType.UNDO, ActionType.REDO -> {
                val from = if (action.type == ActionType.UNDO) undo else redo
                val to = if (action.type == ActionType.UNDO) redo else undo
                if (from.isNotEmpty()) {
                    to.addLast(text.toString()); while (to.size > 5) to.removeFirst()
                    restoring = true; input.setText(from.removeLast()); input.setSelection(input.length()); restoring = false
                }
            }
            else -> return false
        }
        return true
    }
    fun dispose() { disposed = true; finish(); generation++; handler.removeCallbacksAndMessages(null); client?.close(); client = null; input.setText(""); undo.clear(); redo.clear(); output = "" }
    private fun tr(s: String) = SettingsStrings.text(context, s, resources.configuration.locales[0].language)
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
}
