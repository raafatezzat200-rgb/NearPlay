package com.nearplay.vpn.vpn

import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.nearplay.vpn.core.AppLog
import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.data.PingTester
import com.nearplay.vpn.data.ProximityFilter
import com.nearplay.vpn.data.SettingsStore
import com.nearplay.vpn.model.Countries
import com.nearplay.vpn.model.LiveStats
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Server
import com.nearplay.vpn.model.ServerWithPing
import com.nearplay.vpn.model.Stability
import com.nearplay.vpn.model.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * المتحكم المركزي في الاتصال (مستقل عن الشاشات):
 *  - الاتصال الذكي: قياس جديد قبل الاتصال ← ترتيب القريب ← تجربة أقرب 3 بالترتيب.
 *  - وضع "القريب فقط": ممنوع أي سيرفر فوق حد البينج، حتى كاحتياطي.
 *  - قفل الماتش: بعد الاتصال ممنوع أي تبديل تلقائي؛ الانقطاع = إعادة اتصال بنفس السيرفر بس.
 *  - مراقبة كل ثانيتين: بينج + تذبذب + فقد + سرعة تحميل/رفع، وتحديث الإشعار.
 */
object VpnController {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val connectLock = Mutex()

    private val _state = MutableStateFlow<VpnState>(VpnState.Disconnected)
    val state: StateFlow<VpnState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(LiveStats())
    val stats: StateFlow<LiveStats> = _stats.asStateFlow()

    /** رسائل تنبيه للمستخدم (السيرفرات القريبة مضغوطة، قفل الماتش، ...) */
    private val _alert = MutableStateFlow<String?>(null)
    val alert: StateFlow<String?> = _alert.asStateFlow()

    @Volatile private var active: Server? = null
    @Volatile private var candidates: List<Server> = emptyList()
    private var gameDomains: List<String> = emptyList()
    private var monitorJob: Job? = null
    @Volatile private var recovering = false

    private const val TAG = "vpn"
    private const val MAX_ATTEMPTS = 3
    private const val DEAD_AFTER_FAILS = 5          // 5 قياسات فاشلة متتالية (~10 ثواني)

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun clearAlert() { _alert.value = null }

    internal fun update(s: VpnState) {
        _state.value = s
        when (s) {
            is VpnState.Connected -> startMonitor()
            is VpnState.Disconnected, is VpnState.Error -> { stopMonitor(); _stats.value = LiveStats() }
            else -> Unit
        }
        NotificationHelper.refresh(app, s, _stats.value)
    }

    /** الخدمة اتشغلت من النظام (Always-on) من غير ما المستخدم يدوس اتصال */
    internal fun adoptSystemStart(server: Server) {
        active = server
        candidates = listOf(server)
    }

    internal fun onWireGuardDown() {
        val current = active ?: return
        if (current.protocol == Protocol.WIREGUARD && _state.value is VpnState.Connected) {
            update(VpnState.Reconnecting(current))
        }
    }

    // ------------------------------------------------------------------ الاتصال

    fun connect(all: List<ServerWithPing>, settings: AppSettings, domains: List<String>) {
        scope.launch { connectLock.withLock { smartConnect(all.map { it.server }, settings.sanitized(app), domains) } }
    }

    fun disconnect() {
        scope.launch {
            connectLock.withLock {
                stopActive()
                active = null
                candidates = emptyList()
                update(VpnState.Disconnected)
            }
        }
    }

    private suspend fun smartConnect(all: List<Server>, s: AppSettings, domains: List<String>) {
        gameDomains = domains
        _alert.value = null
        if (active != null) stopActive()

        val pool = all.filter { ProximityFilter.policyAllows(it, s) }
        if (pool.isEmpty()) {
            val country = Countries.find(s.preferredCountry)
            return fail(
                if (country != null) "مفيش سيرفرات في ${country.nameAr} لسه. ضيف سيرفر في الدولة دي من شاشة السيرفرات (+) أو اختار دولة تانية."
                else "مفيش سيرفرات مسموحة حسب فلتر المناطق/الدول/البروتوكول. راجع الفلاتر أو ضيف سيرفرات."
            )
        }

        // 1) قياس حقيقي جديد قبل الاتصال
        update(VpnState.Measuring)
        val pings = PingTester.measureAll(pool)
        val measured = pool.map { ServerWithPing(it, pings[it.id]) }

        // 2) ترتيب المرشحين (القريب فقط لو الوضع شغال)
        var ordered = ProximityFilter.rankForConnect(measured, s)

        // 3) لو المستخدم اختار سيرفر بنفسه
        if (!s.autoSelect && s.selectedServerId != null) {
            val chosen = measured.firstOrNull { it.server.id == s.selectedServerId }
                ?: return fail("السيرفر اللي اخترته مش موجود أو محجوب بفلتر المناطق.")
            if (s.strictProximity && !ProximityFilter.withinLimit(chosen, s)) {
                val p = chosen.ping
                val why = if (p == null || !p.ok) "مش بيستجيب" else "البينج ${p.medianMs}ms"
                return fail("السيرفر المختار ($why) أعلى من حد ${s.maxPingMs}ms. وضع \"القريب فقط\" مانع الاتصال بيه.")
            }
            ordered = listOf(chosen) + ordered.filter { it.server.id != chosen.server.id }
        }

        if (ordered.isEmpty()) {
            return fail(
                if (s.strictProximity) "مفيش سيرفر قريب تحت ${s.maxPingMs}ms دلوقتي. مش هنتحول لسيرفر بعيد. جرّب تاني بعد شوية أو ارفع الحد."
                else "مفيش سيرفر بيستجيب دلوقتي."
            )
        }

        candidates = ordered.map { it.server }
        val tries = ordered.take(MAX_ATTEMPTS)
        for ((i, cand) in tries.withIndex()) {
            if (tryConnect(cand.server, s)) {
                if (i > 0) _alert.value = "أول سيرفر ما ردّش، اتصلنا بالأقرب بعده: ${cand.server.name} (${cand.ping?.medianMs}ms)"
                return
            }
            stopActive()
        }
        fail(
            if (s.strictProximity) "السيرفرات القريبة مضغوطة أو مش متاحة (جربنا ${tries.size}). مش هنتحول لسيرفر بعيد."
            else "فشل الاتصال بأفضل ${tries.size} سيرفرات."
        )
    }

