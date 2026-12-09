package com.nearplay.vpn.vpn

import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.nearplay.vpn.core.AppLog
import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.data.ServerRepository
import com.nearplay.vpn.data.SettingsStore
import com.nearplay.vpn.model.LiveStats
import com.nearplay.vpn.model.Server
import com.nearplay.vpn.model.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * خدمة الـ VPN لمحرك Xray:
 *  1) VpnService.Builder بيعمل واجهة tun وبيحدد مين يعدي فيها (Split Tunneling / وضع الألعاب).
 *  2) الـ fd بتاع الواجهة بيتبعت لـ Xray (CoreController.startLoop) وهو بيقرأ ويكتب الحزم.
 *  3) التطبيق نفسه مستثنى من النفق، فاتصالات Xray للسيرفر بتطلع مباشرة (مفيش loop).
 *  4) عند انقطاع الشبكة: واجهة tun بتفضل قائمة (الحركة بتقف بدل ما تتسرب) ونعيد تشغيل المحرك بس.
 */
class XrayVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.nearplay.vpn.CONNECT"
        const val ACTION_RECONNECT = "com.nearplay.vpn.RECONNECT"
        const val ACTION_STOP = "com.nearplay.vpn.STOP"
        const val EXTRA_SERVER = "server"
        const val EXTRA_GAME_DOMAINS = "game_domains"
        private const val TAG = "xray"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var tun: ParcelFileDescriptor? = null
    private var core: CoreController? = null
    private var configJson: String? = null
    private var server: Server? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var networkLost = false
    @Volatile private var stopped = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                scope.launch { lock.withLock { stopVpn(reportDisconnected = true) } }
                return START_NOT_STICKY
            }
            ACTION_RECONNECT -> {
                scope.launch { restartCore() }
                return START_STICKY
            }
            ACTION_CONNECT -> {
                val srv = Server.fromJson(JSONObject(intent.getStringExtra(EXTRA_SERVER) ?: return START_NOT_STICKY))
                val domains = intent.getStringArrayExtra(EXTRA_GAME_DOMAINS)?.toList() ?: emptyList()
                goForeground(VpnState.Connecting(srv))
                scope.launch { lock.withLock { connect(srv, domains) } }
            }
            null -> {
                // النظام أعاد تشغيل الخدمة (مثلاً Always-on VPN): نرجع لآخر سيرفر
                val repo = ServerRepository(this)
                val srv = SettingsStore.get(this).current.lastServerId?.let { repo.findById(it) }
                if (srv == null) { stopSelf(); return START_NOT_STICKY }
                VpnController.adoptSystemStart(srv)
                goForeground(VpnState.Connecting(srv))
                scope.launch { lock.withLock { connect(srv, repo.cachedGameDomains()) } }
            }
        }
        return START_STICKY
    }

    private fun goForeground(state: VpnState) {
        val n = NotificationHelper.build(this, state, LiveStats())
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NotificationHelper.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NotificationHelper.NOTIF_ID, n)
        }
    }

    private fun connect(srv: Server, gameDomains: List<String>) {
        stopped = false
        VpnController.update(VpnState.Connecting(srv))
        try {
            stopCore()
            closeTun()
            val settings = SettingsStore.get(this).current.sanitized(this)
            val geoIp = File(filesDir, "geoip.dat").exists()
            configJson = XrayConfigBuilder.build(srv, settings, gameDomains, geoIp)
            tun = buildTun(settings) ?: throw IllegalStateException("إذن الـ VPN مش ممنوح أو اتسحب")
            startCore()
            server = srv
            registerNetworkWatcher()
            VpnController.update(VpnState.Connected(srv))
        } catch (e: Throwable) {
            AppLog.e(TAG, "connect failed: ${e.javaClass.simpleName}", e)
            stopVpn(reportDisconnected = false)
            VpnController.update(VpnState.Error(e.message ?: "فشل الاتصال"))
        }
    }

    private fun buildTun(s: AppSettings): ParcelFileDescriptor? {
        val b = Builder()
            .setSession("Top10")
            .setMtu(1500)
            .addAddress("10.111.0.2", 30)
            .addRoute("0.0.0.0", 0)
            // IPv6 بيتوجه للنفق برضه عشان ما يحصلش تسريب من خلاله
            .addAddress("fd66:6e70::2", 126)
            .addRoute("::", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("8.8.8.8")
        if (Build.VERSION.SDK_INT >= 29) b.setMetered(false)

        var allowedCount = 0
        if (s.gameMode && s.gameApps.isNotEmpty()) {
            // وضع الألعاب: الألعاب المختارة بس اللي بتعدي في النفق
            s.gameApps.forEach { pkg -> if (runCatching { b.addAllowedApplication(pkg) }.isSuccess) allowedCount++ }
        }
        if (allowedCount == 0) {
            // الوضع العادي: كل التطبيقات ما عدا تطبيقنا والتطبيقات المستثناة (Split Tunneling)
            b.addDisallowedApplication(packageName)
            s.excludedApps.forEach { pkg -> runCatching { b.addDisallowedApplication(pkg) } }
        }
        return b.establish()
    }

    private fun startCore() {
        val cfg = configJson ?: throw IllegalStateException("إعدادات Xray مش جاهزة")
        val fd = tun?.fd ?: throw IllegalStateException("واجهة الـ VPN مش جاهزة")
        val controller = Libv2ray.newCoreController(object : CoreCallbackHandler {
            override fun startup(): Long = 0
            override fun shutdown(): Long = 0
            override fun onEmitStatus(code: Long, msg: String?): Long {
                AppLog.d(TAG, "core status $code")
                return 0
            }
        })
        core = controller
        val loopError = AtomicReference<Throwable?>(null)
        thread(name = "xray-loop", isDaemon = true) {
            try {
                controller.startLoop(cfg, fd)
            } catch (e: Throwable) {
                loopError.set(e)
                AppLog.e(TAG, "core loop error", e)
            }
        }
        val deadline = System.currentTimeMillis() + 8000
        while (!controller.getIsRunning() && loopError.get() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(100)
        }
        if (!controller.getIsRunning()) {
            throw IllegalStateException("محرك Xray ما اشتغلش: ${loopError.get()?.message ?: "انتهت المهلة"}")
        }
    }

    /** إعادة تشغيل المحرك على نفس السيرفر ونفس واجهة tun (قفل الماتش: مفيش تبديل سيرفر) */
    private suspend fun restartCore() = lock.withLock {
        val srv = server ?: return@withLock
        if (stopped) return@withLock
        VpnController.update(VpnState.Reconnecting(srv))
        try {
            stopCore()
            startCore()
            VpnController.update(VpnState.Connected(srv))
        } catch (e: Throwable) {
            AppLog.w(TAG, "core restart failed, rebuilding tunnel", e)
            connect(srv, ServerRepository(this).cachedGameDomains())
        }
    }

    private fun registerNetworkWatcher() {
        if (netCallback != null) return
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                setUnderlyingNetworks(arrayOf(network))
                if (networkLost) {
                    networkLost = false
                    if (SettingsStore.get(this@XrayVpnService).current.autoReconnect) {
                        scope.launch { restartCore() }
                    }
                }
            }

            override fun onLost(network: Network) {
                networkLost = true
                server?.let { VpnController.update(VpnState.Reconnecting(it)) }
            }
        }
        // تطبيقنا مستثنى من النفق، فالشبكة الافتراضية هنا هي الشبكة الحقيقية (واي فاي/داتا)
        cm.registerDefaultNetworkCallback(cb)
        netCallback = cb
    }

    private fun stopCore() {
        core?.let { runCatching { it.stopLoop() } }
        core = null
    }

    private fun closeTun() {
        runCatching { tun?.close() }
        tun = null
    }

    private fun stopVpn(reportDisconnected: Boolean) {
        stopped = true
        netCallback?.let { cb ->
            runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) }
        }
        netCallback = null
        stopCore()
        closeTun()
        server = null
        if (reportDisconnected) VpnController.update(VpnState.Disconnected)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // المستخدم شغّل VPN تاني أو سحب الإذن
        scope.launch { lock.withLock { stopVpn(reportDisconnected = true) } }
    }

    override fun onDestroy() {
        if (!stopped) {
            stopCore()
            closeTun()
            VpnController.update(VpnState.Disconnected)
        }
        scope.cancel()
        super.onDestroy()
    }
}
