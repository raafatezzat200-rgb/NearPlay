package com.nearplay.vpn

import android.app.Application
import com.nearplay.vpn.core.AppLog
import com.nearplay.vpn.core.CrashReporter
import com.nearplay.vpn.vpn.NotificationHelper
import com.nearplay.vpn.vpn.VpnController
import libv2ray.Libv2ray
import java.io.File
import kotlin.concurrent.thread

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        VpnController.init(this)
        NotificationHelper.ensureChannel(this)
        // مسار ملفات Xray — خفيف (تسجيل مسار بس)، لازم قبل أي تشغيل للمحرك
        runCatching { Libv2ray.initCoreEnv(filesDir.absolutePath, "") }
            .onFailure { AppLog.e("app", "Xray init failed", it) }
        // نسخ geoip.dat (عدة ميجا) في الخلفية عشان فتح التطبيق يفضل سريع
        thread(name = "geo-assets", isDaemon = true) { copyGeoAssets() }
    }

    private fun copyGeoAssets() {
        val existing = runCatching { assets.list("")?.toSet() }.getOrNull() ?: return
        listOf("geoip.dat").filter { it in existing }.forEach { name ->
            val out = File(filesDir, name)
            if (out.exists()) return@forEach
            val tmp = File(filesDir, "$name.tmp")
            runCatching {
                assets.open(name).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (!tmp.renameTo(out)) tmp.delete()
            }.onFailure { AppLog.w("app", "geo asset copy failed", it); tmp.delete() }
        }
    }
}