    private suspend fun tryConnect(server: Server, s: AppSettings): Boolean {
        active = server
        SettingsStore.get(app).update { it.copy(lastServerId = server.id) }
        AppLog.i(TAG, "connecting ${server.protocol} id=${server.id}")
        update(VpnState.Connecting(server))
        when (server.protocol) {
            Protocol.XRAY -> {
                val i = Intent(app, XrayVpnService::class.java)
                    .setAction(XrayVpnService.ACTION_CONNECT)
                    .putExtra(XrayVpnService.EXTRA_SERVER, server.toJson())
                    .putExtra(XrayVpnService.EXTRA_GAME_DOMAINS, gameDomains.toTypedArray())
                if (!startServiceSafely(i)) return false
            }
            Protocol.WIREGUARD -> {
                startServiceSafely(Intent(app, KeepAliveService::class.java))
                val ok = runCatching { WireGuardManager.up(app, server, s) }
                if (ok.isFailure) {
                    update(VpnState.Error(ok.exceptionOrNull()?.message ?: "فشل WireGuard"))
                    return false
                }
                update(VpnState.Connected(server))
            }
        }
        val result = withTimeoutOrNull(20_000) {
            state.first { it is VpnState.Connected || it is VpnState.Error }
        }
        return result is VpnState.Connected
    }

    private fun startServiceSafely(i: Intent): Boolean =
        runCatching { ContextCompat.startForegroundService(app, i) }.isSuccess ||
            runCatching { app.startService(i) }.isSuccess

    private suspend fun stopActive() {
        val a = active ?: return
        when (a.protocol) {
            Protocol.XRAY -> runCatching {
                app.startService(Intent(app, XrayVpnService::class.java).setAction(XrayVpnService.ACTION_STOP))
            }
            Protocol.WIREGUARD -> {
                WireGuardManager.down(app)
                app.stopService(Intent(app, KeepAliveService::class.java))
            }
        }
    }

    private fun fail(msg: String) {
        AppLog.w(TAG, "connect failed: $msg")
        active = null
        update(VpnState.Error(msg))
        _alert.value = msg
    }

    // ------------------------------------------------------------------ المراقبة

