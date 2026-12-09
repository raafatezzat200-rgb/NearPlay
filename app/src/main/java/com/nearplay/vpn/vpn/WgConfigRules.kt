package com.nearplay.vpn.vpn

/**
 * إضافة قواعد Split Tunneling لإعدادات WireGuard (دالة نقية قابلة للاختبار):
 *  - وضع الألعاب: IncludedApplications = الألعاب بس.
 *  - غير كده: ExcludedApplications = التطبيقات المستثناة + تطبيقنا (عشان قياس البينج يطلع مباشرة).
 */
object WgConfigRules {
    fun apply(conf: String, gameMode: Boolean, gameApps: Set<String>, excludedApps: Set<String>, selfPackage: String): String {
        val rule = if (gameMode && gameApps.isNotEmpty()) {
            "IncludedApplications = " + gameApps.sorted().joinToString(", ")
        } else {
            "ExcludedApplications = " + (excludedApps + selfPackage).sorted().joinToString(", ")
        }
        val out = StringBuilder()
        var inserted = false
        conf.lines()
            .filterNot {
                val t = it.trim()
                t.startsWith("IncludedApplications", true) || t.startsWith("ExcludedApplications", true)
            }
            .forEach { line ->
                out.append(line).append('\n')
                if (!inserted && line.trim().equals("[Interface]", ignoreCase = true)) {
                    out.append(rule).append('\n')
                    inserted = true
                }
            }
        require(inserted) { "إعدادات WireGuard ناقصة قسم [Interface]" }
        return out.toString()
    }

    /** قيمة Endpoint في قسم [Peer] */
    fun endpoint(conf: String): String? =
        conf.lines().map { it.trim() }.firstOrNull { it.startsWith("Endpoint", ignoreCase = true) && it.contains("=") }
            ?.substringAfter("=")?.trim()?.takeIf { it.isNotBlank() }

    /** نفس الإعدادات بـ Endpoint مختلف */
    fun withEndpoint(conf: String, endpoint: String): String =
        conf.lines().joinToString("\n") { line ->
            val t = line.trim()
            if (t.startsWith("Endpoint", ignoreCase = true) && t.contains("=")) "Endpoint = $endpoint" else line
        }

    /**
     * PersistentKeepalive = 25 لو مش موجود: بيبدأ الـ handshake فوراً، وبيحافظ على الاتصال
     * من ورا NAT بتاع شبكات الموبايل (من غيره الاتصال ممكن "ينام" لو مفيش حركة).
     */
    fun ensureKeepalive(conf: String): String {
        if (conf.lines().any { it.trim().startsWith("PersistentKeepalive", ignoreCase = true) }) return conf
        val out = StringBuilder()
        var inPeer = false
        var added = false
        for (line in conf.lines()) {
            val t = line.trim()
            if (t.startsWith("[")) {
                if (inPeer && !added) { out.append("PersistentKeepalive = 25\n"); added = true }
                inPeer = t.equals("[Peer]", ignoreCase = true)
            }
            out.append(line).append('\n')
        }
        if (inPeer && !added) out.append("PersistentKeepalive = 25\n")
        return out.toString()
    }
}
