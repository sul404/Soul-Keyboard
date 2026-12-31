package com.example.myapplication.ime

import android.content.Intent
import android.content.ClipboardManager
import com.example.myapplication.clipboard.*
import com.example.myapplication.calculator.InlineCalculator
import android.content.res.Configuration
import android.icu.text.BreakIterator
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.example.myapplication.emoji.*
import com.example.myapplication.MainActivity
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.KeyboardOptions
import com.example.myapplication.settings.KeyboardPreferences
import com.example.myapplication.suggestions.*
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

class SoulInputMethodService : InputMethodService() {
    private lateinit var history: ClipboardHistory
    private lateinit var clipboard: ClipboardManager
    private lateinit var feedback: KeyFeedback
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    private fun captureClipboard() {
        if (!inputActive || SuggestionPrivacy.forClipboard(currentInputEditorInfo?.inputType ?: 0, currentInputEditorInfo?.imeOptions ?: 0)) {
            runCatching { history.capture(clipboard.primaryClip) }.onSuccess { changed ->
                if (changed && viewActive && page == "clipboard") scheduleLayoutChange()
            }
        }
    }
    private val retryClipboard = Runnable { captureClipboard() }
    private fun captureAfterCopy() {
        captureClipboard()
        // Editor context-menu commands can complete in another process after returning.
        main.removeCallbacks(retryClipboard)
        main.postDelayed(retryClipboard, 150)
    }
    override fun onWindowShown() {
        super.onWindowShown()
        captureAfterCopy()
    }
    private lateinit var preferences: KeyboardPreferences
    private val edits = EditHistory()
    private fun editing(operation: () -> Unit) = edits.edit(currentInputConnection, SuggestionPrivacy.forSuggestions(currentInputEditorInfo?.inputType ?: 0), operation)
    private lateinit var dictionaries: DictionaryRepository
    private lateinit var emojis: EmojiRepository
    private var emojiBrowser: View? = null
    private val emojiWorker = Executors.newSingleThreadExecutor()
    private var emojiRequest = 0L
    private var root: SafeKeyboardRoot? = null
    private var keyboard: SoulKeyboardView? = null
    private var panel: KeyboardPanel? = null
    private var candidates: CandidatesView? = null
    private val directTranslation = com.example.myapplication.translation.DirectTranslation { currentInputConnection }
    private var translationPanel: com.example.myapplication.translation.TranslationPanel? = null
    private fun translationAvailable(): Boolean {
        val info = currentInputEditorInfo ?: return false
        return preferences.prefs.getBoolean("sentenceTranslation", false) && SuggestionPrivacy.allowed(info.inputType) &&
            (!preferences.prefs.getBoolean("soulTranslation", false) ||
                info.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0)
    }
    private fun closeTranslation() {
        translationPanel?.let { it.dispose(); panel?.removeView(it) }; translationPanel = null
        candidates?.visibility = View.VISIBLE
    }
    private fun toggleTranslation() {
        if (!translationAvailable()) return
        if (translationPanel != null) closeTranslation() else {
            directTranslation.begin()
            translationPanel = com.example.myapplication.translation.TranslationPanel(this, options.colors, language,
                { text -> edits.clear(); directTranslation.publish(text) }, { directTranslation.finish() },
                { if (!sendDefaultEditorAction(true)) sendKeyChar('\n') },
                { closeTranslation(); scheduleLayoutChange() }, { openSettings(4) })
            // Swap both children in this UI turn with identical heights: no intermediate tall frame.
            candidates?.visibility = View.GONE
            panel?.addView(translationPanel, 1, LinearLayout.LayoutParams(-1, dp(options.suggestionHeight.coerceAtLeast(36))))
        }
        scheduleLayoutChange()
    }
    private var language = "en"
    private var page = "letters"
    private val shift = ShiftState()
    private val caps get() = shift.active
    private var options = KeyboardOptions()
    private var inputActive = false
    private var viewActive = false
    private var selectionStart = -1
    private var selectionEnd = -1
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var query: Future<*>? = null
    private var generation = 0L
    private var calculationGeneration = 0L
    private var calculationQuery: Future<*>? = null
    private val updateCalculation = Runnable { queryCalculation() }
    private var dictionaryReady = false
    private var dictionaryProblem: String? = null
    private val refreshOptions = Runnable { if (viewActive) scheduleLayoutChange() }
    private val dictionaryListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in listOf("soulTranslation","sentenceTranslation", "dictionary_revision", "zoneFeedback", "hideLetterControls", "suggestions", "zones", "spaceSwipes", "splitZones", "columns", "showZones", "animateGradient", "zoneColor", "portraitHeightPercent", "landscapeHeightPercent", "portraitWidth", "bottomGapQuarters", "suggestionSize", "suggestionHeight", "keyOpacity", "highlightOpacity", "highlightStyle", "feedbackMillis", "soundVolume", "vibrationStrength") || key?.startsWith("color_") == true) {
            main.removeCallbacks(refreshOptions); main.post(refreshOptions)
        }
    }
    private val updateSuggestions = Runnable { querySuggestions() }

    override fun onCreate() {
        super.onCreate()
        preferences = KeyboardPreferences(this)
        preferences.prefs.registerOnSharedPreferenceChangeListener(dictionaryListener)
        if (!preferences.prefs.getBoolean("translationRetired", false)) worker.submit {
            val directory = java.io.File(filesDir, "translation")
            directory.listFiles()?.filter { it.isFile }?.forEach { it.delete() }
            if (!directory.exists() || directory.delete()) preferences.prefs.edit().putBoolean("translationRetired", true).apply()
        }
        dictionaries = DictionaryRepository.get(this)
        emojis = EmojiRepository.get(this)
        language = preferences.language()
        history = ClipboardHistory(this); clipboard = getSystemService(ClipboardManager::class.java)
        feedback = KeyFeedback(this)
        clipboard.addPrimaryClipChangedListener(clipboardListener)
    }
    override fun onCreateInputView(): View {
        keyboard?.cancelTouches()
        closeTranslation()
        val outer = SafeKeyboardRoot(this).also { root = it }
        val body = KeyboardPanel(this)
        panel = body
        candidates = CandidatesView(this).also { bar ->
            bar.onTranslate = ::toggleTranslation
            bar.onOpenDictionaries = { openSettings(4) }
            body.addView(bar)
        }
        keyboard = SoulKeyboardView(this).also { view ->
            view.sharedBackground = true
            view.onAction = ::handleAction
            view.onSwipe = { cue, action -> handleSwipe(view, cue, action) }
            body.addView(view)
        }
        outer.addView(body, FrameLayout.LayoutParams(-1, -2, Gravity.RIGHT))
        refreshKeyboard()
        return outer
    }
    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        clearCalculation()
        panel?.clearSwipe()
        candidates?.showRecent(null)
        closeTranslation()
        edits.clear()
        inputActive = true
        selectionStart = attribute?.initialSelStart ?: -1
        selectionEnd = attribute?.initialSelEnd ?: -1
        invalidateSuggestions()
        keyboard?.cancelTouches()
        if (!restarting) {
            shift.reset()
            val inputClass = (attribute?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
            page = if (inputClass == InputType.TYPE_CLASS_NUMBER || inputClass == InputType.TYPE_CLASS_PHONE ||
                inputClass == InputType.TYPE_CLASS_DATETIME) "numbers" else "letters"
        }
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        viewActive = true
        captureClipboard()
        language = preferences.language()
        refreshKeyboard()
        scheduleSuggestions()
        scheduleCalculation()
    }
    private fun refreshKeyboard() {
        emojiRequest++
        val request = emojiRequest
        emojiBrowser?.let { (it.parent as? LinearLayout)?.removeView(it) }; emojiBrowser = null
        keyboard?.visibility = View.VISIBLE
        options = preferences.load()
        if (!translationAvailable()) closeTranslation()
        dictionaryReady = KeyboardLanguages.get(language).dictionary?.let(dictionaries::installed) == true
        dictionaryProblem = null
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val hand = if (landscape) options.oneHand else options.portraitOneHand
        root?.configure(hand, options.portraitWidth / 100f, if (landscape) .5f else .85f)
        val screenHeight = if (android.os.Build.VERSION.SDK_INT >= 30) {
            val metrics = getSystemService(android.view.WindowManager::class.java).currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            ((metrics.bounds.height() - insets.top - insets.bottom) / resources.displayMetrics.density).toInt()
        } else resources.configuration.screenHeightDp
        val requestedHeight = if (landscape) options.landscapeHeight else options.portraitHeight
        val headerHeight = if (translationAvailable()) options.suggestionHeight.coerceAtLeast(36) else options.suggestionHeight
        val barHeight = headerHeight
        // Percentage describes the entire keyboard, including its toolbar and bottom gap.
        val totalHeight = screenHeight.coerceAtLeast(1) * requestedHeight.coerceIn(20, 100) / 100f
        val height = ((totalHeight - barHeight) / (1f + options.bottomGapQuarters / 16f)).toInt().coerceAtLeast(1)
        val layout = preferences.displayLayout(if (page == "letters") preferences.activeLayout(language) else if (page == "emoji") "numbers" else page)
        val theme = options.colors
        panel?.setPadding(0, 0, 0, KeyboardGeometry.bottomGap(dp(height), options.bottomGapQuarters))
        panel?.style(options)
        candidates?.apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(headerHeight))
            style(options)
            emojiMore = false
            translationEnabled = page == "letters" && translationAvailable()
            if (page != "letters") show(emptyList())
            onOpenEmoji = { openSettings(6) }
            visibility = if (translationPanel == null) View.VISIBLE else View.GONE
        }
        translationPanel?.layoutParams = LinearLayout.LayoutParams(-1, dp(headerHeight))
        keyboard?.layoutParams = LinearLayout.LayoutParams(-1, dp(height))
        keyboard?.renderLayout(layout, options, caps, enterLabel(), Locale.forLanguageTag(language))
        if (page == "clipboard") {
            keyboard?.visibility = View.GONE
            emojiBrowser = ClipboardBrowserView(this, history, theme, { text ->
                handleAction(KeyAction.text(text))
            }, { page = "letters"; scheduleLayoutChange() }).also {
                panel?.addView(it, LinearLayout.LayoutParams(-1, dp(height)))
            }
        }
        if (page == "emoji") {
            keyboard?.visibility = View.GONE
            val loading = android.widget.TextView(this).apply {
                text = "…"; gravity = Gravity.CENTER; setTextColor(theme.text)
                setOnClickListener { page = "letters"; scheduleLayoutChange() }
            }
            val swipePanel = EmojiSwipePanel(this, options, ::handleEmojiSwipe)
            swipePanel.addView(loading)
            emojiBrowser = swipePanel
            panel?.addView(swipePanel, LinearLayout.LayoutParams(-1, dp(height)))
            val body = panel
            fun show(catalog: EmojiCatalog) {
                main.post {
                    if (viewActive && page == "emoji" && request == emojiRequest && panel === body && body != null) {
                        swipePanel.removeAllViews()
                        swipePanel.addView(EmojiBrowserView(this, catalog, emojis, theme, ::handleAction,
                            SuggestionPrivacy.forEmojiHistory(currentInputEditorInfo?.inputType ?: 0, currentInputEditorInfo?.imeOptions ?: 0),
                            options.feedbackMillis, options.keyOpacity, language, options.highlightOpacity, options.highlightStyle, options.spaceSwipes))
                    }
                }
            }
            emojiWorker.submit {
                val existing = emojis.load()
                if (existing != null) show(existing)
                if (emojis.updateDue()) runCatching { emojis.update() }.onSuccess { updated ->
                    if (existing != updated) show(updated)
                }
            }
        }
    }
    private fun scheduleLayoutChange() {
        invalidateSuggestions()
        val view = keyboard ?: return
        view.cancelTouches()
        // Never mutate a ViewGroup child list in the middle of its MotionEvent dispatch.
        view.post {
            if (keyboard === view && viewActive) {
                refreshKeyboard()
                scheduleSuggestions()
                scheduleCalculation()
            }
        }
    }
    private fun enterLabel(): String {
        val info = currentInputEditorInfo ?: return "←"
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return "←"
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_DONE -> "Done"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_GO -> "Go"
            else -> "←"
        }
    }
    private fun handleEmojiSwipe(cue: SwipeCue, action: KeyAction) {
        val browser = emojiBrowser ?: return
        handleSwipe(browser, cue, action)
    }

    private fun handleSwipe(source: View, cue: SwipeCue, action: KeyAction) {
        panel?.showSwipe(source, cue)
        handleAction(action, cue.direction)
    }

    private fun handleAction(action: KeyAction) = handleAction(action, null)

    private fun handleAction(action: KeyAction, direction: SwipeDirection?) {
        if (action.type != ActionType.NONE) scheduleCalculation()
        if (direction?.horizontal != false || action.type == ActionType.TEXT) updateRecent(action)
        if (action.type == ActionType.TEXT && action.text.isNotEmpty()) panel?.typed()
        feedback.play(action, options)
        if (action.type == ActionType.HIDE_KEYBOARD) { requestHideSelf(0); return }
        if (translationPanel?.consume(action, caps, Locale.forLanguageTag(language)) == true) {
            if (action.type == ActionType.TEXT) { shift.typed(action.text); keyboard?.updateCaps(caps) }
            return
        }
        when (action.type) {
            ActionType.UNDO, ActionType.REDO -> {
                invalidateSuggestions(); edits.restore(currentInputConnection, action.type == ActionType.REDO); scheduleSuggestions()
            }
            ActionType.SELECT_ALL, ActionType.COPY, ActionType.PASTE -> {
                invalidateSuggestions()
                if (action.type == ActionType.PASTE) editing { EditorCommands.perform(currentInputConnection, action.type) }
                else EditorCommands.perform(currentInputConnection, action.type)
                if (action.type == ActionType.COPY) captureAfterCopy()
                scheduleSuggestions()
            }
            ActionType.CUT, ActionType.PASTE_PLAIN, ActionType.FORWARD_DELETE, ActionType.NEWLINE, ActionType.TAB -> {
                invalidateSuggestions()
                editing { EditorCommands.perform(currentInputConnection, action.type) }
                if (action.type == ActionType.CUT) captureAfterCopy()
                scheduleSuggestions()
            }
            ActionType.CURSOR_LEFT, ActionType.CURSOR_RIGHT, ActionType.CURSOR_UP, ActionType.CURSOR_DOWN,
            ActionType.LINE_START, ActionType.LINE_END, ActionType.SELECT_WORD -> {
                EditorCommands.perform(currentInputConnection, action.type)
            }
            ActionType.HIDE_KEYBOARD, ActionType.NONE -> Unit
            ActionType.TEXT -> if (action.text.isNotEmpty()) {
                invalidateSuggestions()
                edits.insert(currentInputConnection, SuggestionPrivacy.forSuggestions(currentInputEditorInfo?.inputType ?: 0), if (caps) action.text.uppercase(Locale.forLanguageTag(language)) else action.text)
                shift.typed(action.text); keyboard?.updateCaps(caps)
                scheduleSuggestions()
            }
            ActionType.SHIFT_ONCE -> { shift.once(); keyboard?.updateCaps(caps) }
            ActionType.CAPS_LOCK -> { shift.lock(); keyboard?.updateCaps(caps) }
            ActionType.SHIFT -> { shift.tap(); keyboard?.updateCaps(caps) }
            ActionType.BACKSPACE -> { invalidateSuggestions(); if (!edits.delete(currentInputConnection, SuggestionPrivacy.forSuggestions(currentInputEditorInfo?.inputType ?: 0), false)) editing { delete(false) }; scheduleSuggestions() }
            ActionType.DELETE_WORD -> { invalidateSuggestions(); if (!edits.delete(currentInputConnection, SuggestionPrivacy.forSuggestions(currentInputEditorInfo?.inputType ?: 0), true)) editing { delete(true) }; scheduleSuggestions() }
            ActionType.ENTER -> {
                invalidateSuggestions()
                if (!sendDefaultEditorAction(true)) editing { sendKeyChar('\n') }
            }
            ActionType.CLIPBOARD -> { closeTranslation(); captureClipboard(); page = "clipboard"; scheduleLayoutChange() }
            ActionType.NUMPAD -> { page = toggledPage("numbers"); scheduleLayoutChange() }
            ActionType.EMOJI -> {
                closeTranslation()
                page = toggledPage("emoji")
                scheduleLayoutChange()
            }
            ActionType.LETTERS -> { page = "letters"; scheduleLayoutChange() }
            ActionType.LANGUAGE, ActionType.PREVIOUS_LANGUAGE -> {
                language = preferences.nextLanguage(language, forward = action.type == ActionType.LANGUAGE)
                page = "letters"
                scheduleLayoutChange()
            }
            ActionType.ONE_HAND_LEFT, ActionType.ONE_HAND_RIGHT, ActionType.ONE_HAND_OFF -> {
                val mode = when (action.type) { ActionType.ONE_HAND_LEFT -> "left"; ActionType.ONE_HAND_RIGHT -> "right"; else -> "off" }
                if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    preferences.save(options.copy(oneHand = if (mode == "off" || options.oneHand != "off") "off" else mode))
                } else {
                    preferences.save(options.copy(portraitOneHand = if (mode == "off" || options.portraitOneHand != "off") "off" else mode))
                }
                scheduleLayoutChange()
            }
            ActionType.SETTINGS -> openSettings()
            ActionType.SYSTEM_KEYBOARD -> getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        }
    }
    private fun toggledPage(target: String) = if (page == target) "letters" else target

    private fun updateRecent(action: KeyAction) {
        val info = currentInputEditorInfo
        val label = when (action.type) {
            ActionType.NONE -> return
            ActionType.TEXT -> {
                if (!SuggestionPrivacy.forClipboard(info?.inputType ?: 0, info?.imeOptions ?: 0)) return
                val value = if (caps) action.text.uppercase(Locale.forLanguageTag(language)) else action.text
                recentText(value)
            }
            ActionType.DELETE_WORD -> "Del word"
            ActionType.FORWARD_DELETE -> "Delete"
            ActionType.NUMPAD -> if (toggledPage("numbers") == "letters") "ABC" else "Numbers"
            ActionType.EMOJI -> if (toggledPage("emoji") == "letters") "ABC" else "Emoji"
            ActionType.LETTERS -> "ABC"
            ActionType.ENTER -> "Enter"
            ActionType.LANGUAGE -> "Next layout"
            ActionType.PREVIOUS_LANGUAGE -> "Prev layout"
            ActionType.SYSTEM_KEYBOARD -> "Layouts"
            else -> action.type.title
        }
        candidates?.showRecent(label)
    }

    private fun recentText(value: String): String {
        if (value == " ") return "Space"
        if (value.isBlank()) return "Text"
        val line = value.lineSequence().first()
        val count = line.codePointCount(0, line.length)
        return if (count <= 8) line else line.substring(0, line.offsetByCodePoints(0, 8)) + "…"
    }

    private fun openSettings(tab: Int = 0) {
        startActivity(Intent(this, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
    private fun delete(word: Boolean) {
        val connection = currentInputConnection ?: return
        // Selection state arrives from the framework: avoid a blocking selection read on every deletion.
        if (selectionStart >= 0 && selectionStart != selectionEnd) { connection.commitText("", 1); return }
        if (selectionStart < 0 && !connection.getSelectedText(0).isNullOrEmpty()) { connection.commitText("", 1); return }
        val before = connection.getTextBeforeCursor(if (word) 2048 else 128, 0)?.toString()
        if (before == null) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); return }
        if (before.isEmpty() && !word) return
        if (word) {
            val after = connection.getTextAfterCursor(2048, 0)?.toString().orEmpty()
            val (left, right) = TextOperations.wordDeletion(before, after)
            connection.deleteSurroundingText(left, right)
            return
        }
        val count = run {
            val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
            iterator.setText(before)
            before.length - iterator.preceding(before.length).coerceAtLeast(0)
        }
        connection.deleteSurroundingText(count, 0)
    }

    private fun canShowWords() = canSuggest()
    private fun canSuggest(): Boolean = page == "letters" && translationPanel == null && options.suggestions && SuggestionPrivacy.forSuggestions(currentInputEditorInfo?.inputType ?: 0)
    private fun invalidateSuggestions() {
        generation++
        main.removeCallbacks(updateSuggestions)
        query?.cancel(false)
        candidates?.show(emptyList(), dictionaryStatus())
    }
    private fun dictionaryStatus(): String = when {
        !inputActive || !viewActive || !canShowWords() || page != "letters" -> ""
        dictionaryProblem != null -> dictionaryProblem.orEmpty()
        !dictionaryReady && KeyboardLanguages.get(language).dictionary != null -> "Suggestions unavailable: " + KeyboardLanguages.get(language).title
        else -> ""
    }
    private fun scheduleSuggestions() {
        main.removeCallbacks(updateSuggestions)
        // Coalesce fast typing. InputConnection writes never wait for dictionary work.
        if (!dictionaryReady) { candidates?.show(emptyList(), dictionaryStatus()); return }
        if (inputActive && viewActive && canSuggest() && page == "letters") main.postDelayed(updateSuggestions, 40)
    }
    override fun onUpdateExtractedText(token: Int, text: android.view.inputmethod.ExtractedText?) {
        super.onUpdateExtractedText(token, text)
        if (token == 618) edits.observed(text)
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (translationPanel != null && !directTranslation.selection(newSelStart, newSelEnd)) {
            closeTranslation(); scheduleLayoutChange()
        }
        if (newSelStart == selectionStart && newSelEnd == selectionEnd) return
        edits.selection(newSelStart, newSelEnd)
        selectionStart = newSelStart; selectionEnd = newSelEnd
        invalidateSuggestions()
        scheduleSuggestions()
        scheduleCalculation()
    }

    private fun canCalculate(): Boolean {
        val info = currentInputEditorInfo ?: return false
        val kind = info.inputType and InputType.TYPE_MASK_CLASS
        return inputActive && viewActive && (page == "letters" || page == "numbers") && translationPanel == null &&
            (kind == InputType.TYPE_CLASS_TEXT || kind == InputType.TYPE_CLASS_NUMBER) &&
            SuggestionPrivacy.forClipboard(info.inputType, info.imeOptions)
    }

    private fun clearCalculation() {
        calculationGeneration++
        main.removeCallbacks(updateCalculation)
        calculationQuery?.cancel(false)
        calculationQuery = null
        candidates?.showCalculation(null)
    }

    private fun scheduleCalculation() {
        clearCalculation()
        if (canCalculate() && selectionStart >= 0 && selectionStart == selectionEnd) main.postDelayed(updateCalculation, 1000)
    }

    private fun queryCalculation() {
        if (!canCalculate() || selectionStart < 0 || selectionStart != selectionEnd) return
        val connection = currentInputConnection ?: return
        val request = calculationGeneration
        val cursor = selectionStart
        calculationQuery = worker.submit {
            val payload = runCatching {
                val before = connection.getTextBeforeCursor(InlineCalculator.CONTEXT_LIMIT, 0)?.toString() ?: return@runCatching null
                val after = connection.getTextAfterCursor(InlineCalculator.CONTEXT_LIMIT, 0)?.toString() ?: return@runCatching null
                val formula = InlineCalculator.atCursor(before, after) ?: return@runCatching null
                val result = InlineCalculator.evaluate(formula.text) ?: return@runCatching null
                formula to result
            }.getOrNull()
            if (payload != null) main.post {
                if (request == calculationGeneration && cursor == selectionStart && cursor == selectionEnd && canCalculate()) {
                    candidates?.showCalculation(payload.second.display) {
                        insertCalculation(request, cursor, payload.first, payload.second)
                    }
                }
            }
        }
    }

    private fun insertCalculation(request: Long, cursor: Int, formula: InlineCalculator.Formula, result: InlineCalculator.Result) {
        if (request != calculationGeneration || cursor != selectionStart || cursor != selectionEnd || !canCalculate()) return
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(InlineCalculator.CONTEXT_LIMIT, 0)?.toString() ?: return
        val after = connection.getTextAfterCursor(InlineCalculator.CONTEXT_LIMIT, 0)?.toString() ?: return
        if (InlineCalculator.atCursor(before, after) != formula) { scheduleCalculation(); return }
        clearCalculation()
        invalidateSuggestions()
        editing {
            val end = cursor + formula.right.length
            connection.beginBatchEdit()
            try {
                if ((end == cursor || connection.setSelection(end, end)) && connection.commitText(result.insertion, 1)) {
                    candidates?.showRecent(result.display)
                    panel?.typed()
                }
            } finally { connection.endBatchEdit() }
        }
        scheduleSuggestions()
    }

    private fun querySuggestions() {
        if (!inputActive || !viewActive || page != "letters") return
        if (!canSuggest() || !dictionaryReady) return
        val connection = currentInputConnection ?: return
        if (selectionStart < 0 || selectionStart != selectionEnd) return
        val requestGeneration = generation
        val cursor = selectionStart
        val currentLanguage = KeyboardLanguages.get(language)
        val dictionaryId = currentLanguage.dictionary ?: return
        query?.cancel(false)
        query = worker.submit {
            val result = runCatching {
                // InputConnection is a framework proxy. Read its surrounding text on the
                // worker too, so a slow editor cannot stall physical key delivery.
                val before = connection.getTextBeforeCursor(64, 0)?.toString() ?: return@runCatching null
                val after = connection.getTextAfterCursor(64, 0)?.toString().orEmpty()
                val word = TextOperations.wordBeforeCursor(before)
                val suffix = TextOperations.wordAfterCursor(after)
                if (word.isEmpty() && suffix.isNotEmpty()) return@runCatching null
                val previous = TextOperations.previousContextWord(before, word)
                val snapshot = CandidateSnapshot(requestGeneration, cursor, word, suffix)
                val dictionary = dictionaries.load(dictionaryId)?.firstOrNull { it.name == "main" }
                snapshot to if (dictionary == null) null else SuggestionEngine.suggest(word, NativeWordLookup(dictionary), locale = Locale.forLanguageTag(currentLanguage.id), previous = previous)
            }
            main.post {
                if (requestGeneration == generation && inputActive && viewActive && canSuggest() && page == "letters") {
                    val payload = result.getOrNull()
                    val words = payload?.second
                    if (result.isFailure || (payload != null && words == null)) {
                        dictionaryReady = false
                        dictionaryProblem = if (result.isFailure) "Suggestions unavailable" else null
                    }
                    val status = when {
                        result.isFailure -> "Suggestions unavailable"
                        payload != null && words == null -> "Suggestions unavailable: " + currentLanguage.title
                        else -> ""
                    }
                    candidates?.show(words.orEmpty(), status) { chosen -> payload?.let { chooseSuggestion(chosen, it.first) } }
                }
            }
        }
    }
    private fun chooseSuggestion(word: String, snapshot: CandidateSnapshot) {
        if (!inputActive || !viewActive || !canShowWords()) return
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(64, 0)?.toString() ?: return
        val after = connection.getTextAfterCursor(64, 0)?.toString() ?: return
        if (!snapshot.matches(generation, selectionStart, selectionEnd,
                TextOperations.wordBeforeCursor(before), TextOperations.wordAfterCursor(after))) return
        invalidateSuggestions()
        editing {
        connection.beginBatchEdit()
        try {
            if ((snapshot.before.isEmpty() && snapshot.after.isEmpty()) ||
                connection.deleteSurroundingText(snapshot.before.length, snapshot.after.length)) {
                feedback.play(KeyAction.text(word), options)
                val separator = if (after.length == snapshot.after.length) " " else ""
                if (connection.commitText(word + separator, 1)) {
                    panel?.typed()
                    if (SuggestionPrivacy.forClipboard(currentInputEditorInfo?.inputType ?: 0,
                            currentInputEditorInfo?.imeOptions ?: 0)) candidates?.showRecent(recentText(word))
                }
            }
        } finally { connection.endBatchEdit() }
        }
        scheduleSuggestions()
        scheduleCalculation()
    }
    override fun onFinishInputView(finishingInput: Boolean) {
        viewActive = false
        clearCalculation()
        panel?.clearSwipe()
        candidates?.showRecent(null)
        closeTranslation()
        keyboard?.cancelTouches()
        invalidateSuggestions()
        super.onFinishInputView(finishingInput)
    }
    override fun onFinishInput() {
        closeTranslation()
        edits.clear()
        inputActive = false
        clearCalculation()
        keyboard?.cancelTouches()
        invalidateSuggestions()
        super.onFinishInput()
    }
    override fun onDestroy() {
        closeTranslation()
        inputActive = false; viewActive = false
        preferences.prefs.unregisterOnSharedPreferenceChangeListener(dictionaryListener)
        clipboard.removePrimaryClipChangedListener(clipboardListener)
        clearCalculation()
        main.removeCallbacksAndMessages(null)
        query?.cancel(true); worker.shutdownNow(); emojiWorker.shutdownNow()
        feedback.release()
        super.onDestroy()
    }
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val body = panel ?: return
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        val location = IntArray(2)
        body.getLocationInWindow(location)
        outInsets.touchableRegion.set(location[0], location[1], location[0] + body.width, location[1] + body.height)
    }
    override fun onEvaluateFullscreenMode(): Boolean = false
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}

