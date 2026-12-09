package com.nearplay.vpn.core

import java.net.HttpURLConnection
import java.net.URL

/**
 * عميل HTTP صغير فوق HttpURLConnection:
 *  - HTTPS بس (أي http:// بيترفض هنا، وكمان من network policy في الـ Manifest).
 *  - مهلات اتصال/قراءة واضحة.
 *  - HttpURLConnection في أندرويد بيعمل Connection pooling و gzip تلقائياً.
 */
object Http {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024 // حماية من ردود ضخمة

    fun get(url: String, headers: Map<String, String> = emptyMap()): String = request("GET", url, null, headers)

    fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): String = request("POST", url, body, headers)

    private fun request(method: String, url: String, body: String?, headers: Map<String, String>): String {
        require(url.startsWith("https://", ignoreCase = true)) { "مسموح بروابط https بس" }
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = CONNECT_TIMEOUT_MS
            c.readTimeout = READ_TIMEOUT_MS
            c.instanceFollowRedirects = true
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            if (code !in 200..299) throw HttpStatusException(code)
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BODY_BYTES) throw java.io.IOException("الرد أكبر من المسموح")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            return String(bytes, Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }
}
