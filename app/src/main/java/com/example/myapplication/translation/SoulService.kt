package com.example.myapplication.translation

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.security.KeyStore
import java.util.concurrent.CancellationException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

/** Only the revocable, translation-only device credential is accepted. */
internal object SoulAccess {
    private const val ALIAS = "soul_translate_device_v1"
    fun valid(token: String) = token.matches(Regex("[0-9a-f]{64}"))
    private fun vault(context: Context) = AtomicFile(File(context.noBackupFilesDir, "soul-device.v1"))
    fun linked(context: Context) = vault(context).baseFile.isFile
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    @Synchronized fun save(context: Context, token: String) {
        require(valid(token))
        val key = store().getKey(ALIAS, null) as? SecretKey
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        require(cipher.iv.size == 12)
        val bytes = cipher.iv + cipher.doFinal(token.toByteArray())
        val file = vault(context)
        val stream = file.startWrite()
        try { stream.write(bytes); file.finishWrite(stream) }
        catch (e: Exception) { file.failWrite(stream); throw e }
    }
    @Synchronized fun read(context: Context): String? = runCatching {
        val bytes = vault(context).readFully()
        require(bytes.size == 92)
        val decoder = Cipher.getInstance("AES/GCM/NoPadding")
        decoder.init(Cipher.DECRYPT_MODE, store().getKey(ALIAS,null), GCMParameterSpec(128, bytes, 0, 12))
        String(decoder.doFinal(bytes,12,bytes.size-12), Charsets.UTF_8).takeIf(::valid)
    }.getOrNull()
    @Synchronized fun remove(context: Context) {
        vault(context).delete()
        runCatching { store().deleteEntry(ALIAS) }
    }
}

internal class TranslationFailure(val reason: String) : Exception()
internal class SoulService {
    companion object {
        const val SITE = "https://soul-translate.soulkeyboard.workers.dev"
        val targets = listOf("ar-IQ","ar","en","tr","fa","fr","de","es","ckb","ur","it","pt","ru","hi","ja","zh","bn","id")
        fun label(code: String) = when (code) {
            "ar-IQ" -> "عربي بلمسة عراقية"
            "ar" -> "العربية الفصحى"
            "auto" -> "Auto"
            else -> TranslationModels.name(code)
        }
        fun payload(r: SoulRequest): JSONObject {
            if (r.text.isBlank() || r.text.length > 1200 || r.text.lines().count { it.isNotBlank() } > 24 ||
                (r.source != "auto" && r.source !in targets) || r.target !in targets)
                throw TranslationFailure("Check the languages and the 1,200 character limit.")
            return JSONObject().put("text",r.text).put("source",r.source).put("target",r.target).put("tone","natural")
        }
        fun error(code: Int) = when (code) {
            401,403 -> "Connect a valid Soul device key in settings."
            400,413 -> "Check the languages and the 1,200 character limit."
            429 -> "Translation limit reached. Try again later."
            else -> "Soul translation unavailable. Your text is unchanged."
        }
    }
    @Volatile private var active: HttpsURLConnection? = null
    @Volatile private var cancelled = false
    fun cancel() { cancelled = true; active?.disconnect() }
    private fun post(endpoint:String, token:String, body:JSONObject):JSONObject {
        if (!SoulAccess.valid(token)) throw TranslationFailure(error(401))
        if (cancelled) throw CancellationException()
        val connection = URL("$SITE/v1/$endpoint").openConnection() as HttpsURLConnection
        active = connection
        try {
            if (cancelled) throw CancellationException()
            connection.apply {
                connectTimeout = 8000; readTimeout = 28000
                instanceFollowRedirects = false; useCaches = false
                requestMethod = "POST"; doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization","Bearer $token")
                val bytes = body.toString().toByteArray()
                setFixedLengthStreamingMode(bytes.size)
                outputStream.use { it.write(bytes) }
                if (responseCode != 200) throw TranslationFailure(error(responseCode))
            }
            return connection.inputStream.bufferedReader().use { reader ->
                val chunk = CharArray(2048)
                val result = StringBuilder()
                while (true) {
                    if (cancelled) throw CancellationException()
                    val n = reader.read(chunk)
                    if (n < 0) break
                    if (result.length + n > 65536) throw TranslationFailure(error(502))
                    result.append(chunk, 0, n)
                }
                JSONObject(result.toString())
            }
        } finally { active = null; connection.disconnect() }
    }
    fun verify(token: String) {
        if (post("session",token,JSONObject()).optString("role") != "device") throw TranslationFailure(error(401))
    }
    fun translate(token: String, r: SoulRequest): String {
        val value = post("translate",token,payload(r))
        if (value.optString("target") != r.target || value.optString("source") != r.source) throw TranslationFailure(error(502))
        return (value.opt("translation") as? String)?.takeIf { it.isNotBlank() && it.length <= 12000 }
            ?: throw TranslationFailure(error(502))
    }
}
