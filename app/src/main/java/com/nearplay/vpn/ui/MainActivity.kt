package com.nearplay.vpn.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import com.nearplay.vpn.model.VpnState

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    /** نافذة النظام "طلب إذن الاتصال بالـ VPN" — لازم مرة واحدة قبل أول اتصال */
    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) vm.connect()
        else vm.message.value = "لازم توافق على إذن الـ VPN عشان التطبيق يشتغل."
    }

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            NearPlayTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MainScreen(vm, onToggleConnection = ::onToggleConnection)
                }
            }
        }
    }

    private fun onToggleConnection() {
        when (vm.vpnState.value) {
            is VpnState.Connected, is VpnState.Connecting, is VpnState.Reconnecting, VpnState.Measuring -> vm.disconnect()
            else -> {
                val intent = VpnService.prepare(this)
                if (intent != null) vpnPermission.launch(intent) else vm.connect()
            }
        }
    }
}
