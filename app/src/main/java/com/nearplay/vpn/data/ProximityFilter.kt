package com.nearplay.vpn.data

import com.nearplay.vpn.model.Server
import com.nearplay.vpn.model.ServerWithPing

/**
 * قلب نظام "السيرفرات القريبة فقط":
 *  - فلتر السياسة: البروتوكول + الدول المحجوبة + المناطق المسموحة (بيطبق دايماً لو متحدد).
 *  - فلتر البينج: لما وضع "القريب فقط" يكون شغال، أي سيرفر بينجه أعلى من الحد أو مش بيستجيب بيتخفى
 *    وما ينفعش يتختار ولا يتحول له تلقائياً.
 *  - الترتيب: من الأفضل للأسوأ حسب (البينج + التذبذب + الفقد).
 */
object ProximityFilter {

    data class Outcome(
        val visible: List<ServerWithPing>,
        val hiddenByPing: Int,
        val hiddenByRegion: Int,
    )

    /** السيرفرات المسموحة حسب الدول/المناطق/البروتوكول (قبل القياس) */
    fun policyAllows(server: Server, s: AppSettings): Boolean {
        if (s.protocolFilter != null && server.protocol != s.protocolFilter) return false
        // اختيار دولة بعينها بيتقدّم على فلاتر المناطق والدول المحجوبة
        s.preferredCountry?.let { return server.country.equals(it, ignoreCase = true) }
        if (server.country.uppercase() in s.blockedCountries.map { it.uppercase() }) return false
        val regions = s.allowedRegionSet
        if (regions.isNotEmpty() && (server.region == null || server.region !in regions)) return false
        return true
    }

    fun withinLimit(sp: ServerWithPing, s: AppSettings): Boolean {
        val p = sp.ping ?: return false
        return p.ok && p.medianMs <= s.maxPingMs
    }

    /** القائمة اللي بتظهر للمستخدم */
    fun apply(all: List<ServerWithPing>, s: AppSettings): Outcome {
        var byRegion = 0
        var byPing = 0
        val visible = all.filter { sp ->
            when {
                !policyAllows(sp.server, s) -> { if (s.protocolFilter == null || sp.server.protocol == s.protocolFilter) byRegion++; false }
                // لسه ما اتقاسش: بيظهر بعلامة "جاري القياس" لكن مش بيتختار تلقائياً
                sp.ping == null -> true
                s.strictProximity && !withinLimit(sp, s) -> { byPing++; false }
                else -> true
            }
        }.sortedWith(compareBy<ServerWithPing> { it.ping?.score ?: Int.MAX_VALUE }.thenBy { it.server.name })
        return Outcome(visible, byPing, byRegion)
    }

    /** ترتيب المرشحين للاتصال الفعلي (بعد قياس جديد) */
    fun rankForConnect(measured: List<ServerWithPing>, s: AppSettings): List<ServerWithPing> =
        measured
            .filter { policyAllows(it.server, s) && it.ping?.ok == true }
            .filter { !s.strictProximity || withinLimit(it, s) }
            .sortedBy { it.ping?.score ?: Int.MAX_VALUE }
}
