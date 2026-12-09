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
}
