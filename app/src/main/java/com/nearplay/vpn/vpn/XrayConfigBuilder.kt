package com.nearplay.vpn.vpn

import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.model.Server
import org.json.JSONArray
import org.json.JSONObject

/**
 * بيبني ملف إعدادات Xray كامل:
 *  - inbound من نوع tun: Xray بيقرأ الحزم مباشرة من واجهة الـ VPN (fd بيتبعت من VpnService).
 *  - outbound "proxy" = إعدادات السيرفر، و direct و block.
 *  - فلتر اتصالات اللعبة (اختياري): يسمح لاتصالات اللعبة بالدول القريبة بس ويحجب الباقي.
 */
object XrayConfigBuilder {

    private val PRIVATE_CIDRS = listOf(
        "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8",
        "169.254.0.0/16", "fc00::/7", "fe80::/10",
    )

    fun build(server: Server, s: AppSettings, gameDomains: List<String>, geoIpAvailable: Boolean): String {
        val proxy = JSONObject(
            server.xrayOutbound ?: throw IllegalArgumentException("السيرفر ده مفيهوش إعدادات Xray")
        ).put("tag", "proxy")

        val root = JSONObject()
        root.put("log", JSONObject().put("loglevel", "warning"))
        root.put("dns", JSONObject().put("servers", JSONArray().put("1.1.1.1").put("8.8.8.8")))

        root.put("inbounds", JSONArray().put(
            JSONObject()
                .put("tag", "tun-in")
                .put("protocol", "tun")
                .put("settings", JSONObject().put("name", "xray0").put("MTU", 1500))
                .put("sniffing", JSONObject()
                    .put("enabled", true)
                    .put("destOverride", JSONArray().put("http").put("tls").put("quic")))
        ))

        // أول outbound هو الافتراضي: كل حاجة بتعدي على السيرفر إلا لو قاعدة قالت غير كده
        root.put("outbounds", JSONArray()
            .put(proxy)
            .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            .put(JSONObject().put("tag", "block").put("protocol", "blackhole")))

        val rules = JSONArray()
        rules.put(rule().put("ip", JSONArray(PRIVATE_CIDRS)).put("outboundTag", "direct"))
        rules.put(rule().put("port", "53").put("outboundTag", "proxy"))

        val geoFilterActive = s.gameGeoFilter && s.gameMode && s.gameGeoCountries.isNotEmpty()
        if (geoFilterActive) {
            if (!geoIpAvailable) {
                throw IllegalStateException("فلتر دول اللعبة محتاج ملف geoip.dat (راجع الشرح). اقفل الفلتر أو ضيف الملف.")
            }
            if (gameDomains.isNotEmpty()) {
                // دومينات تسجيل الدخول والمتجر لازم تفضل شغالة حتى لو سيرفراتها بعيدة
                rules.put(rule()
                    .put("domain", JSONArray(gameDomains.map { "domain:$it" }))
                    .put("outboundTag", "proxy"))
            }
            rules.put(rule()
                .put("ip", JSONArray(s.gameGeoCountries.map { "geoip:${it.lowercase()}" }))
                .put("outboundTag", "proxy"))
            rules.put(rule().put("network", "tcp,udp").put("outboundTag", "block"))
        }

        root.put("routing", JSONObject()
            .put("domainStrategy", "IPIfNonMatch")
            .put("rules", rules))
        return root.toString()
    }

    private fun rule() = JSONObject().put("type", "field")
}
