package com.pickle.memowidget.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class AccountVault(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("pickle_vault_prefs", Context.MODE_PRIVATE)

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
        // PIN 설정 시 기존 평문 저장 데이터키가 남아있다면 즉시 Android Keystore 래핑으로 마이그레이션
        migratePlaintextKeyIfNeeded()
        return true
    }

    fun verifyPin(pin4: String): Boolean {
        val saltB64 = prefs.getString(KEY_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val ok = sha256Hex(saltB64 + ":" + pin4) == expected
        if (ok) {
            sessionPin = pin4
            isSessionUnlocked = true
            migratePlaintextKeyIfNeeded()
        }
        return ok
    }

    fun encryptText(plain: String, pin4: String? = null): String {
        if (plain.isBlank() || plain.startsWith(ENC_PREFIX) || plain.startsWith(ENC2_PREFIX)) return plain
        val key = getOrCreateDataKey()
        val iv = ByteArray(GCM_IV_LENGTH).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = iv + cipherBytes
        return ENC2_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    /**
     * 세션 잠금 상태(!isSessionUnlocked)에서는 암호문 복호화를 강제 거부한다.
     * ENC2:(Keystore 래핑 데이터키)와 레거시 ENC:(PIN PBKDF2 파생키) 모두 지원한다.
     */
    fun decryptText(stored: String, pin4: String? = sessionPin): String {
        if (stored.startsWith(ENC2_PREFIX) || stored.startsWith(ENC_PREFIX)) {
            if (!isSessionUnlocked) {
                return LOCKED_PLACEHOLDER
            }
        }
        return try {
            when {
                stored.startsWith(ENC2_PREFIX) -> {
                    val combined = Base64.decode(stored.removePrefix(ENC2_PREFIX), Base64.NO_WRAP)
                    val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
                    val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
                    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateDataKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }
                stored.startsWith(ENC_PREFIX) -> {
                    val activePin = pin4?.takeIf { it.isNotBlank() } ?: sessionPin
                    if (activePin.isNullOrBlank()) return LOCKED_PLACEHOLDER
                    val combined = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
                    val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
                    val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
                    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, deriveLegacyKey(activePin), GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }
                else -> stored
            }
        } catch (e: Exception) {
            "복호화 실패"
        }
    }

    /**
     * 레거시 ENC:(PBKDF2) 암호문을 현재 Keystore 래핑 ENC2: 형식으로 안전 마이그레이션한다.
     * 세션 잠금 해제 상태에서만 수행되며, 이미 ENC2:거나 평문이면 그대로 반환한다.
     */
    fun migrateLegacyEncryptedText(stored: String, pin4: String? = sessionPin): String {
        if (!isSessionUnlocked || !stored.startsWith(ENC_PREFIX)) return stored
        val plain = decryptText(stored, pin4)
        if (plain == LOCKED_PLACEHOLDER || plain == "복호화 실패") return stored
        return encryptText(plain)
    }

    /**
     * Android Keystore 마스터키(AES/GCM/NoPadding)로 데이터키를 래핑/언래핑한다.
     * 기존 평문 SharedPreferences 키(vault_data_key)가 있으면 래핑 저장 후 즉시 제거한다.
     */
    private fun getOrCreateDataKey(): SecretKeySpec {
        migratePlaintextKeyIfNeeded()

        val wrappedB64 = prefs.getString(KEY_WRAPPED_DATA_KEY, null)
        if (!wrappedB64.isNullOrBlank()) {
            val rawKey = unwrapDataKeyWithKeystore(wrappedB64)
            return SecretKeySpec(rawKey, "AES")
        }

        val newRawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = wrapDataKeyWithKeystore(newRawKey)
        prefs.edit()
            .putString(KEY_WRAPPED_DATA_KEY, wrapped)
            .remove(KEY_LEGACY_PLAIN_DATA_KEY)
            .apply()
        return SecretKeySpec(newRawKey, "AES")
    }

    /**
     * 기존 버전에서 SharedPreferences에 평문 Base64로 보관되던 KEY_LEGACY_PLAIN_DATA_KEY를
     * Android Keystore 마스터키로 암호화(래핑)해 이관하고 평문 키는 즉시 삭제한다.
     */
    fun migratePlaintextKeyIfNeeded(): Boolean {
        val legacyPlainB64 = prefs.getString(KEY_LEGACY_PLAIN_DATA_KEY, null)
        if (legacyPlainB64.isNullOrBlank()) return false

        val alreadyWrapped = !prefs.getString(KEY_WRAPPED_DATA_KEY, null).isNullOrBlank()
        if (!alreadyWrapped) {
            val rawLegacyKey = Base64.decode(legacyPlainB64, Base64.NO_WRAP)
            val wrapped = wrapDataKeyWithKeystore(rawLegacyKey)
            prefs.edit()
                .putString(KEY_WRAPPED_DATA_KEY, wrapped)
                .remove(KEY_LEGACY_PLAIN_DATA_KEY)
                .apply()
        } else {
            prefs.edit().remove(KEY_LEGACY_PLAIN_DATA_KEY).apply()
        }
        return true
    }

    private fun getOrCreateKeystoreMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun wrapDataKeyWithKeystore(rawKeyBytes: ByteArray): String {
        val masterKey = getOrCreateKeystoreMasterKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(rawKeyBytes)
        val payload = ByteArray(1 + iv.size + encrypted.size)
        payload[0] = iv.size.toByte()
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(encrypted, 0, payload, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun unwrapDataKeyWithKeystore(wrappedB64: String): ByteArray {
        val payload = Base64.decode(wrappedB64, Base64.NO_WRAP)
        val ivLen = payload[0].toInt() and 0xFF
        val iv = payload.copyOfRange(1, 1 + ivLen)
        val encrypted = payload.copyOfRange(1 + ivLen, payload.size)
        val masterKey = getOrCreateKeystoreMasterKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(encrypted)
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
        const val LOCKED_PLACEHOLDER = "잠금됨 (PIN 인증 필요)"

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "pickle_vault_master_key_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        private const val KEY_SALT = "vault_salt"
        private const val KEY_PIN_HASH = "vault_pin_hash"
        private const val KEY_LEGACY_PLAIN_DATA_KEY = "vault_data_key"
        private const val KEY_WRAPPED_DATA_KEY = "vault_wrapped_data_key_v2"

        @Volatile
        var sessionPin: String? = null

        @Volatile
        var isSessionUnlocked: Boolean = false

        /** 앱 전체에서 부르는 잠금 (화면을 나가면 세션 PIN도 지운다). */
        fun lockSession() {
            sessionPin = null
            isSessionUnlocked = false
        }
    }
}
