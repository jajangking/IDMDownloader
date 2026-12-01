package com.idm.app.util

import java.net.URLDecoder

object UrlUtils {

    private val URL_REGEX = Regex("""https?://[^\s<>\"'\])}]+""", RegexOption.IGNORE_CASE)

    /** Ambil URL pertama dari teks (misalnya teks yang dibagikan browser). */
    fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return trimmed.takeWhile { !it.isWhitespace() }
        }
        return URL_REGEX.find(trimmed)?.value
    }

    fun normalize(input: String): String {
        val trimmed = input.trim()
        return when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            else -> "https://$trimmed"
        }
    }

    fun host(url: String): String = runCatching { java.net.URL(url).host }.getOrDefault(url)

    /** Nama file dari path URL; fallback ke "download". */
    fun nameFromUrl(url: String): String {
        val raw = runCatching { java.net.URL(url).path }
            .getOrDefault(url)
            .substringAfterLast('/', "")
        val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val clean = decoded.substringAfter('?', decoded).trim()
        return sanitize(clean.ifBlank { "download" })
    }

    /** Nama file dari header Content-Disposition, atau null. */
    fun nameFromDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8 = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)
        val plain = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)
        val raw = utf8 ?: plain ?: return null
        val decoded = runCatching { URLDecoder.decode(raw.trim().trim('"'), "UTF-8") }
            .getOrDefault(raw)
        return sanitize(decoded).takeIf { it.isNotBlank() && it != "download" }
    }

    fun sanitize(name: String): String {
        val stripped = name.trim().replace(Regex("[\\/\\\\:*?\"<>|\\p{Cntrl}]"), "_")
        return stripped.trim('.', ' ').take(180).ifBlank { "download" }
    }
}
