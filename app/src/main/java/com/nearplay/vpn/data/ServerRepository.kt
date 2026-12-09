package com.nearplay.vpn.data

import android.content.Context
import com.nearplay.vpn.model.Server
import com.nearplay.vpn.model.ServerList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * مصدرين للسيرفرات، ومفيش أي سيرفرات وهمية مدمجة:
 *  1) سيرفرات يدوية: المستخدم يضيفها من داخل التطبيق، وتتحفظ في manual_servers.json.
 *  2) قائمة خارجية: ملف JSON على رابط تحدّثه وقت ما تحب من غير تحديث التطبيق.
 *     لو الرابط مش متاح، بنستخدم آخر نسخة ناجحة اتحفظت (cache).
 */
class ServerRepository(private val ctx: Context) {
    private val cache = File(ctx.filesDir, "servers_cache.json")
    private val manualFile = File(ctx.filesDir, "manual_servers.json")

    data class Result(val list: ServerList, val remoteError: String?)

    suspend fun loadAll(url: String): Result = withContext(Dispatchers.IO) {
        var error: String? = null
        val remote: ServerList = if (url.isBlank()) {
            ServerList(emptyList(), emptyList())
        } else {
            try {
                val text = download(url)
                val parsed = ServerList.parse(text)   // نتأكد إنه JSON سليم قبل الحفظ
                cache.writeText(text)
                parsed
            } catch (e: Exception) {
                error = "تعذّر تحديث القائمة الخارجية (${e.message}). تم استخدام آخر نسخة محفوظة."
                if (cache.exists()) ServerList.parse(cache.readText()) else ServerList(emptyList(), emptyList())
            }
        }
        val manual = loadManual()
        val manualIds = manual.map { it.id }.toSet()
        Result(
            ServerList(manual + remote.servers.filter { it.id !in manualIds }, remote.gameDomains),
            error,
        )
    }

    fun loadManual(): List<Server> {
        if (!manualFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(manualFile.readText())
            (0 until arr.length()).map { Server.fromJson(arr.getJSONObject(it)).copy(manual = true) }
        }.getOrDefault(emptyList())
    }

    fun addManual(server: Server) {
        val list = loadManual().filter { it.id != server.id } + server.copy(manual = true)
        saveManual(list)
    }

    fun removeManual(id: String) = saveManual(loadManual().filter { it.id != id })

    private fun saveManual(list: List<Server>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject(it.toJson())) }
        manualFile.writeText(arr.toString())
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
