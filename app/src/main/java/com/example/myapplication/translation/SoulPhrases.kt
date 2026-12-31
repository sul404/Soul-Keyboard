package com.example.myapplication.translation

import android.content.Context
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale

/** A generated copy of Soul Translate's phrase table. The first five cells are outputs, followed by input aliases. */
internal class SoulPhrases(json: String) {
    private val codes = listOf("en", "ar", "ar-IQ", "bn", "id")
    private val index = HashMap<String, Array<String>>()
    private val accents = Regex("[\u064b-\u065f\u0670ـ]")
    private val spaces = Regex("\\s+")
    private val endings = Regex("[!?؟.…।]+$")
    private val separator = Regex("\\r\\n|[\\r\\n]|[,،]+\\s*|(?<=[.!?؟।])\\s+")
    private val edge = Regex("^([\\s\\p{So}\\uFE0F\\u200D]*)(.*?)([\\s\\p{So}\\uFE0F\\u200D]*)$")
    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
        .lowercase(Locale.ROOT).replace(accents, "").replace('أ','ا').replace('إ','ا').replace('آ','ا')
        .replace('’','\'').replace('‘','\'').replace('؟','?').replace(spaces," ").trim()
    init {
        val rows = JSONArray(json)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            val outputs = Array(codes.size) { row.getString(it) }
            for (j in 0 until row.length()) {
                val key = norm(row.getString(j))
                if (key.isEmpty()) continue
                val existing = index.put(key, outputs)
                require(existing == null || existing === outputs)
            }
        }
    }
    private fun phrase(raw: String, column: Int, source: String): String? {
        val groups = edge.matchEntire(raw)?.groupValues ?: return null
        val content = groups[2]
        val punctuation = endings.find(content)?.value.orEmpty()
        val key = norm(content.dropLast(punctuation.length))
        if ("…" in punctuation && key in setOf("وصلت","خلصت","دفعت","يشتغل")) return null
        val question = '?' in punctuation || '؟' in punctuation
        val row = (if (question) index["$key?"] else null) ?: index[key] ?: return null
        val value = row[column].takeIf { it.isNotEmpty() } ?: return null
        if (source != "auto") {
            val sourceIndex = codes.indexOf(source)
            if (sourceIndex >= 3) {
                if (key != norm(row[sourceIndex])) return null
            } else if (key == norm(row[3]) || key == norm(row[4])) return null
        }
        val marks = if (column == 1 || column == 2) punctuation.replace('?', '؟') else punctuation.replace('؟', '?')
        val tail = when {
            column != 3 -> marks.replace('।', '.')
            marks == "." -> "।"
            else -> marks
        }
        return groups[1] + value.replace(endings,"") + tail.ifEmpty { if (value.endsWith("؟")) "؟" else "" } + groups[3]
    }
    fun lookup(text: String, source: String, target: String): String? {
        if (text.isBlank() || text.length > 1200 || (source != "auto" && source !in codes)) return null
        val col = codes.indexOf(target).takeIf { it >= 0 } ?: return null
        if (source == target && target != "ar-IQ") return text
        phrase(text,col,source)?.let { return it }
        val out = StringBuilder()
        var start = 0
        var comma = false
        var hits = 0
        fun appendSegment(end: Int): Boolean {
            val s = text.substring(start,end)
            if (s.isBlank()) { out.append(s); return true }
            val part = phrase(s,col,source) ?: return false
            hits++
            out.append(if ((col == 0 || col == 4) && comma && !part.startsWith("I ") && !part.startsWith("I'"))
                part.replaceFirstChar { it.lowercaseChar() } else part)
            return true
        }
        for (match in separator.findAll(text)) {
            if (!appendSegment(match.range.first) || hits >= 50) return null
            comma = match.value.any { it == '،' || it == ',' }
            out.append(if (col == 0 || col > 2) match.value.replace('،',',') else match.value.replace(',','،'))
            start = match.range.last + 1
        }
        return if (start > 0 && appendSegment(text.length) && hits > 0) out.toString() else null
    }
    companion object {
        @Volatile private var current: SoulPhrases? = null
        fun load(context: Context): SoulPhrases = current ?: synchronized(this) {
            current ?: context.assets.open("soul-phrases.json").bufferedReader().use { SoulPhrases(it.readText()) }
                .also { current = it }
        }
    }
}

internal data class SoulRequest(val text: String, val source: String, val target: String)

/** Limited to a single open panel and never written to storage. */
internal class TranslationMemory(private val now: () -> Long = { android.os.SystemClock.elapsedRealtime() }) {
    private val entries = LinkedHashMap<SoulRequest, Pair<Long, String>>(16, 0.75f, true)
    @Synchronized fun find(request: SoulRequest): String? {
        val (expires, result) = entries[request] ?: return null
        if (now() < expires) return result
        entries.remove(request)
        return null
    }
    @Synchronized fun remember(request: SoulRequest, result: String) {
        entries[request] = (now() + 600_000L) to result
        if (entries.size > 32) entries.remove(entries.keys.first())
    }
    @Synchronized fun clear() = entries.clear()
}
