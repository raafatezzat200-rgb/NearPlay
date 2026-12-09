package com.nearplay.vpn.data

import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Server
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * سيرفر مجاني بضغطة واحدة عن طريق Cloudflare WARP (بروتوكول WireGuard):
 *  1) بنعمل مفتاح WireGuard جديد على الجهاز (المفتاح الخاص ما بيطلعش من الموبايل).
 *  2) بنسجّل جهاز جديد في WARP بالمفتاح العام، وبيرجع لنا عنوان الواجهة ومفتاح السيرفر.
 *  3) بنبني إعدادات WireGuard عادية، فتشتغل مع كل مميزات التطبيق (قفل الماتش، القرب، Split Tunneling...).
 *
 * ملحوظة: ده استخدام غير رسمي لخدمة WARP المجانية، وCloudflare تقدر توقفه في أي وقت.
 * WARP بيوصّل لأقرب مركز بيانات تلقائياً، فمفيش اختيار دولة.
 */
object WarpProvisioner {
    private const val DEFAULT_PEER_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
    private const val DEFAULT_ENDPOINT = "engage.cloudflareclient.com:2408"

    // نسخ الـ API اللي بنجربها بالترتيب
    private val apiVersions = listOf(
        "v0a2158" to "a-6.10-2158",
        "v0a1922" to "a-6.3-1922",
    )

    suspend fun create(): Server = withContext(Dispatchers.IO) {
        val keys = KeyPair()
        val body = JSONObject()
            .put("install_id", "")
            .put("fcm_token", "")
            .put("tos", isoNow())
            .put("key", keys.publicKey.toBase64())
            .put("type", "Android")
            .put("locale", "en_US")
            .toString()

        var lastError: Exception? = null
        for ((version, client) in apiVersions) {
            try {
                val resp = post("https://api.cloudflareclient.com/$version/reg", body, client)
                return@withContext buildServer(JSONObject(resp), keys)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw IOException("تعذّر إنشاء سيرفر WARP المجاني: ${lastError?.message ?: "خطأ غير معروف"}")
    }

    private fun buildServer(resp: JSONObject, keys: KeyPair): Server {
        val cfg = resp.getJSONObject("config")
        val peer = cfg.getJSONArray("peers").getJSONObject(0)
        val peerKey = peer.optString("public_key").ifBlank { DEFAULT_PEER_KEY }
        val endpoint = peer.optJSONObject("endpoint")?.optString("host")?.takeIf { it.contains(":") } ?: DEFAULT_ENDPOINT
        val addr = cfg.getJSONObject("interface").getJSONObject("addresses")
        val v4 = addr.getString("v4")
        val v6 = addr.optString("v6")

        val address = if (v6.isNotBlank()) "$v4/32, $v6/128" else "$v4/32"
        val conf = """
            [Interface]
            PrivateKey = ${keys.privateKey.toBase64()}
            Address = $address
            DNS = 1.1.1.1, 1.0.0.1
            MTU = 1280

            [Peer]
            PublicKey = $peerKey
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = $endpoint
            PersistentKeepalive = 25
        """.trimIndent()

        val id = resp.optString("id").filter { it.isLetterOrDigit() }.take(8).ifBlank { System.currentTimeMillis().toString(36) }
        return Server(
            id = "warp-$id",
            name = "WARP مجاني",
            country = "",                      // WARP بيختار أقرب مركز بيانات لوحده
            countryName = "تلقائي (Cloudflare)",
            city = "",
            region = null,
            protocol = Protocol.WIREGUARD,
            // بنقيس البينج لـ 1.1.1.1 لأنه نفس شبكة Cloudflare وأقرب مركز ليك،
            // ومنفذ WARP نفسه UDP ومينفعش يتقاس بـ TCP
            host = "1.1.1.1",
            pingPort = 443,
            xrayOutbound = null,
            wgConfig = conf,
            manual = true,
        )
    }

    private fun post(url: String, body: String, clientVersion: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        c.setRequestProperty("User-Agent", "okhttp/3.12.1")
        c.setRequestProperty("CF-Client-Version", clientVersion)
        try {
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun isoNow(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
}
