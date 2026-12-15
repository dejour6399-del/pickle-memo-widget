package com.pickle.memowidget.data

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class AccountVault(context: Context) {

    private val prefs = context.getSharedPreferences("pickle_vault_prefs", Context.MODE_PRIVATE)

    fun isPinSet(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(pin4: String): Boolean {
        if (!pin4.matches(Regex("^\\d{4}$"))) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hash = sha256Hex(saltB64 + ":" + pin4)
        prefs.edit()
            .putString(KEY_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash)
            .apply()
        sessionPin = pin4
        isSessionUnlocked = true
        return true
    }

    fun verifyPin(pin4: String): Boolean {
        val saltB64 = prefs.getString(KEY_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val ok = sha256Hex(saltB64 + ":" + pin4) == expected
        if (ok) {
            sessionPin = pin4
            isSessionUnlocked = true
        }
        return ok
    }

    fun encryptText(plain: String, pin4: String? = null): String {
        if (plain.isBlank() || plain.startsWith(ENC_PREFIX) || plain.startsWith(ENC2_PREFIX)) return plain
        val key = getOrCreateDataKey()
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = iv + cipherBytes
        return ENC2_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptText(stored: String, pin4: String? = sessionPin): String {
        return try {
            when {
                stored.startsWith(ENC2_PREFIX) -> {
                    val combined = Base64.decode(stored.removePrefix(ENC2_PREFIX), Base64.NO_WRAP)
                    val iv = combined.copyOfRange(0, 12)
                    val cipherBytes = combined.copyOfRange(12, combined.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateDataKey(), GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }
                stored.startsWith(ENC_PREFIX) && !pin4.isNullOrBlank() -> {
                    val combined = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
                    val iv = combined.copyOfRange(0, 12)
                    val cipherBytes = combined.copyOfRange(12, combined.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, deriveLegacyKey(pin4), GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }
                else -> stored
            }
        } catch (e: Exception) {
            "복호화 실패"
        }
    }

    private fun getOrCreateDataKey(): SecretKeySpec {
        val existing = prefs.getString(KEY_DATA_KEY, null)
        val raw = if (!existing.isNullOrBlank()) {
            Base64.decode(existing, Base64.NO_WRAP)
        } else {
            ByteArray(32).also {
                SecureRandom().nextBytes(it)
                prefs.edit().putString(KEY_DATA_KEY, Base64.encodeToString(it, Base64.NO_WRAP)).apply()
            }
        }
        return SecretKeySpec(raw, "AES")
    }

    private fun deriveLegacyKey(pin4: String): SecretKeySpec {
        val saltB64 = prefs.getString(KEY_SALT, "pickle_default_salt") ?: "pickle_default_salt"
        val spec = PBEKeySpec(pin4.toCharArray(), saltB64.toByteArray(Charsets.UTF_8), 10000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val ACCOUNT_CATEGORY = "계정"
        const val ENC_PREFIX = "ENC:"
        const val ENC2_PREFIX = "ENC2:"
        private const val KEY_SALT = "vault_salt"
        private const val KEY_PIN_HASH = "vault_pin_hash"
        private const val KEY_DATA_KEY = "vault_data_key"
        @Volatile
        var sessionPin: String? = null
        @Volatile
        var isSessionUnlocked: Boolean = false
    }
}
