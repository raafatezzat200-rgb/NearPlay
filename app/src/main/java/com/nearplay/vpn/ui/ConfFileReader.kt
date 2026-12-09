package com.nearplay.vpn.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.nearplay.vpn.model.Countries
import com.nearplay.vpn.model.Country
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** قراءة ملف إعدادات WireGuard اختاره المستخدم، بحد أقصى للحجم، وتخمين الدولة من اسم الملف */
object ConfFileReader {
    private const val MAX_BYTES = 20_000

    suspend fun read(ctx: Context, uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: ""
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(MAX_BYTES + 1)
                var total = 0
                while (total < buf.size) {
                    val n = input.read(buf, total, buf.size - total)
                    if (n < 0) break
                    total += n
                }
                require(total <= MAX_BYTES) { "الملف كبير جداً — ده مش ملف WireGuard" }
                buf.copyOf(total)
            } ?: throw IllegalArgumentException("تعذّر فتح الملف")
            val text = String(bytes, Charsets.UTF_8).trim()
            require(text.contains("[Interface]", ignoreCase = true)) { "الملف ده مش إعدادات WireGuard" }
            name to text
        }
    }

    /** أمثلة أسماء: wg-PL-FREE-3.conf / NL-FREE#12.conf / poland.conf */
    fun guessCountry(fileName: String, text: String): Country? {
        val tokens = Regex("[A-Za-z]{2,}").findAll(fileName.substringBeforeLast('.')).map { it.value.uppercase() }.toList()
        tokens.firstOrNull { it.length == 2 && Countries.find(it) != null }?.let { return Countries.find(it) }
        val comment = text.lines().firstOrNull { it.trim().startsWith("#") }.orEmpty()
        return Regex("\\b([A-Z]{2})\\b").findAll(comment).map { it.groupValues[1] }
            .firstNotNullOfOrNull { Countries.find(it) }
    }
}
