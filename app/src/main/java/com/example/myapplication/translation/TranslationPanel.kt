package com.example.myapplication.translation

import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import java.util.concurrent.Executors
import java.util.concurrent.Future
import android.text.TextUtils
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

/** ML Kit uses composing text. Soul waits for explicit translation and insertion actions. */
class TranslationPanel(context: Context, theme: KeyboardTheme, initialLanguage: String,
    private val publish: (String) -> Boolean, private val finish: () -> Unit, private val enter: () -> Unit, private val closePanel: () -> Unit, private val settings: () -> Unit) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val soul = prefs.getBoolean("soulTranslation", false)
    private val session = if (soul) Executors.newSingleThreadExecutor() else null
    private val memory = TranslationMemory()
    private var requestTask: Future<*>? = null
    private var call: SoulService? = null
    private var source = if (soul) prefs.getString("soulSource", "auto")?.takeIf { it in SoulService.targets } ?: "auto" else prefs.getString("translateSource", initialLanguage)?.takeIf { it in TranslationModels.languages } ?: "en"
    private var target = if (soul) prefs.getString("soulTarget", null)?.takeIf { it in SoulService.targets }
        ?: if (initialLanguage == "en") "ar-IQ" else "en"
        else prefs.getString("translateTarget", if (source == "en") "ar" else "en")?.takeIf { it in TranslationModels.languages } ?: "en"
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
        filters = if (soul) arrayOf(android.text.InputFilter { _, start, end, dest, dstart, dend ->
            if (dest.length - (dend - dstart) + end - start > 1200) {
                showLengthError()
                dest.subSequence(dstart, dend).toString()
            } else null
        }) else arrayOf(android.text.InputFilter.LengthFilter(2000))
    }
    private val result = TextView(context).apply { textSize = 13f; setTextColor(theme.suggestions); maxLines = 2; setPadding(dp(8), 0, dp(8), 0) }
    private val preview = LinearLayout(context)
    private val toolbar = LinearLayout(context)
    private val sourceButton = Button(context)
    private val targetButton = Button(context)
    private lateinit var download: ImageButton
    private lateinit var commit: ImageButton
    init {
        orientation = VERTICAL; setBackgroundColor(theme.background)
        toolbar.gravity = Gravity.CENTER_VERTICAL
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
                val options = if (soul) {
                    if (from) listOf("auto") + SoulService.targets else SoulService.targets
                } else TranslationModels.languages
                options.forEachIndexed { i, code ->
                    val name = if (soul) tr(SoulService.label(code)) else TranslationModels.name(code)
                    menu.menu.add(0,i,i,name)
                }
                menu.setOnMenuItemClickListener { item ->
                    val code = options[item.itemId]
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
                if (it.itemId == 0) { val previous = source; source = target
                    target = if (previous == "auto") {
                        if (source == "en") "ar-IQ" else "en"
                    } else previous
                    configure() } else settings()
                true
            }; menu.show()
        }
        commit = if (soul) icon(R.drawable.ic_translate, "Translate") { requestSoul() }
            else icon(R.drawable.ic_check, "Finish sentence") { commit() }
        addView(toolbar, LayoutParams(-1, -1))
        if (soul) {
            preview.gravity = Gravity.CENTER_VERTICAL
            preview.visibility = GONE
            fun action(icon: Int, name: String, handler: () -> Unit) {
                preview.addView(ImageButton(context).apply {
                    setImageResource(icon)
                    imageTintList = android.content.res.ColorStateList.valueOf(theme.text)
                    background = null; setPadding(dp(5), dp(5), dp(5), dp(5))
                    contentDescription = tr(name)
                    setOnClickListener { handler() }
                }, LayoutParams(dp(36), -1))
            }
            action(R.drawable.ic_arrow_left, "Edit original") { resetSoul() }
            result.apply {
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(theme.text)
                setSingleLine(true)
                ellipsize = TextUtils.TruncateAt.END
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat(); setColor(theme.key)
                }
                setOnClickListener { insertSoul() }
                setOnLongClickListener {
                    val full = TextView(context).apply {
                        text = output; textSize = 16f; setTextColor(theme.text)
                        setPadding(dp(14),dp(12),dp(14),dp(12)); setBackgroundColor(theme.background)
                    }
                    val scroll = ScrollView(context).apply { addView(full) }
                    val popup = PopupWindow(scroll, this@TranslationPanel.width, dp(150), false)
                    popup.isOutsideTouchable = true
                    popup.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(theme.background))
                    popup.showAsDropDown(this, -dp(36), -dp(190))
                    full.setOnClickListener { popup.dismiss() }
                    resultPopup = popup
                    true
                }
            }
            preview.addView(result,LayoutParams(0,-1,1f).apply { setMargins(0,dp(2),0,dp(2)) })
            action(R.drawable.ic_check,"Insert translation") { insertSoul() }
            addView(preview, LayoutParams(-1,-1))
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (!restoring && !disposed) { undo.addLast(s.toString()); while (undo.size > 5) undo.removeFirst(); redo.clear() }
            }
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                generation++; output = ""; commit.isEnabled = false; handler.removeCallbacks(runTranslation)
                if (disposed || clearing) return
                enterPending = false
                if (soul) { resetSoul(); return }
                if (s.isNullOrEmpty() && !publish("")) { closePanel(); return }
                if (ready) { result.text = ""; handler.postDelayed(runTranslation, 300) }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        configure()
    }
    private fun configure() {
        generation++; handler.removeCallbacks(runTranslation); client?.close(); client = null; ready = false; output = ""; commit.isEnabled = false
        if (soul) {
            fun display(code: String) = when(code) {
                "ar-IQ" -> "IQ"
                "auto" -> "A"
                else -> code.uppercase(java.util.Locale.ROOT)
            }
            sourceButton.text = display(source); sourceButton.contentDescription = tr(SoulService.label(source))
            targetButton.text = display(target); targetButton.contentDescription = tr(SoulService.label(target))
            download.visibility = GONE
            prefs.edit().putString("soulSource",source).putString("soulTarget",target).apply()
            resetSoul()
            return
        }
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
    private var resultPopup: PopupWindow? = null
    private fun resetSoul() {
        generation++
        resultPopup?.dismiss(); resultPopup = null
        call?.cancel(); call = null
        requestTask?.cancel(true); requestTask = null
        result.text = ""; output = ""
        preview.visibility = GONE; toolbar.visibility = VISIBLE
        commit.alpha = 1f
        commit.setImageResource(R.drawable.ic_translate)
        commit.contentDescription = tr("Translate")
        commit.isEnabled = input.text.isNotBlank()
        if (!commit.isEnabled) commit.alpha = 0.45f
    }
    private fun requestSoul() {
        val executor = session ?: return
        if (disposed || !commit.isEnabled || input.text.isBlank()) return
        val request = SoulRequest(input.text.toString(), source, target)
        val version = ++generation
        val service = SoulService()
        call = service
        commit.isEnabled = false; commit.alpha = 0.7f
        commit.setImageResource(R.drawable.ic_clock)
        commit.contentDescription = tr("Translating…")
        val app = context.applicationContext
        requestTask = executor.submit {
            var error = ""
            val translated = try {
                SoulService.payload(request)
                memory.find(request) ?: SoulPhrases.load(app).lookup(request.text, request.source, request.target)
                    ?: service.translate(SoulAccess.read(app) ?: throw TranslationFailure(SoulService.error(401)),request)
            } catch (e: TranslationFailure) { error = e.reason; null }
            catch (_: Exception) { error = SoulService.error(503); null }
            handler.post {
                if (disposed || version != generation) return@post
                call = null; requestTask = null
                commit.isEnabled = true; commit.alpha = 1f
                commit.setImageResource(R.drawable.ic_translate)
                commit.contentDescription = tr("Translate")
                if (translated == null) {
                    Toast.makeText(context,tr(error),Toast.LENGTH_LONG).show()
                } else {
                    memory.remember(request,translated)
                    output = translated
                    result.text = translated
                    toolbar.visibility = GONE; preview.visibility = VISIBLE
                    result.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
                }
            }
        }
    }
    private fun insertSoul() {
        if (disposed || preview.visibility != VISIBLE || output.isEmpty()) return
        if (!publish(output)) Toast.makeText(context,tr("The cursor moved. Nothing was inserted."), Toast.LENGTH_SHORT).show()
        closePanel()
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
    private fun showLengthError() {
        Toast.makeText(context, tr("Check the languages and the 1,200 character limit."), Toast.LENGTH_SHORT).show()
    }
    fun consume(action: KeyAction, caps: Boolean, locale: java.util.Locale): Boolean {
        val text = input.text; val a = minOf(input.selectionStart, input.selectionEnd).coerceAtLeast(0); val b = maxOf(input.selectionStart, input.selectionEnd).coerceAtLeast(a)
        fun replace(value: String) {
            if (soul && value.length > 1200 - text.length + (b - a)) {
                showLengthError()
                return
            }
            text.replace(a, b, value)
            input.setSelection((a + value.length).coerceAtMost(input.length()))
        }
        when (action.type) {
            ActionType.TEXT -> replace(if (caps) action.text.uppercase(locale) else action.text)
            ActionType.BACKSPACE, ActionType.DELETE_WORD -> {
                if (text.isEmpty()) { closePanel(); return soul }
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

            ActionType.PASTE, ActionType.PASTE_PLAIN -> context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.let { replace(it.take(if (soul) 1201 else 2000).toString()) }
            ActionType.ENTER -> {
                if (soul) {
                    if (preview.visibility == VISIBLE) insertSoul() else requestSoul()
                    return true
                }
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
    fun dispose() {
        disposed = true
        if (soul) { resetSoul(); session?.shutdownNow(); memory.clear() }
        finish(); generation++; handler.removeCallbacksAndMessages(null); client?.close(); client = null; input.setText(""); undo.clear(); redo.clear(); output = "" }
    private fun tr(s: String) = SettingsStrings.text(context, s, resources.configuration.locales[0].language)
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
}
