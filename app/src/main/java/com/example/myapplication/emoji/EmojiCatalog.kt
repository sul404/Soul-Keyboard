package com.example.myapplication.emoji

data class EmojiEntry(val text: String, val name: String, val group: String)
data class EmojiCatalog(val version: String, val entries: List<EmojiEntry>) {
    val groups: List<String> get() = entries.map { it.group }.distinct()
    companion object {
        const val SOURCE = "https://www.unicode.org/Public/emoji/latest/emoji-test.txt"
        const val MAX_BYTES = 2 * 1024 * 1024
        fun parse(text: String): EmojiCatalog {
            require(text.length <= MAX_BYTES) { "Emoji file too large" }
            val version = Regex("(?m)^# Version: ([0-9]+(?:\\.[0-9]+){1,2})\\s*$").find(text)?.groupValues?.get(1)
                ?: error("Missing Unicode version")
            var group = ""
            val entries = mutableListOf<EmojiEntry>()
            text.lineSequence().forEach { line ->
                when {
                    line.startsWith("# group: ") -> group = line.substringAfter("# group: ").trim().take(100)
                    !line.startsWith("#") && line.contains(';') -> {
                        val status = line.substringAfter(';').substringBefore('#').trim()
                        if (status == "fully-qualified" || status == "component") {
                            require(group.isNotEmpty())
                            val points = line.substringBefore(';').trim().split(Regex("\\s+")).map { it.toInt(16) }
                            require(points.size in 1..32 && points.all { it in 0x20..0x10FFFF && it !in 0xD800..0xDFFF })
                            val value = buildString { points.forEach { appendCodePoint(it) } }
                            val name = line.substringAfter('#').trim().substringAfter(' ').substringAfter(' ').take(160)
                            entries += EmojiEntry(value, name, group)
                            require(entries.size <= 10000)
                        }
                    }
                }
            }
            require(entries.isNotEmpty()) { "Empty Unicode catalog" }
            require(text.trimEnd().endsWith("#EOF")) { "Truncated Unicode catalog" }
            val qualified = Regex("(?m)^# fully-qualified\\s*:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toInt()
            val components = Regex("(?m)^# component\\s*:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toInt()
            require(qualified != null && components != null && qualified + components == entries.size) { "Incomplete status counts" }
            return EmojiCatalog(version, entries.distinctBy { it.text })
        }
    }
}
