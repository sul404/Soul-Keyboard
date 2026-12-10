package com.example.myapplication.suggestions

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

data class DictionaryEntry(val id: String, val title: String, val sha256: String)
object DictionaryFiles {
    // Same v1 files and gzip transport used by Unexpected Keyboard. Hashes cover the
    // decompressed dictionaries, as in the upstream .dict.sha256 files.
    const val BASE_URL = "https://raw.githubusercontent.com/Julow/Unexpected-Keyboard-dictionaries/refs/heads/main"
    const val MAX_BYTES = 16 * 1024 * 1024
    val entries = listOf(
        DictionaryEntry("en_US", "English (US)", "1e41164c29ca4fa1e338d7f0feab8bf64d3a6893c4ae510cede1b14ae9025b6d"),
        DictionaryEntry("ar", "العربية", "69e1acfeb48d84f8e730f1ec0eeee701f684561565293126246c6ff0b62c64a9"),
        DictionaryEntry("fr", "Français", "00bd828d59f96bec7789a0a0496cfc3ab5af6cd0e91382eaec483255705c6972"),
        DictionaryEntry("de", "Deutsch", "013799e076c5d2c89060025d4eb88243c29d9bd8e9b7151fda817f76c3197f1b"),
        DictionaryEntry("es", "Español", "891fc1bb88dbd10ea98fec1f4d357a20976e44e70959b18a284551294e875b50"),
        DictionaryEntry("pt_BR", "Português", "240deb1a4db8042656c894410396a8f43bb30184f53a9be7548ca8cd194b0c6a"),
        DictionaryEntry("it", "Italiano", "1584c75a9a7b81a7cf007730053ce2ec1bc8929cd804785583605ee4b89556c3"),
        DictionaryEntry("tr", "Türkçe", "9cca4a8acf10729eca14cd617c4fc6ef748594ce4c34b7cab017b90ac422386c"),
        DictionaryEntry("fa_IR", "فارسی", "3cadd67b61c764f763cb82ad351580094f75937f939079e884f71e77db3226d3"),
        DictionaryEntry("ur", "اردو", "c55226952206637e6d345b52f4b6108155eb4a37c855fb538b7b9622664c8eb5"),
        DictionaryEntry("ru", "Русский", "498b8d40ab42eb846f5658bc0d11eac6e635d74cec8a421a152f54fee235ec5e"),
        DictionaryEntry("uk", "Українська", "60cb2385657fbfb2e9b71f2ca131041d6022a08a2d5e1057524ef61e784e1985"),
        DictionaryEntry("el", "Ελληνικά", "04795ed5263524995bafd5e2ec3c82106ec75402a8919b283be41fc9ffa9e793"),
        DictionaryEntry("iw", "עברית", "8cb5979face3920cf271bb0f46448919741ec4eb0c3836d469aec620ac48c987"),
        DictionaryEntry("nl", "Nederlands", "58cde98333983f6f641efefcc8ca8cd0b5377b4beebe076304a6ee6e43892368"),
        DictionaryEntry("sv", "Svenska", "191ac79883666fe1a3248befd60dea3e0eb5994e322174c206f2bfcf0a4e93f1"),
    )
    fun entry(id: String) = entries.first { it.id == id }
    fun url(id: String, version: Int): String {
        entry(id)
        require(version == 1) { "Unsupported dictionary format" }
        return BASE_URL + "/v" + version + "/" + id + ".dict"
    }
    fun readLimited(input: InputStream, maximum: Int = MAX_BYTES): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            require(output.size() + read <= maximum) { "Dictionary is too large" }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
    fun decompress(input: InputStream): ByteArray = GZIPInputStream(input).use { readLimited(it) }
    fun verify(data: ByteArray, expected: String) {
        val actual = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        require(actual.equals(expected, ignoreCase = true)) { "Dictionary checksum mismatch" }
        require(data.size >= 5 && data[0] == 68.toByte() && data[1] == 105.toByte() &&
            data[2] == 99.toByte() && data[3] == 1.toByte()) { "Invalid dictionary header" }
    }
}

