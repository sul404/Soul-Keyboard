package com.example.myapplication.emoji

import android.content.Context
import android.util.AtomicFile
import com.example.myapplication.suggestions.DictionaryFiles
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

class EmojiRepository private constructor(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, "unicode-emoji.txt"))
    private val prefs = context.getSharedPreferences("soul_emoji", Context.MODE_PRIVATE)
    init { if (!prefs.contains("checked")) prefs.edit().putLong("checked", System.currentTimeMillis()).apply() }
    private val lock = Any()
    private var epoch = 0L
    private val downloading = AtomicBoolean(false)
    @Volatile private var cache: EmojiCatalog? = null
    private fun downloaded() = file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()
    fun installed() = true
    fun restoreBundled() { prefs.edit().putBoolean("bundledDisabled", false).apply() }
    fun releaseMemory() = synchronized(lock) { cache = null }
    fun version(): String = prefs.getString("version", "Bundled Unicode").orEmpty()
    fun automatic() = prefs.getBoolean("automatic", true)
    fun setAutomatic(value: Boolean) { prefs.edit().putBoolean("automatic", value).apply() }
    fun updateDue(now: Long = System.currentTimeMillis()) = installed() && automatic() &&
        now - prefs.getLong("checked", 0L) >= 7L * 24 * 60 * 60 * 1000 &&
        now - prefs.getLong("attempted", 0L) >= 6L * 60 * 60 * 1000

    // Disk and network methods are called on a worker, never the keyboard UI thread.
    fun load(): EmojiCatalog? = synchronized(lock) {
        cache ?: run {
            val downloaded = if (downloaded()) runCatching { file.openRead().use { EmojiCatalog.parse(DictionaryFiles.readLimited(it, EmojiCatalog.MAX_BYTES).toString(Charsets.UTF_8)) } }.getOrNull() else null
            (downloaded ?: runCatching { context.assets.open("bundled/emoji-test.txt").use { EmojiCatalog.parse(DictionaryFiles.readLimited(it, EmojiCatalog.MAX_BYTES).toString(Charsets.UTF_8)) } }.getOrNull()).let { it?.let(::supportedCatalog) }.also { cache = it }
        }
    }
    fun update(fetch: () -> ByteArray = ::download): EmojiCatalog {
        check(downloading.compareAndSet(false, true)) { "Download already running" }
        val token = synchronized(lock) { epoch }
        prefs.edit().putLong("attempted", System.currentTimeMillis()).apply()
        try {
            val bytes = fetch()
            require(bytes.size <= EmojiCatalog.MAX_BYTES)
            val catalog = EmojiCatalog.parse(bytes.toString(Charsets.UTF_8))
            require(catalog.entries.size >= 1000 && catalog.groups.size >= 5) { "Incomplete emoji catalog" }
            val supported = supportedCatalog(catalog)
            synchronized(lock) {
                check(token == epoch) { "Download cancelled" }
                val stream = file.startWrite()
                try { stream.write(bytes); file.finishWrite(stream) }
                catch (failure: Throwable) { file.failWrite(stream); throw failure }
                cache = supported
                prefs.edit().putBoolean("bundledDisabled", false).putString("version", catalog.version).putLong("checked", System.currentTimeMillis()).apply()
            }
            return supported
        } finally { downloading.set(false) }
    }
    // Use the same system typeface as the emoji cells. Run once on the loading worker
    // and cache the result: unsupported new sequences must not become selectable boxes.
    private fun supportedCatalog(catalog: EmojiCatalog): EmojiCatalog {
        val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.DEFAULT
            textSize = 23f * context.resources.displayMetrics.scaledDensity
        }
        return catalog.copy(entries = catalog.entries.filter { it.group != "Component" && paint.hasGlyph(it.text) })
    }
    fun page() = prefs.getString("page", "All emoji") ?: "All emoji"
    fun pagePosition() = prefs.getInt("pagePosition", 0)
    fun pageOffset() = prefs.getInt("pageOffset", 0)
    fun savePage(page: String, position: Int, offset: Int) {
        prefs.edit().putString("page", page).putInt("pagePosition", position).putInt("pageOffset", offset).apply()
    }
    fun recent(): List<String> = prefs.getString("recent", "").orEmpty().split("\n").filter { it.isNotEmpty() }
    fun remember(text: String) {
        val values = (listOf(text) + recent()).distinct().take(40)
        prefs.edit().putString("recent", values.joinToString("\n")).apply()
    }
    private fun download(): ByteArray {
        val connection = URL(EmojiCatalog.SOURCE).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 20000
        connection.instanceFollowRedirects = false
        try {
            check(connection.responseCode == 200) { "Unicode download failed" }
            return connection.inputStream.use { DictionaryFiles.readLimited(it, EmojiCatalog.MAX_BYTES) }
        } finally { connection.disconnect() }
    }
    companion object {
        @Volatile private var instance: EmojiRepository? = null
        fun get(context: Context): EmojiRepository = instance ?: synchronized(this) {
            instance ?: EmojiRepository(context.applicationContext).also { instance = it }
        }
    }
}
