package com.nearplay.vpn.data

import com.nearplay.vpn.model.PingResult
import com.nearplay.vpn.model.Server
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs

/**
 * قياس البينج بزمن فتح اتصال TCP (لا يحتاج root بعكس ICMP).
 * بيقيس كذا مرة ويحسب: الوسيط + التذبذب (jitter) + نسبة الفقد.
 */
object PingTester {
    /** منافذ بديلة لو منفذ القياس الأساسي مقفول (سيرفرات WireGuard الجاهزة غالباً فاتحة 443 أو 80) */
    private val FALLBACK_PORTS = listOf(443, 80, 8443)
    private val workingPort = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** قياس مع تجربة منافذ بديلة مرة واحدة، والمنفذ اللي اشتغل بيتحفظ للقياسات الجاية */
    suspend fun measure(host: String, port: Int, samples: Int = 4, timeoutMs: Int = 1200): PingResult {
        val known = workingPort[host]
        val first = measureOn(host, known ?: port, samples, timeoutMs)
        if (first.ok || known != null) return first
        for (alt in FALLBACK_PORTS.filter { it != port }) {
            val r = measureOn(host, alt, samples, timeoutMs)
            if (r.ok) { workingPort[host] = alt; return r }
        }
        return first
    }

    private suspend fun measureOn(host: String, port: Int, samples: Int, timeoutMs: Int): PingResult =
        withContext(Dispatchers.IO) {
            val addr = try { InetAddress.getByName(host) } catch (_: Exception) { return@withContext PingResult.FAILED }
            val times = ArrayList<Int>(samples)
            repeat(samples) {
                try {
                    Socket().use { s ->
                        s.tcpNoDelay = true
                        val t0 = System.nanoTime()
                        s.connect(InetSocketAddress(addr, port), timeoutMs)
                        times += ((System.nanoTime() - t0) / 1_000_000).toInt()
                    }
                } catch (_: Exception) { /* حزمة مفقودة */ }
            }
            if (times.isEmpty()) return@withContext PingResult.FAILED
            val sorted = times.sorted()
            val median = sorted[sorted.size / 2]
            val jitter = if (times.size < 2) 0 else times.zipWithNext { a, b -> abs(a - b) }.average().toInt()
            val loss = (samples - times.size) * 100 / samples
            PingResult(median, jitter, loss)
        }

    /** قياس كل السيرفرات بالتوازي (8 في نفس الوقت) */
    suspend fun measureAll(servers: List<Server>, parallel: Int = 8): Map<String, PingResult> = coroutineScope {
        val sem = Semaphore(parallel)
        servers.map { s -> async { sem.withPermit { s.id to measure(s.host, s.pingPort) } } }
            .awaitAll().toMap()
    }
}
