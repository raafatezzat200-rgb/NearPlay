package com.nearplay.vpn.vpn

import android.content.Context
import com.nearplay.vpn.core.AppLog
import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.data.ServerRepository
import com.nearplay.vpn.model.Server
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Statistics
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException

/**
 * WireGuard عن طريق المكتبة الرسمية com.wireguard.android:tunnel (GoBackend).
 *
 * مهم: WireGuard بروتوكول UDP من غير "اتصال"، فتشغيل النفق مش معناه إن السيرفر رد.
 * عشان كده بعد التشغيل بنستنى أول رد حقيقي من السيرفر (Handshake). لو ما جاش:
 *  - لسيرفر WARP المجاني: بنجرّب عناوين ومنافذ تانية لنفس الخدمة (بعض الشبكات بتقفل منافذ معينة)،
 *    وأول واحد يشتغل بيتحفظ عشان المرة الجاية تبقى أسرع.
 *  - لأي سيرفر تاني: بنقفل النفق ونرجّع خطأ واضح بدل ما نقول "متصل" والنت واقف.
 */
object WireGuardManager {
    private const val TAG = "wg"
    private const val HANDSHAKE_TIMEOUT_MS = 6_000L

    /** عناوين ومنافذ بديلة لـ WARP (نفس الخدمة على IPs/منافذ مختلفة) */
    private val WARP_ENDPOINTS = listOf(
        "162.159.192.1:2408",
        "162.159.193.10:2408",
        "162.159.192.1:500",
        "162.159.192.1:4500",
        "188.114.98.1:1701",
        "162.159.195.1:854",
        "188.114.97.1:908",
    )

    private var backend: GoBackend? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = "top10"
        override fun onStateChange(newState: Tunnel.State) {
            if (newState == Tunnel.State.DOWN) VpnController.onWireGuardDown()
        }
    }

    private fun backend(ctx: Context): GoBackend =
        backend ?: GoBackend(ctx.applicationContext).also { backend = it }

    suspend fun up(ctx: Context, server: Server, s: AppSettings) = withContext(Dispatchers.IO) {
        val raw = server.wgConfig ?: throw IllegalArgumentException("السيرفر ده مفيهوش إعدادات WireGuard")
        val base = WgConfigRules.ensureKeepalive(
            WgConfigRules.apply(raw, s.gameMode, s.gameApps, s.excludedApps, ctx.packageName)
        )
        val original = WgConfigRules.endpoint(base)
        val isWarp = server.id.startsWith("warp-")
        val candidates = (listOfNotNull(original) + if (isWarp) WARP_ENDPOINTS else emptyList()).distinct()

        for ((i, endpoint) in candidates.withIndex()) {
            val text = WgConfigRules.withEndpoint(base, endpoint)
            val config = Config.parse(ByteArrayInputStream(text.toByteArray()))
            backend(ctx).setState(tunnel, Tunnel.State.UP, config)
            if (waitForHandshake(ctx)) {
                AppLog.i(TAG, "handshake ok (candidate ${i + 1}/${candidates.size})")
                if (isWarp && endpoint != original) rememberEndpoint(ctx, server, endpoint)
                return@withContext
            }
            AppLog.w(TAG, "no handshake (candidate ${i + 1}/${candidates.size})")
        }
        runCatching { backend(ctx).setState(tunnel, Tunnel.State.DOWN, null) }
        throw IOException(
            if (isWarp) "السيرفر المجاني مش بيرد على شبكتك (جربنا ${candidates.size} منافذ). ممكن شبكتك حاجبة WARP — جرّب واي فاي تاني أو داتا الموبايل، أو ضيف سيرفر تاني."
            else "السيرفر مش بيرد. اتأكد إن السيرفر شغال وإن إعداداته صح."
        )
    }

    suspend fun down(ctx: Context) = withContext(Dispatchers.IO) {
        runCatching { backend(ctx).setState(tunnel, Tunnel.State.DOWN, null) }
        Unit
    }

    /** عدّادات النفق (استقبال/إرسال) لمراقبة إن السيرفر لسه بيرد أثناء الاتصال */
    fun counters(ctx: Context): Pair<Long, Long>? = runCatching {
        val st = backend(ctx).getStatistics(tunnel)
        st.totalRx() to st.totalTx()
    }.getOrNull()

    private suspend fun waitForHandshake(ctx: Context): Boolean {
        val deadline = System.currentTimeMillis() + HANDSHAKE_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            val st = runCatching { backend(ctx).getStatistics(tunnel) }.getOrNull()
            if (st != null && handshakeDone(st)) return true
            delay(300)
        }
        return false
    }

    /** أي بايتات راجعة من السيرفر = في handshake ناجح. وكمان بنقرا وقت آخر handshake لو المكتبة بتوفره */
    private fun handshakeDone(st: Statistics): Boolean {
        if (st.totalRx() > 0) return true
        return runCatching {
            st.peers().any { key ->
                val ps = st.peer(key) ?: return@any false
                val m = ps.javaClass.methods.firstOrNull { it.name == "latestHandshakeEpochMillis" && it.parameterTypes.isEmpty() }
                ((m?.invoke(ps) as? Long) ?: 0L) > 0L
            }
        }.getOrDefault(false)
    }

    private fun rememberEndpoint(ctx: Context, server: Server, endpoint: String) {
        val conf = server.wgConfig ?: return
        runCatching {
            ServerRepository(ctx).addManual(server.copy(wgConfig = WgConfigRules.withEndpoint(conf, endpoint)))
        }.onFailure { AppLog.w(TAG, "could not save working endpoint", it) }
    }
}
