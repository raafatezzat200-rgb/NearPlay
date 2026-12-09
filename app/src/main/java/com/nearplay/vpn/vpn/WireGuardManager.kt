package com.nearplay.vpn.vpn

import android.content.Context
import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.model.Server
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/**
 * WireGuard عن طريق المكتبة الرسمية com.wireguard.android:tunnel (GoBackend).
 * المكتبة فيها VpnService خاص بيها، وبتتعامل مع تغيّر الشبكة (roaming) تلقائياً.
 * Split Tunneling بيتعمل بإضافة IncludedApplications / ExcludedApplications لإعدادات [Interface].
 */
object WireGuardManager {
    private var backend: GoBackend? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = "nearplay"
        override fun onStateChange(newState: Tunnel.State) {
            if (newState == Tunnel.State.DOWN) VpnController.onWireGuardDown()
        }
    }

    private fun backend(ctx: Context): GoBackend =
        backend ?: GoBackend(ctx.applicationContext).also { backend = it }

    suspend fun up(ctx: Context, server: Server, s: AppSettings) = withContext(Dispatchers.IO) {
        val raw = server.wgConfig ?: throw IllegalArgumentException("السيرفر ده مفيهوش إعدادات WireGuard")
        val text = withAppRules(raw, s, ctx.packageName)
        val config = Config.parse(ByteArrayInputStream(text.toByteArray()))
        backend(ctx).setState(tunnel, Tunnel.State.UP, config)
    }

    suspend fun down(ctx: Context) = withContext(Dispatchers.IO) {
        runCatching { backend(ctx).setState(tunnel, Tunnel.State.DOWN, null) }
        Unit
    }

    private fun withAppRules(conf: String, s: AppSettings, self: String): String {
        val rule = if (s.gameMode && s.gameApps.isNotEmpty()) {
            "IncludedApplications = " + s.gameApps.joinToString(", ")
        } else {
            // تطبيقنا مستثنى دايماً عشان قياس البينج يطلع على الشبكة الحقيقية
            "ExcludedApplications = " + (s.excludedApps + self).joinToString(", ")
        }
        val out = StringBuilder()
        conf.lines()
            .filterNot {
                val t = it.trim()
                t.startsWith("IncludedApplications", true) || t.startsWith("ExcludedApplications", true)
            }
            .forEach { line ->
                out.append(line).append('\n')
                if (line.trim().equals("[Interface]", ignoreCase = true)) out.append(rule).append('\n')
            }
        return out.toString()
    }
}
