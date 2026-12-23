package com.example.core.security

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated AES-256-GCM encryption with PBKDF2WithHmacSHA256 key derivation.
 * Note: Used strictly for portable backup files; Room SQLite DB itself is local unencrypted storage.
 */
object AesGcmBackupCrypto {
    private const val FORMAT_VERSION = 2
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private fun buildAadBytes(format: String, version: Int, kdf: String, iterations: Int): ByteArray =
        "$format|$version|$kdf|$iterations".toByteArray(Charsets.UTF_8)

    fun encrypt(plainText: String, password: CharArray): String {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val keyBytes = deriveKey(password, salt, ITERATIONS)
        val format = "MTSPRO_ENCRYPTED_BACKUP"
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(buildAadBytes(format, FORMAT_VERSION, PBKDF2_ALGO, ITERATIONS))
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

            return JSONObject().apply {
                put("format", format)
                put("version", FORMAT_VERSION)
                put("kdf", PBKDF2_ALGO)
                put("iterations", ITERATIONS)
                put("aad", true)
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ciphertext", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            }.toString()
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(envelopeJson: String, password: CharArray): String {
        val obj = JSONObject(envelopeJson)
        val format = obj.optString("format")
        require(format == "MTSPRO_ENCRYPTED_BACKUP") {
            "Invalid backup envelope format."
        }
        val version = obj.optInt("version", 1)
        val kdf = obj.optString("kdf", PBKDF2_ALGO)
        require(kdf == PBKDF2_ALGO) { "Unsupported KDF algorithm." }
        val iterations = obj.getInt("iterations")
        require(iterations in 10_000..1_000_000) { "Unsupported KDF iteration count." }
        val useAad = obj.optBoolean("aad", version >= 2)
        val salt = Base64.decode(obj.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
        val cipherBytes = Base64.decode(obj.getString("ciphertext"), Base64.NO_WRAP)
        val keyBytes = deriveKey(password, salt, iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
            if (useAad) {
                cipher.updateAAD(buildAadBytes(format, version, kdf, iterations))
            }
            val plain = cipher.doFinal(cipherBytes)
            return String(plain, Charsets.UTF_8)
        } finally {
            keyBytes.fill(0)
        }
    }

    fun isEncryptedEnvelope(rawContent: String): Boolean = runCatching {
        JSONObject(rawContent).optString("format") == "MTSPRO_ENCRYPTED_BACKUP"
    }.getOrDefault(false)

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
