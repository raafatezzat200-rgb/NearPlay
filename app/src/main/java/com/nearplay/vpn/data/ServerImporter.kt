package com.nearplay.vpn.data

import java.net.URI
import java.net.URLDecoder
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Region
import com.nearplay.vpn.model.Server
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * تحويل اللي المستخدم يلصقه إلى Server حقيقي:
 *  - إعدادات WireGuard كاملة (تبدأ بـ [Interface])
 *  - رابط vless:// (Reality أو TLS، عبر tcp أو ws)
 */
object ServerImporter {

    private const val MAX_INPUT = 20_000

    fun parse(input: String, country: String, countryName: String, city: String, region: Region?): Server {
        val text = input.trim()
        require(text.length <= MAX_INPUT) { "النص طويل جداً" }
        return when {
            text.contains("[Interface]", ignoreCase = true) -> fromWireGuard(text, country, countryName, city, region)
            text.startsWith("vless://", ignoreCase = true) -> fromVless(text, country, countryName, city, region)
            else -> throw IllegalArgumentException("الصيغة غير مدعومة: الصق إعدادات WireGuard أو رابط vless://")
        }
    }

    private fun fromWireGuard(conf: String, cc: String, cn: String, city: String, region: Region?): Server {
        val endpoint = conf.lines().map { it.trim() }
            .firstOrNull { it.startsWith("Endpoint", ignoreCase = true) }
            ?.substringAfter("=")?.trim()
            ?: throw IllegalArgumentException("مفيش Endpoint في إعدادات WireGuard")
        val host = endpoint.substringBeforeLast(":").removePrefix("[").removeSuffix("]")
        return Server(
            id = "wg-" + UUID.randomUUID().toString().take(8),
            name = listOf(city, cn).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { host },
            country = cc.uppercase(), countryName = cn, city = city, region = region,
            protocol = Protocol.WIREGUARD,
            host = host,
            // WireGuard بيشتغل UDP؛ قياس البينج بيكون على منفذ TCP مفتوح على نفس السيرفر.
            // سكربت السيرفر المرفق بيفتح 443/TCP (Xray). غيّره لو سيرفرك مختلف.
            pingPort = 443,
            xrayOutbound = null,
            wgConfig = conf,
        )
    }

    private val UUID_RE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    private fun fromVless(link: String, cc: String, cn: String, city: String, region: Region?): Server {
        val uri = try { URI(link) } catch (e: Exception) { throw IllegalArgumentException("رابط vless غير صالح") }
        val uuid = uri.userInfo?.takeIf { UUID_RE.matches(it) } ?: throw IllegalArgumentException("الرابط ناقص UUID صحيح")
        val host = uri.host?.removePrefix("[")?.removeSuffix("]")?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("الرابط ناقص العنوان")
        val port = if (uri.port in 1..65535) uri.port else 443
        val query: Map<String, String> = (uri.rawQuery ?: "").split('&').filter { it.contains('=') }.associate {
            val k = it.substringBefore('=')
            val v = it.substringAfter('=')
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }
        fun q(k: String) = query[k]?.takeIf { it.isNotBlank() }

        val security = q("security") ?: "none"
        val network = q("type") ?: "tcp"

        val user = JSONObject().put("id", uuid).put("encryption", "none")
        q("flow")?.let { user.put("flow", it) }

        val stream = JSONObject().put("network", network).put("security", security)
        when (security) {
            "reality" -> stream.put("realitySettings", JSONObject()
                .put("serverName", q("sni") ?: "")
                .put("fingerprint", q("fp") ?: "chrome")
                .put("publicKey", q("pbk") ?: throw IllegalArgumentException("رابط Reality ناقص pbk"))
                .put("shortId", q("sid") ?: "")
                .put("spiderX", q("spx") ?: "/"))
            "tls" -> stream.put("tlsSettings", JSONObject()
                .put("serverName", q("sni") ?: host)
                .put("fingerprint", q("fp") ?: "chrome")
                .put("allowInsecure", q("allowInsecure") == "1"))
        }
        if (network == "ws") {
            stream.put("wsSettings", JSONObject()
                .put("path", q("path") ?: "/")
                .put("headers", JSONObject().put("Host", q("host") ?: q("sni") ?: host)))
        }

        val outbound = JSONObject()
            .put("protocol", "vless")
            .put("settings", JSONObject().put("vnext", JSONArray().put(
                JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user)))))
            .put("streamSettings", stream)

        val label = uri.fragment?.takeIf { it.isNotBlank() }
        return Server(
            id = "x-" + UUID.randomUUID().toString().take(8),
            name = label ?: listOf(city, cn).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { host },
            country = cc.uppercase(), countryName = cn, city = city, region = region,
            protocol = Protocol.XRAY,
            host = host,
            pingPort = port,
            xrayOutbound = outbound.toString(),
            wgConfig = null,
        )
    }
}
