package com.nearplay.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** زرار "قطع الاتصال" في الإشعار */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        VpnController.disconnect()
    }
}
