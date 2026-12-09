package com.nearplay.vpn.data

import android.content.Context
import com.nearplay.vpn.core.AppLog
import com.nearplay.vpn.core.Http
import com.nearplay.vpn.core.Retry
import com.nearplay.vpn.core.SecureStore
import com.nearplay.vpn.model.Server
import com.nearplay.vpn.model.ServerList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Repository السيرفرات — مصدرين، ومفيش أي سيرفرات وهمية مدمجة:
 *  1) سيرفرات يدوية (ومنها WARP المجاني) — متخزنة مشفّرة في manual_servers.json.
 *  2) قائمة خارجية JSON على رابط HTTPS — بتتحمّل بإعادة محاولة (Backoff)، وآخر نسخة سليمة
 *     بتتخزن مشفّرة كـ cache عشان التطبيق يشتغل من غير نت (offline-first).
 */
class ServerRepository(ctx: Context) {
    private val dir = ctx.applicationContext.filesDir
    private val cache = File(dir, "servers_cache.json")
    private val manualFile = File(dir, "manual_servers.json")

    data class Result(val list: ServerList, val remoteError: String?)

    suspend fun loadAll(url: String): Result = withContext(Dispatchers.IO) {
        var error: String? = null
        val remote: ServerList = when {
            url.isBlank() -> EMPTY
            !url.startsWith("https://", ignoreCase = true) -> {
                error = "رابط القائمة لازم يبدأ بـ https://"
                cachedRemote()
            }
            else -> try {
                val text = Retry.withBackoff { Http.get(url, mapOf("Cache-Control" to "no-cache")) }
                val parsed = ServerList.parse(text) // نتأكد إنه JSON سليم قبل الحفظ
                SecureStore.write(cache, text)
                parsed
            } catch (e: Exception) {
                AppLog.w(TAG, "remote list failed: ${e.javaClass.simpleName}")
                error = "تعذّر تحديث القائمة الخارجية. تم استخدام آخر نسخة محفوظة."
                cachedRemote()
            }
        }
        val manual = loadManual()
        val manualIds = manual.map { it.id }.toSet()
        Result(ServerList(manual + remote.servers.filter { it.id !in manualIds }, remote.gameDomains), error)
    }

    /** بندوّر على سيرفر بالـ id (لإعادة التشغيل من النظام بدون ما نخزّن الإعدادات في SharedPreferences) */
    fun findById(id: String): Server? =
        (loadManual() + cachedRemote().servers).firstOrNull { it.id == id }

    fun cachedGameDomains(): List<String> = cachedRemote().gameDomains

    fun loadManual(): List<Server> {
        val text = SecureStore.read(manualFile) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                runCatching { Server.fromJson(arr.getJSONObject(i)).copy(manual = true) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun addManual(server: Server) {
        saveManual(loadManual().filter { it.id != server.id } + server.copy(manual = true))
    }

    @Synchronized
    fun removeManual(id: String) = saveManual(loadManual().filter { it.id != id })

    private fun saveManual(list: List<Server>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject(it.toJson())) }
        SecureStore.write(manualFile, arr.toString())
    }

    private fun cachedRemote(): ServerList =
        SecureStore.read(cache)?.let { runCatching { ServerList.parse(it) }.getOrNull() } ?: EMPTY

    private companion object {
        const val TAG = "repo"
        val EMPTY = ServerList(emptyList(), emptyList())
    }
}
