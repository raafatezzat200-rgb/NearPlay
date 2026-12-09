package com.nearplay.vpn.vpn

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nearplay.vpn.R
import com.nearplay.vpn.model.LiveStats
import com.nearplay.vpn.model.VpnState
import com.nearplay.vpn.ui.MainActivity

/** الإشعار الثابت: حالة الاتصال + البينج + الثبات، وزرار قطع */
object NotificationHelper {
    const val CHANNEL_ID = "vpn_status"
    const val NOTIF_ID = 1001

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "حالة الاتصال", NotificationManager.IMPORTANCE_LOW).apply {
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    fun build(ctx: Context, state: VpnState, stats: LiveStats): Notification {
        ensureChannel(ctx)
        val (title, server) = when (state) {
            is VpnState.Connected -> "متصل" to state.server
            is VpnState.Connecting -> "جاري الاتصال…" to state.server
            is VpnState.Reconnecting -> "إعادة الاتصال…" to state.server
            VpnState.Measuring -> "قياس البينج…" to null
            else -> "NearPlay" to null
        }
        val body = buildString {
            server?.let { append(it.name) }
            stats.pingMs?.let { append(" • ${it}ms") }
            if (stats.lossPct != null && state is VpnState.Connected) append(" • ${stats.stability.label}")
        }.ifBlank { "—" }

        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, StopReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, "قطع الاتصال", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** تحديث الإشعار الموجود (بس وإحنا متصلين، عشان ما نعملش إشعار تاني بعد القطع) */
    fun refresh(ctx: Context, state: VpnState, stats: LiveStats) {
        val active = state is VpnState.Connected || state is VpnState.Connecting || state is VpnState.Reconnecting
        if (!active) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID, build(ctx, state, stats))
    }
}
