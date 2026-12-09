package com.nearplay.vpn.data

import android.content.Context
import android.content.pm.PackageManager
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** فاضي افتراضياً: المستخدم يحط رابط ملف servers.json بتاعه من شاشة الإعدادات، أو يضيف سيرفرات يدوياً */
const val DEFAULT_SERVERS_URL = ""

data class AppSettings(
    val serverUrl: String = DEFAULT_SERVERS_URL,
    // ---- اختيار السيرفر ----
    val autoSelect: Boolean = true,
    val selectedServerId: String? = null,
    val protocolFilter: Protocol? = null,          // null = الكل
    val preferredCountry: String? = null,          // دولة مختارة (NL, PL ...) — null = أقرب سيرفر في أي دولة
    // ---- نظام القرب ----
    val maxPingMs: Int = 100,                      // حد البينج (80 / 100 / ...)
    val allowedRegions: Set<String> = emptySet(),  // فاضي = كل المناطق
    val blockedCountries: Set<String> = emptySet(),// دول محجوبة بالكامل (PL, US ...)
    val strictProximity: Boolean = true,           // وضع "القريب فقط"
    val matchLock: Boolean = true,                 // قفل السيرفر أثناء اللعب: ممنوع أي تبديل تلقائي
    // ---- التطبيقات ----
    val gameMode: Boolean = false,                 // الـ VPN للألعاب المختارة بس
    val gameApps: Set<String> = emptySet(),
    val excludedApps: Set<String> = emptySet(),    // Split Tunneling
    // ---- فلتر اتصالات اللعبة (Xray) ----
    val gameGeoFilter: Boolean = false,
    val gameGeoCountries: Set<String> = setOf("eg", "sa", "ae"),
    // ---- الاتصال ----
    val autoReconnect: Boolean = true,
    val lastServerId: String? = null,           // id بس — الإعدادات نفسها مشفّرة في ServerRepository
) {
    val allowedRegionSet: Set<Region> get() = allowedRegions.mapNotNull { Region.parse(it) }.toSet()

    /** يشيل التطبيقات اللي اتمسحت من الجهاز عشان Builder ما يرميش خطأ */
    fun sanitized(ctx: Context): AppSettings {
        val pm = ctx.packageManager
        fun installed(p: String) = try { pm.getPackageInfo(p, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
        return copy(gameApps = gameApps.filter(::installed).toSet(), excludedApps = excludedApps.filter(::installed).toSet())
    }
}

class SettingsStore private constructor(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("nearplay", Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(load())
    val flow: StateFlow<AppSettings> = _flow.asStateFlow()
    val current: AppSettings get() = _flow.value

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val n = transform(_flow.value)
        save(n)
        _flow.value = n
    }

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            serverUrl = prefs.getString("serverUrl", d.serverUrl) ?: d.serverUrl,
            autoSelect = prefs.getBoolean("autoSelect", d.autoSelect),
            selectedServerId = prefs.getString("selectedServerId", null),
            protocolFilter = prefs.getString("protocolFilter", null)?.let { runCatching { Protocol.valueOf(it) }.getOrNull() },
            preferredCountry = prefs.getString("preferredCountry", null),
            maxPingMs = prefs.getInt("maxPingMs", d.maxPingMs),
            allowedRegions = (prefs.getStringSet("allowedRegions", null) ?: d.allowedRegions).toSet(),
            blockedCountries = (prefs.getStringSet("blockedCountries", null) ?: d.blockedCountries).toSet(),
            strictProximity = prefs.getBoolean("strictProximity", d.strictProximity),
            matchLock = prefs.getBoolean("matchLock", d.matchLock),
            gameMode = prefs.getBoolean("gameMode", d.gameMode),
            gameApps = (prefs.getStringSet("gameApps", null) ?: d.gameApps).toSet(),
            excludedApps = (prefs.getStringSet("excludedApps", null) ?: d.excludedApps).toSet(),
            gameGeoFilter = prefs.getBoolean("gameGeoFilter", d.gameGeoFilter),
            gameGeoCountries = (prefs.getStringSet("gameGeoCountries", null) ?: d.gameGeoCountries).toSet(),
            autoReconnect = prefs.getBoolean("autoReconnect", d.autoReconnect),
            lastServerId = prefs.getString("lastServerId", null),
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putString("serverUrl", s.serverUrl)
            .putBoolean("autoSelect", s.autoSelect)
            .putString("selectedServerId", s.selectedServerId)
            .putString("protocolFilter", s.protocolFilter?.name)
            .putString("preferredCountry", s.preferredCountry)
            .putInt("maxPingMs", s.maxPingMs)
            .putStringSet("allowedRegions", HashSet(s.allowedRegions))
            .putStringSet("blockedCountries", HashSet(s.blockedCountries))
            .putBoolean("strictProximity", s.strictProximity)
            .putBoolean("matchLock", s.matchLock)
            .putBoolean("gameMode", s.gameMode)
            .putStringSet("gameApps", HashSet(s.gameApps))
            .putStringSet("excludedApps", HashSet(s.excludedApps))
            .putBoolean("gameGeoFilter", s.gameGeoFilter)
            .putStringSet("gameGeoCountries", HashSet(s.gameGeoCountries))
            .putBoolean("autoReconnect", s.autoReconnect)
            .putString("lastServerId", s.lastServerId)
            .remove("lastServerJson")      // ترحيل: مسح الإعدادات القديمة اللي كانت متخزنة نص عادي
            .remove("lastGameDomains")
            .apply()
    }

    companion object {
        @Volatile private var inst: SettingsStore? = null
        fun get(ctx: Context): SettingsStore =
            inst ?: synchronized(this) { inst ?: SettingsStore(ctx).also { inst = it } }
    }
}
