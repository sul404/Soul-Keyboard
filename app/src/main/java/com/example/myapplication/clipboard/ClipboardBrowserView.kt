package com.example.myapplication.clipboard

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.example.myapplication.R
import com.example.myapplication.keyboard.*

class ClipboardBrowserView(context: Context, private val history: ClipboardHistory, private val theme: KeyboardTheme,
    private val paste: (String) -> Unit, private val back: () -> Unit) : LinearLayout(context) {
    private val list = ListView(context).apply { isSoundEffectsEnabled = false; isHapticFeedbackEnabled = false }
    private var entries = history.records()
    private val expire = Runnable { showList() }
    private val adapter = object : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val entry = entries[position]
            return LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = AbsListView.LayoutParams(-1, dp(44))
                addView(label(ClipboardHistory.preview(entry.text)).apply {
                    setSingleLine(true); ellipsize = TextUtils.TruncateAt.END
                    setOnClickListener { paste(entry.text) }
                    setOnLongClickListener { confirmDelete(entry.text); true }
                    isHapticFeedbackEnabled = false
                }, LayoutParams(0, -1, 1f))
                addView(icon(if (entry.pinned) R.drawable.ic_star_filled else R.drawable.ic_star,
                    if (entry.pinned) "Unpin clipboard entry" else "Pin clipboard entry") {
                    history.togglePin(entry.text); showList()
                }, LayoutParams(dp(44), dp(44)))
            }
        }
    }
    init { orientation = VERTICAL; showList() }
    private fun icon(resource: Int, description: String, click: () -> Unit) = ImageButton(context).apply {
        setImageResource(resource); imageTintList = android.content.res.ColorStateList.valueOf(theme.text)
        background = null; setPadding(dp(10), dp(10), dp(10), dp(10)); contentDescription = description
        isSoundEffectsEnabled = false; setOnClickListener { click() }
    }
    private fun label(title: String) = TextView(context).apply {
        text = title; textSize = 16f; setTextColor(theme.text); gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), 0, dp(12), 0); isSoundEffectsEnabled = false
    }
    private fun showList() {
        removeCallbacks(expire); removeAllViews()
        addView(icon(R.drawable.ic_arrow_left, "Back to letters", back), LayoutParams(dp(44), dp(40)))
        entries = history.records()
        if (entries.isEmpty()) addView(label("Copied text appears here."), LayoutParams(-1, 0, 1f))
        else {
            list.adapter = adapter
            list.setOnItemClickListener { _, _, position, _ -> paste(entries[position].text) }
            list.setOnItemLongClickListener { _, _, position, _ -> confirmDelete(entries[position].text); true }
            addView(list, LayoutParams(-1, 0, 1f))
        }
        scheduleExpiry()
    }
    private fun scheduleExpiry() {
        removeCallbacks(expire)
        entries.filterNot { it.pinned }.minOfOrNull { it.created + ClipboardHistory.TTL }?.let {
            if (isAttachedToWindow) postDelayed(expire, (it - System.currentTimeMillis()).coerceAtLeast(1000))
        }
    }
    private fun confirmDelete(text: String) {
        removeAllViews()
        addView(label("Delete this clipboard entry?"), LayoutParams(-1, dp(48)))
        addView(label(ClipboardHistory.preview(text)).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }, LayoutParams(-1, 0, 1f))
        val actions = LinearLayout(context)
        actions.addView(label("Cancel").apply { setOnClickListener { showList() } }, LayoutParams(0, dp(48), 1f))
        actions.addView(label("Delete").apply { setOnClickListener { history.delete(text); showList() } }, LayoutParams(0, dp(48), 1f))
        addView(actions)
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); scheduleExpiry() }
    override fun onDetachedFromWindow() { removeCallbacks(expire); super.onDetachedFromWindow() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
