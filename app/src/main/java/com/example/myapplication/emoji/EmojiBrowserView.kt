package com.example.myapplication.emoji

import android.content.Context
import com.example.myapplication.R
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.DEFAULT_HIGHLIGHT_OPACITY
import com.example.myapplication.settings.DEFAULT_KEY_FEEDBACK_MILLIS
import com.example.myapplication.settings.DEFAULT_KEY_OPACITY

/** GridView recycles emoji cells; thousands of sequences never become thousands of views. */
class EmojiBrowserView(context: Context, catalog: EmojiCatalog, private val repository: EmojiRepository,
    theme: KeyboardTheme, private val action: (KeyAction) -> Unit, private val rememberRecent: Boolean = true,
    private val feedbackMillis: Int = DEFAULT_KEY_FEEDBACK_MILLIS, private val keyOpacity: Int = DEFAULT_KEY_OPACITY,
    private val language: String = "en", private val highlightOpacity: Int = DEFAULT_HIGHLIGHT_OPACITY,
    private val highlightStyle: KeyHighlightStyle = KeyHighlightStyle.FILL, spaceSwipes: ZoneActions = defaultSpaceSwipes()) : LinearLayout(context) {
    internal data class BottomSwipe(val x: Float, val y: Float, val space: Boolean, val up: KeyAction, val down: KeyAction)
    private val bottom = LinearLayout(context)
    private var spaceKey: View? = null
    private var enterKey: View? = null
    internal fun bottomSwipeAt(x: Float, y: Float): BottomSwipe? {
        for ((view, space) in listOf(spaceKey to true, enterKey to false)) {
            val key = view ?: continue
            val left = bottom.left + key.left
            val top = bottom.top + key.top
            if (x < left || x >= left + key.width || y < top || y >= top + key.height) continue
            val up = if (space) KeyAction.text(".") else KeyAction(ActionType.SELECT_ALL)
            val down = if (space) KeyAction.text(if (language in listOf("ar", "fa", "ur")) "؟" else "?")
                else KeyAction(ActionType.SYSTEM_KEYBOARD)
            return BottomSwipe(left + key.width / 2f, top + key.height / 2f, space, up, down)
        }
        return null
    }
    private var selectedPage = repository.page().takeIf { it in catalog.groups || it in listOf("All emoji", "Recent emoji") } ?: "All emoji"
    private fun pageEntries(catalog: EmojiCatalog, page: String) = when (page) {
        "All emoji" -> catalog.entries
        "Recent emoji" -> { val byText = catalog.entries.associateBy { it.text }; repository.recent().mapNotNull { byText[it] } }
        else -> catalog.entries.filter { it.group == page }
    }
    private var entries = pageEntries(catalog, selectedPage)
    private val categoryStrip = HorizontalScrollView(context)
    internal val categoryStripHeight get() = categoryStrip.height
    private val grid = GridView(context)
    private var restoringPosition = true
    private val initialPosition = repository.pagePosition()
    private val initialOffset = repository.pageOffset()
    private val adapter = object : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val label = (convertView as? FeedbackTextView) ?: FeedbackTextView(context).apply {
                gravity = Gravity.CENTER; textSize = 23f
                layoutParams = AbsListView.LayoutParams(-1, dp(36))
                setTextColor(theme.text)
            }
            val entry = entries[position]
            label.style(theme, android.graphics.Color.TRANSPARENT, feedbackMillis, 100, highlightOpacity, highlightStyle)
            label.text = entry.text; label.contentDescription = entry.name
            return label
        }
    }
    init {
        orientation = VERTICAL; layoutDirection = LAYOUT_DIRECTION_LTR; setBackgroundColor(android.graphics.Color.TRANSPARENT)
        val tabs = LinearLayout(context)
        categoryStrip.apply { isHorizontalScrollBarEnabled = false; addView(tabs) }
        fun tab(title: String, icon: Int, select: () -> Unit) {
            tabs.addView(ImageButton(context).apply {
                setImageResource(icon); imageTintList = android.content.res.ColorStateList.valueOf(theme.text)
                background = null; isSoundEffectsEnabled = false
                setPadding(dp(8), dp(6), dp(8), dp(6)); contentDescription = title
                setOnClickListener { selectedPage = title; select(); adapter.notifyDataSetChanged(); grid.setSelection(0); repository.savePage(selectedPage, 0, 0) }
            }, LayoutParams(dp(36), dp(34)))
        }
        tab("All emoji", R.drawable.ic_shapes) { entries = catalog.entries }
        tab("Recent emoji", R.drawable.ic_clock) {
            val byText = catalog.entries.associateBy { it.text }
            entries = repository.recent().mapNotNull { byText[it] }
        }
        val icons = mapOf("Smileys & Emotion" to R.drawable.ic_smile, "People & Body" to R.drawable.ic_hand, "Component" to R.drawable.ic_palette,
            "Animals & Nature" to R.drawable.ic_paw_print, "Food & Drink" to R.drawable.ic_apple, "Travel & Places" to R.drawable.ic_car,
            "Activities" to R.drawable.ic_trophy, "Objects" to R.drawable.ic_lightbulb, "Symbols" to R.drawable.ic_heart, "Flags" to R.drawable.ic_flag)
        catalog.groups.forEach { group -> tab(group, icons[group] ?: R.drawable.ic_shapes) { entries = catalog.entries.filter { it.group == group } } }
        addView(categoryStrip, LayoutParams(-1, dp(34)))
        grid.isSoundEffectsEnabled = false; grid.isHapticFeedbackEnabled = false
        grid.numColumns = GridView.AUTO_FIT; grid.columnWidth = dp(36); grid.horizontalSpacing = 0; grid.verticalSpacing = 0; grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.adapter = adapter
        grid.post { grid.setSelectionFromTop(initialPosition.coerceIn(0, (entries.size - 1).coerceAtLeast(0)), initialOffset); grid.post { restoringPosition = false } }
        grid.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, state: Int) { if (state == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) savePosition() }
            override fun onScroll(view: AbsListView?, first: Int, count: Int, total: Int) = Unit
        })
         grid.isVerticalScrollBarEnabled = true
        grid.setOnItemClickListener { _, view, position, _ ->
            (view as? FeedbackTextView)?.flash()
            val entry = entries.getOrNull(position) ?: return@setOnItemClickListener
            if (rememberRecent) {
                repository.remember(entry.text)
                // Keep this browsing snapshot stable; reload recents when its tab is opened.

            }
            action(KeyAction.text(entry.text))
        }
        addView(grid, LayoutParams(-1, 0, 1f))
        listOf("ABC" to KeyAction(ActionType.LETTERS),
            "Space" to KeyAction.text(" "), "⌫" to KeyAction(ActionType.BACKSPACE), "←" to KeyAction(ActionType.ENTER)).forEach { (title, command) ->
            bottom.addView(FeedbackTextView(context).apply {
                text = title; gravity = Gravity.CENTER; textSize = 17f; setTextColor(theme.text)
                style(theme, theme.key, feedbackMillis, keyOpacity, highlightOpacity, highlightStyle); contentDescription = title
                setIcons(KeyboardIcons.resource(command.type))
                setOnClickListener { flash(); action(command) }
                if (command.type == ActionType.ENTER) {
                    enterKey = this
                    setIcons(R.drawable.ic_corner_down_left, R.drawable.ic_scan_text, R.drawable.ic_keyboard)
                    contentDescription = "Enter, up: Select all, down: Keyboard picker"
                }
                if (command.text == " ") {
                    spaceKey = this
                    showSpaceArrows(spaceSwipes)
                }
                if (command.type == ActionType.BACKSPACE || command.text == " ") enableRepeat { action(command) }
            }, LayoutParams(0, dp(40), if (title == "Space") 2f else 1f))
        }
        addView(bottom, LayoutParams(-1, dp(40)))
    }
    private fun savePosition() { if (restoringPosition) return; repository.savePage(selectedPage, grid.firstVisiblePosition.coerceAtLeast(0), grid.getChildAt(0)?.top ?: 0) }
    override fun onDetachedFromWindow() { savePosition(); super.onDetachedFromWindow() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
