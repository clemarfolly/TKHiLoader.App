package com.clemarfolly.tkhiloader.remote

import android.util.Base64
import com.clemarfolly.tkhiloader.data.ServerConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * Navega em listagens de diretório HTML (autoindex do Apache, nginx, lighttpd,
 * "python -m http.server", IIS etc.) extraindo os links.
 */
class HttpBrowser(private val server: ServerConfig) : RemoteBrowser {

    override val rootPath: String = run {
        var a = server.address.trim()
        if (!a.startsWith("http://", true) && !a.startsWith("https://", true)) a = "http://$a"
        if (!a.endsWith("/")) a += "/"
        a
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "TKHiLoader-Android")
        if (server.user.isNotBlank()) {
            val token = Base64.encodeToString("${server.user}:${server.password}".toByteArray(), Base64.NO_WRAP)
            c.setRequestProperty("Authorization", "Basic $token")
        }
        return c
    }

    private fun fetch(url: String, limit: Int): Pair<ByteArray, String> {
        val c = open(url)
        try {
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code ${c.responseMessage ?: ""}".trim())
            val finalUrl = c.url.toString()
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > limit) throw IOException("Arquivo grande demais")
                }
            }
            return out.toByteArray() to finalUrl
        } finally {
            c.disconnect()
        }
    }

    override fun list(path: String): List<RemoteEntry> {
        val (bytes, finalUrl) = fetch(path, 8 * 1024 * 1024)
        val html = String(bytes, Charsets.UTF_8)
        val base = URL(if (finalUrl.endsWith("/")) finalUrl else path)
        val baseStr = base.toString().substringBefore('?').substringBefore('#')

        val result = LinkedHashMap<String, RemoteEntry>()
        for (m in HREF.findAll(html)) {
            val href = (m.groups[1] ?: m.groups[2] ?: m.groups[3])?.value?.trim() ?: continue
            if (href.isEmpty() || href.startsWith("?") || href.startsWith("#") ||
                href.startsWith("mailto:", true) || href.startsWith("javascript:", true)
            ) continue
            val resolved = runCatching { URL(base, href.replace("&amp;", "&")) }.getOrNull() ?: continue
            val abs = resolved.toString().substringBefore('#').substringBefore('?')
            if (!abs.startsWith(baseStr) || abs == baseStr) continue
            val rest = abs.removePrefix(baseStr)
            val trimmed = rest.trimEnd('/')
            if (trimmed.isEmpty() || trimmed.contains('/')) continue
            val name = runCatching { URLDecoder.decode(trimmed.replace("+", "%2B"), "UTF-8") }.getOrDefault(trimmed)
            if (name == "." || name == "..") continue
            result.putIfAbsent(abs, RemoteEntry(name, abs, rest.endsWith("/")))
        }
        return sortEntries(result.values.toList())
    }

    override fun download(path: String): ByteArray = fetch(path, RemoteBrowser.MAX_DOWNLOAD).first

    companion object {
        private val HREF = Regex("""href\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>"']+))""", RegexOption.IGNORE_CASE)
    }
}
