package com.nearplay.vpn.model

import org.json.JSONArray
import org.json.JSONObject

enum class Protocol { XRAY, WIREGUARD;
    companion object {
        fun parse(s: String): Protocol = when (s.lowercase()) {
            "wireguard", "wg" -> WIREGUARD
            else -> XRAY
        }
    }
}

/** المناطق المستخدمة في فلتر القرب الجغرافي */
enum class Region(val code: String, val label: String) {
    ME("ME", "الشرق الأوسط"),
    AF("AF", "أفريقيا"),
    EU("EU", "أوروبا"),
    AS("AS", "آسيا"),
    NA("NA", "أمريكا الشمالية"),
    SA("SA", "أمريكا الجنوبية"),
    OC("OC", "أوقيانوسيا");

    companion object {
        fun parse(s: String?): Region? = values().firstOrNull { it.code.equals(s, true) }
    }
}

data class Server(
    val id: String,
    val name: String,
    val country: String,      // ISO code: PL, DE, EG ...
    val countryName: String,
    val city: String,
    val region: Region?,
    val protocol: Protocol,
    val host: String,         // عنوان السيرفر لقياس البينج
    val pingPort: Int,        // منفذ TCP مفتوح للقياس (443 مثلاً)
    val xrayOutbound: String?,// JSON لـ outbound الخاص بـ Xray
    val wgConfig: String?,    // نص إعدادات WireGuard
    val manual: Boolean = false, // true = أضافه المستخدم يدوياً من داخل التطبيق
) {
    fun toJson(): String = JSONObject().apply {
        put("id", id); put("name", name); put("country", country)
        put("countryName", countryName); put("city", city)
        put("region", region?.code ?: "")
        put("protocol", protocol.name.lowercase()); put("host", host); put("pingPort", pingPort)
        xrayOutbound?.let { put("xrayOutbound", JSONObject(it)) }
        wgConfig?.let { put("wgConfig", it) }
    }.toString()

    companion object {
        fun fromJson(o: JSONObject): Server = Server(
            id = o.getString("id"),
            name = o.optString("name", o.getString("id")),
            country = o.optString("country", "").uppercase(),
            countryName = o.optString("countryName", o.optString("country", "")),
            city = o.optString("city", ""),
            region = Region.parse(o.optString("region", "")),
            protocol = Protocol.parse(o.optString("protocol", "xray")),
            host = o.getString("host"),
            pingPort = o.optInt("pingPort", 443),
            xrayOutbound = o.optJSONObject("xrayOutbound")?.toString(),
            wgConfig = o.optString("wgConfig", "").ifBlank { null },
        )
    }
}

data class ServerList(val servers: List<Server>, val gameDomains: List<String>) {
    companion object {
        fun parse(text: String): ServerList {
            val root = JSONObject(text)
            val arr = root.optJSONArray("servers") ?: JSONArray()
            val servers = (0 until arr.length()).mapNotNull { i ->
                runCatching { Server.fromJson(arr.getJSONObject(i)) }.getOrNull()
            }
            val gd = root.optJSONArray("gameDomains") ?: JSONArray()
            return ServerList(servers, (0 until gd.length()).map { gd.getString(it) })
        }
    }
}

data class PingResult(val medianMs: Int, val jitterMs: Int, val lossPct: Int) {
    val ok: Boolean get() = lossPct < 100 && medianMs >= 0
    /** درجة الجودة: أقل = أفضل. البينج + التذبذب + عقوبة على فقد الحزم */
    val score: Int get() = if (!ok) Int.MAX_VALUE else medianMs + jitterMs + lossPct * 5

    companion object { val FAILED = PingResult(-1, 0, 100) }
}

/** مؤشر القرب الظاهر للمستخدم */
enum class Proximity(val label: String, val bars: Int) {
    VERY_NEAR("قريب جداً", 4),
    NEAR("قريب", 3),
    MEDIUM("متوسط", 2),
    FAR("بعيد", 1),
    DOWN("لا يستجيب", 0);

    companion object {
        fun of(p: PingResult?): Proximity = when {
            p == null || !p.ok -> DOWN
            p.medianMs <= 40 -> VERY_NEAR
            p.medianMs <= 80 -> NEAR
            p.medianMs <= 150 -> MEDIUM
            else -> FAR
        }
    }
}

data class ServerWithPing(val server: Server, val ping: PingResult?) {
    val proximity: Proximity get() = Proximity.of(ping)
}

sealed class VpnState {
    data object Disconnected : VpnState()
    data object Measuring : VpnState()          // قياس البينج قبل الاتصال
    data class Connecting(val server: Server) : VpnState()
    data class Connected(val server: Server) : VpnState()
    data class Reconnecting(val server: Server) : VpnState()
    data class Error(val message: String) : VpnState()
}

/** تقييم ثبات الاتصال من آخر قياسات البينج */
enum class Stability(val label: String) { STABLE("ثابت"), UNSTABLE("متذبذب"), LOSSY("فقد حزم"), DOWN("منقطع"), UNKNOWN("—") }

data class LiveStats(
    val downBps: Long = 0,
    val upBps: Long = 0,
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val lossPct: Int? = null,
    val stability: Stability = Stability.UNKNOWN,
)
