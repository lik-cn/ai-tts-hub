package com.yg.aitthub.data.secure

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * API Key 安全存储（需求 4：API Key 安全保存）。
 *
 * 使用 EncryptedSharedPreferences（Android Keystore 托管的 AES256-GCM 主密钥）。
 * 明文 Key 只存在于内存与本加密容器，绝不进普通 SharedPreferences、Room、日志或缓存文件。
 */
class SecretStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "ai_tts_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun putApiKey(configId: String, key: String) {
        prefs.edit().putString(keyOf(configId), key).apply()
    }

    fun getApiKey(configId: String): String = prefs.getString(keyOf(configId), "").orEmpty()

    fun remove(configId: String) {
        prefs.edit().remove(keyOf(configId)).apply()
    }

    private fun keyOf(configId: String) = "api_key_$configId"
}
