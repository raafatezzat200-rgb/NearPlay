package com.nearplay.vpn.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * تخزين مشفّر للملفات الحساسة (إعدادات السيرفرات فيها مفاتيح WireGuard الخاصة):
 *  - مفتاح AES-256 جوه Android Keystore (مش بيطلع من الجهاز ومش بيتخزن في ملفات التطبيق).
 *  - تشفير AES-GCM (سرية + سلامة البيانات) بـ IV جديد لكل كتابة.
 *  - كتابة ذرّية: ملف مؤقت ثم rename، عشان الملف ما يبوظش لو التطبيق اتقفل فجأة.
 *  - ترحيل تلقائي: الملفات القديمة غير المشفّرة بتتقري مرة وتتشفّر في أول كتابة.
 */
object SecureStore {
    private const val KEY_ALIAS = "top10_secure_store_v1"
    private const val FORMAT_VERSION: Byte = 1
    private const val TAG_BITS = 128

    @Synchronized
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun write(file: File, text: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { out ->
            out.write(byteArrayOf(FORMAT_VERSION, iv.size.toByte()))
            out.write(iv)
            out.write(ct)
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) throw java.io.IOException("تعذّر حفظ الملف")
        }
    }

    /** بيرجع null لو الملف مش موجود أو مش ممكن يتفك (مثلاً اتمسح المفتاح بعد استرجاع نسخة) */
    fun read(file: File): String? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return null
        // ملف قديم غير مشفّر (JSON بيبدأ بـ [ أو {)
        if (bytes[0] == '['.code.toByte() || bytes[0] == '{'.code.toByte()) return String(bytes, Charsets.UTF_8)
        return try {
            require(bytes[0] == FORMAT_VERSION && bytes.size > 2)
            val ivLen = bytes[1].toInt()
            require(ivLen in 12..16 && bytes.size > 2 + ivLen)
            val iv = bytes.copyOfRange(2, 2 + ivLen)
            val ct = bytes.copyOfRange(2 + ivLen, bytes.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            AppLog.w("store", "failed to decrypt ${file.name}", e)
            null
        }
    }
}