    private fun startMonitor() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch { monitorLoop() }
    }

    private fun stopMonitor() {
        monitorJob?.cancel()
        monitorJob = null
    }

    private suspend fun monitorLoop() {
        val uid = Process.myUid()
        var lastRx = TrafficStats.getUidRxBytes(uid)
        var lastTx = TrafficStats.getUidTxBytes(uid)
        var lastT = SystemClock.elapsedRealtime()
        val window = ArrayDeque<Int>()        // -1 = قياس فاشل
        var consecutiveFails = 0
        var lastWgRx = -1L
        var lastWgTx = -1L
        var stalledTicks = 0

        while (currentCoroutineContext().isActive) {
            delay(2000)
            val srv = active ?: break
            val st = _state.value
            if (st !is VpnState.Connected && st !is VpnState.Reconnecting) continue

            // قياس البينج للسيرفر الحالي (تطبيقنا خارج النفق، فده زمن الوصول الحقيقي للسيرفر)
            val p = PingTester.measure(srv.host, srv.pingPort, samples = 1, timeoutMs = 1500)
            window.addLast(if (p.ok) p.medianMs else -1)
            if (window.size > 15) window.removeFirst()
            val oks = window.filter { it >= 0 }
            val loss = (window.size - oks.size) * 100 / window.size
            val jitter = if (oks.size < 2) 0 else oks.zipWithNext { a, b -> abs(a - b) }.average().toInt()
            consecutiveFails = if (p.ok) 0 else consecutiveFails + 1

            // WireGuard: لو بنبعت بيانات ومفيش أي رد من السيرفر لمدة ~12 ثانية = النفق واقف
            if (srv.protocol == Protocol.WIREGUARD) {
                val c = WireGuardManager.counters(app)
                if (c != null) {
                    val (wgRx, wgTx) = c
                    val sending = lastWgTx >= 0 && wgTx > lastWgTx
                    val receiving = lastWgRx >= 0 && wgRx > lastWgRx
                    stalledTicks = if (sending && !receiving) stalledTicks + 1 else 0
                    lastWgRx = wgRx; lastWgTx = wgTx
                    if (stalledTicks >= 6) {
                        stalledTicks = 0
                        consecutiveFails = DEAD_AFTER_FAILS
                    }
                }
            }

            // سرعة التحميل/الرفع: كل حركة النفق المشفّرة بتعدي من عملية تطبيقنا
            val now = SystemClock.elapsedRealtime()
            val rx = TrafficStats.getUidRxBytes(uid)
            val tx = TrafficStats.getUidTxBytes(uid)
            val dt = ((now - lastT).coerceAtLeast(1)) / 1000.0
            val down = if (rx >= 0 && lastRx >= 0) ((rx - lastRx).coerceAtLeast(0) / dt).toLong() else 0
            val up = if (tx >= 0 && lastTx >= 0) ((tx - lastTx).coerceAtLeast(0) / dt).toLong() else 0
            lastRx = rx; lastTx = tx; lastT = now

            val stability = when {
                consecutiveFails >= 3 -> Stability.DOWN
                loss >= 10 -> Stability.LOSSY
                jitter >= 15 -> Stability.UNSTABLE
                else -> Stability.STABLE
            }
            _stats.value = LiveStats(down, up, if (p.ok) p.medianMs else oks.lastOrNull(), jitter, loss, stability)
            NotificationHelper.refresh(app, _state.value, _stats.value)

            if (p.ok && st is VpnState.Reconnecting && srv.protocol == Protocol.WIREGUARD) {
                update(VpnState.Connected(srv))
            }
            if (consecutiveFails >= DEAD_AFTER_FAILS && !recovering) {
                consecutiveFails = 0
                window.clear()
                // في coroutine منفصلة: لو حالة الخدمة اتغيرت ووقفت المراقبة، الاسترجاع ما يتلغيش
                recovering = true
                scope.launch {
                    try { handleDeadServer(srv) } finally { recovering = false }
                }
            }
        }
    }

    private suspend fun handleDeadServer(srv: Server) {
        val s = SettingsStore.get(app).current.sanitized(app)
        if (!s.autoReconnect && !s.matchLock) return

        if (s.matchLock || !s.autoReconnect) {
            // قفل الماتش: ممنوع التبديل، نعيد الاتصال بنفس السيرفر بس
            _alert.value = "السيرفر مش بيستجيب. بنعيد الاتصال بنفس السيرفر (قفل الماتش شغال)."
            reconnectSame(srv, s)
            return
        }

        // من غير قفل الماتش: ننتقل لأقرب بديل مسموح (لو "القريب فقط" شغال: تحت الحد بس)
        val others = candidates.filter { it.id != srv.id }
        val pings = PingTester.measureAll(others)
        val next = ProximityFilter.rankForConnect(others.map { ServerWithPing(it, pings[it.id]) }, s).firstOrNull()
        if (next == null) {
            _alert.value = "مفيش بديل قريب متاح؛ بنعيد المحاولة على نفس السيرفر."
            reconnectSame(srv, s)
            return
        }
        connectLock.withLock {
            // Xray→Xray: الخدمة نفسها بتقفل الاتصال القديم وتفتح الجديد (من غير ما تقف)
            if (srv.protocol == Protocol.WIREGUARD || next.server.protocol != srv.protocol) stopActive()
            if (tryConnect(next.server, s)) {
                _alert.value = "اتنقلنا لأقرب بديل: ${next.server.name} (${next.ping?.medianMs}ms)"
            } else {
                fail("فشل الانتقال للبديل القريب.")
            }
        }
    }

    private suspend fun reconnectSame(srv: Server, s: AppSettings) {
        update(VpnState.Reconnecting(srv))
        when (srv.protocol) {
            Protocol.XRAY -> runCatching {
                app.startService(Intent(app, XrayVpnService::class.java).setAction(XrayVpnService.ACTION_RECONNECT))
            }
            Protocol.WIREGUARD -> {
                WireGuardManager.down(app)
                val ok = runCatching { WireGuardManager.up(app, srv, s) }.isSuccess
                if (ok) update(VpnState.Connected(srv))
            }
        }
    }
}
