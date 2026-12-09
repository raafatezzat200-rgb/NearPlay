package com.nearplay.vpn.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nearplay.vpn.core.CrashReporter
import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.data.PingTester
import com.nearplay.vpn.data.ProximityFilter
import com.nearplay.vpn.data.ServerImporter
import com.nearplay.vpn.data.ServerRepository
import com.nearplay.vpn.data.SettingsStore
import com.nearplay.vpn.data.WarpProvisioner
import com.nearplay.vpn.model.Region
import com.nearplay.vpn.model.ServerWithPing
import com.nearplay.vpn.vpn.VpnController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppEntry(val label: String, val pkg: String)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore.get(app)
    private val repo = ServerRepository(app)

    val settings: StateFlow<AppSettings> = store.flow
    val vpnState = VpnController.state
    val stats = VpnController.stats
    val alert = VpnController.alert

    private val allServers = MutableStateFlow<List<ServerWithPing>>(emptyList())
    /** كل السيرفرات بالبينج (من غير فلترة) — لعدّ السيرفرات في كل دولة */
    val allServersState: StateFlow<List<ServerWithPing>> = allServers.asStateFlow()
    private var gameDomains: List<String> = emptyList()

    val loading = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    /** القائمة المعروضة بعد الفلترة والترتيب */
    val outcome: StateFlow<ProximityFilter.Outcome> = combine(allServers, store.flow) { list, s ->
        ProximityFilter.apply(list, s)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProximityFilter.Outcome(emptyList(), 0, 0))

    val totalServers: StateFlow<Int> = allServers.map { it.size }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init { refresh() }

    fun refresh() = viewModelScope.launch {
        if (loading.value) return@launch
        loading.value = true
        try {
            val res = repo.loadAll(store.current.serverUrl)
            res.remoteError?.let { message.value = it }
            gameDomains = res.list.gameDomains
            allServers.value = res.list.servers.map { ServerWithPing(it, null) }
            val pings = PingTester.measureAll(res.list.servers)
            allServers.value = res.list.servers.map { ServerWithPing(it, pings[it.id]) }
            if (res.list.servers.isEmpty()) {
                message.value = "مفيش سيرفرات لسه. ضيف سيرفر يدوي أو حط رابط قائمة JSON من الإعدادات."
            }
        } catch (e: Exception) {
            message.value = "خطأ في تحميل السيرفرات: ${e.message}"
        } finally {
            loading.value = false
        }
    }

    fun connect() = VpnController.connect(allServers.value, store.current, gameDomains)
    fun disconnect() = VpnController.disconnect()
    fun clearAlert() = VpnController.clearAlert()

    fun update(transform: (AppSettings) -> AppSettings) = store.update(transform)

    fun selectServer(id: String) = update { it.copy(selectedServerId = id, autoSelect = false) }

    /** التحقق والتشفير والحفظ بيحصلوا في الخلفية؛ onDone بيرجع على الواجهة */
    fun addManualServer(input: String, cc: String, countryName: String, city: String, region: Region?, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = try {
                val server = ServerImporter.parse(input, cc, countryName, city, region)
                withContext(Dispatchers.IO) { repo.addManual(server) }
                true
            } catch (e: Exception) {
                message.value = e.message ?: "تعذّر إضافة السيرفر"
                false
            }
            if (ok) refresh()
            onDone(ok)
        }
    }

    /** سيرفر WARP مجاني بضغطة واحدة */
    val creatingWarp = MutableStateFlow(false)

    fun addFreeWarpServer() = viewModelScope.launch {
        if (creatingWarp.value) return@launch
        creatingWarp.value = true
        try {
            val server = WarpProvisioner.create()
            withContext(Dispatchers.IO) { repo.addManual(server) }
            message.value = "تم إنشاء سيرفر مجاني ✅ دوس اتصال."
            refresh()
        } catch (e: Exception) {
            message.value = e.message ?: "تعذّر إنشاء السيرفر المجاني"
        } finally {
            creatingWarp.value = false
        }
    }

    /** الدولة المختارة مفيهاش سيرفرات: نرجع لـ "تلقائي" وننشئ WARP لو مش موجود */
    fun useFreeServerInstead() {
        VpnController.clearAlert()
        update { it.copy(preferredCountry = null) }
        if (allServers.value.none { it.server.id.startsWith("warp-") }) addFreeWarpServer()
        else message.value = "رجعنا للاختيار التلقائي ✅ دوس اتصال."
    }

    fun removeManualServer(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.removeManual(id) }
            refresh()
        }
    }

    // ---- تقرير آخر عطل (محلي) ----
    val crashReport = MutableStateFlow<String?>(null)

    fun loadCrashReport() = viewModelScope.launch {
        crashReport.value = withContext(Dispatchers.IO) { CrashReporter.lastReport(getApplication()) }
    }

    fun clearCrashReport() = viewModelScope.launch {
        withContext(Dispatchers.IO) { CrashReporter.clear(getApplication()) }
        crashReport.value = null
    }

    suspend fun installedApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }
}
