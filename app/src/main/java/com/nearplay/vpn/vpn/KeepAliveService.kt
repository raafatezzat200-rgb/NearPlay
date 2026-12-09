package com.nearplay.vpn.vpn

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * خدمة Foreground مصاحبة لـ WireGuard: بتعرض الإشعار الثابت (الحالة + البينج)
 * وبتخلي عملية التطبيق شغالة عشان مراقبة الاتصال ما تتوقفش في الخلفية.
 */
class KeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = NotificationHelper.build(this, VpnController.state.value, VpnController.stats.value)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NotificationHelper.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NotificationHelper.NOTIF_ID, n)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
