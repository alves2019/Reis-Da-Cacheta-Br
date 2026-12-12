package br.com.reisdacacheta

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores Supabase tokens encrypted with an AES-GCM key held by Android Keystore.
 * The key is non-exportable and the plaintext tokens are never written to preferences.
 */
object CachetaSessionStore {
    private const val PREFS = "reis_cacheta_secure_session"
    private const val VALUE = "encrypted_session"
    private const val KEY_ALIAS = "reis_cacheta_session_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun load(context: Context): CachetaAuthSession? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val encoded = prefs.getString(VALUE, null) ?: return null
        return try {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            require(payload.size > 12) { "Invalid encrypted session" }
            val iv = payload.copyOfRange(0, 12)
            val ciphertext = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            val json = JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
            val access = json.getString("accessToken")
            val userId = json.getString("userId")
            CachetaAuthSession(access, json.optString("refreshToken").ifBlank { null }, userId)
        } catch (_: Exception) {
            clear(context)
            null
        }
    }

    fun save(context: Context, session: CachetaAuthSession) {
        try {
            val json = JSONObject()
                .put("accessToken", session.accessToken)
                .put("refreshToken", session.refreshToken ?: "")
                .put("userId", session.userId)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val encrypted = cipher.iv + cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(VALUE, Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
        } catch (error: Exception) {
            throw IllegalStateException("Não foi possível proteger a sessão neste aparelho.", error)
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
