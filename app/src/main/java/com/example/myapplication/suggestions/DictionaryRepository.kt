package com.example.myapplication.suggestions

import android.content.Context
import android.util.AtomicFile
import juloo.cdict.Cdict
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class DictionaryRepository private constructor(private val context: Context) {
    private val directory = File(context.filesDir, "dictionaries").apply { mkdirs() }
    private val cache = mutableMapOf<String, Array<Cdict>>()
    private fun file(id: String): File { DictionaryFiles.entry(id); return File(directory, id + ".dict") }
    private val bundled = context.assets.list("bundled").orEmpty().toSet()
    private val settings = context.getSharedPreferences("soul_dictionary_bundles", Context.MODE_PRIVATE)
    fun installed(id: String) = "$id.dict" in bundled || "$id.dict.gz" in bundled
    /** Android's asset packager may transparently unpack .gz assets and strip the suffix. */
    private fun bundledBytes(id: String): ByteArray = when {
        "$id.dict" in bundled -> context.assets.open("bundled/$id.dict").use { DictionaryFiles.readLimited(it) }
        "$id.dict.gz" in bundled -> context.assets.open("bundled/$id.dict.gz").use(DictionaryFiles::decompress)
        else -> error("Bundled dictionary missing: $id")
    }
    @Synchronized fun restoreBundled(id: String) {
        DictionaryFiles.entry(id)
        check(installed(id)) { "No bundled dictionary" }
        val data = bundledBytes(id)
        DictionaryFiles.verify(data, DictionaryFiles.entry(id).sha256)
        val restored = Cdict.of_bytes(data)
        check(restored.any { it.name == "main" }) { "Missing main dictionary" }
        AtomicFile(file(id)).delete()
        cache[id] = restored
        settings.edit().remove("disabled_$id").apply(); changed()
    }
    @Synchronized fun releaseMemory() { cache.clear() }

    /** Network work must be called from a worker. No typed text is ever sent to this endpoint. */
    fun install(id: String) {
        val entry = DictionaryFiles.entry(id)
        val connection = URL(DictionaryFiles.url(id, Cdict.format_version())).openConnection() as HttpsURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept-Encoding", "identity")
        val data = try {
            check(connection.responseCode == 200) { "HTTP " + connection.responseCode }
            connection.inputStream.use(DictionaryFiles::decompress)
        } finally { connection.disconnect() }
        DictionaryFiles.verify(data, entry.sha256)
        val dictionaries = Cdict.of_bytes(data)
        check(dictionaries.any { it.name == "main" }) { "Missing main dictionary" }
        synchronized(this) {
            val atomic = AtomicFile(file(id))
            val output = atomic.startWrite()
            try { output.write(data); atomic.finishWrite(output) }
            catch (error: Exception) { atomic.failWrite(output); throw error }
            cache[id] = dictionaries
        }
        settings.edit().remove("disabled_$id").apply()
        changed()
    }
    @Synchronized fun load(id: String): Array<Cdict>? {
        cache[id]?.let { return it }
        if (!installed(id)) return null
        fun decode(data: ByteArray): Array<Cdict> {
            DictionaryFiles.verify(data, DictionaryFiles.entry(id).sha256)
            return Cdict.of_bytes(data).also { check(it.any { dict -> dict.name == "main" }) }
        }
        // All supported dictionaries ship in the APK. Never prefer stale external copies.
        val loaded = decode(bundledBytes(id))
        if (cache.size >= 2) cache.clear()
        cache[id] = loaded
        return loaded
    }

    @Synchronized fun uninstall(id: String) {
        AtomicFile(file(id)).delete()
        cache.remove(id)
        settings.edit().putBoolean("disabled_$id", true).apply()
        changed()
    }
    private fun changed() {
        val prefs = context.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE)
        prefs.edit().putLong("dictionary_revision", System.currentTimeMillis()).apply()
    }
    companion object {
        @Volatile private var instance: DictionaryRepository? = null
        fun get(context: Context): DictionaryRepository = instance ?: synchronized(this) {
            instance ?: DictionaryRepository(context.applicationContext).also { instance = it }
        }
    }
}

