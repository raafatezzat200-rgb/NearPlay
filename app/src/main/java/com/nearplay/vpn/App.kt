package com.nearplay.vpn

import android.app.Application
import android.util.Log
import com.nearplay.vpn.vpn.NotificationHelper
import com.nearplay.vpn.vpn.VpnController
import libv2ray.Libv2ray
import java.io.File

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        VpnController.init(this)
        NotificationHelper.ensureChannel(this)
        copyGeoAssets()
        // مسار ملفات Xray (geoip.dat) — لازم قبل أي تشغيل للمحرك
        runCatching { Libv2ray.initCoreEnv(filesDir.absolutePath, "") }
            .onFailure { Log.e("App", "Xray init failed", it) }
    }

    /** لو geoip.dat موجود في assets (البناء السحابي بيحطه تلقائياً) ننسخه لمجلد التطبيق */
    private fun copyGeoAssets() {
        val existing = runCatching { assets.list("")?.toSet() }.getOrNull() ?: return
        listOf("geoip.dat").filter { it in existing }.forEach { name ->
            val out = File(filesDir, name)
            if (!out.exists()) {
                runCatching { assets.open(name).use { input -> out.outputStream().use { input.copyTo(it) } } }
            }
        }
    }
}
