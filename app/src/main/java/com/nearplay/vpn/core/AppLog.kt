package com.nearplay.vpn.core

import android.util.Log

/**
 * Logging منظم: tag ثابت لكل طبقة بالشكل "Top10/<layer>".
 * قاعدة: ممنوع تمرير مفاتيح أو توكنات أو إعدادات WireGuard/Xray لأي دالة هنا.
 */
object AppLog {
    private const val PREFIX = "Top10/"

    fun d(layer: String, msg: String) { Log.d(PREFIX + layer, msg) }
    fun i(layer: String, msg: String) { Log.i(PREFIX + layer, msg) }
    fun w(layer: String, msg: String, t: Throwable? = null) { Log.w(PREFIX + layer, msg, t) }
    fun e(layer: String, msg: String, t: Throwable? = null) { Log.e(PREFIX + layer, msg, t) }
}
