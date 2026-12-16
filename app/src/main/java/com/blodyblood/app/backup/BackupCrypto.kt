package com.blodyblood.app.backup

import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class BackupCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidEnvelope(message: String) : BackupCryptoException(message)
    class WrongPasswordOrCorrupted(cause: Throwable? = null) :
        BackupCryptoException("密码错误或备份文件已损坏", cause)
}

object BackupCrypto {

    const val ENVELOPE_FORMAT = "blodyblood-encrypted-backup"
    const val ENVELOPE_SCHEMA_VERSION = 1
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    const val DEFAULT_ITERATIONS = 210_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 600_000
    const val SALT_BYTES = 16
    const val NONCE_BYTES = 12
    const val KEY_BITS = 256
    const val TAG_BITS = 128

    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 128

    private val secureRandom = SecureRandom()

    fun validatePassword(password: CharArray): String? {
        if (password.size < MIN_PASSWORD_LENGTH || password.size > MAX_PASSWORD_LENGTH) {
            return "密码长度需在 $MIN_PASSWORD_LENGTH 至 $MAX_PASSWORD_LENGTH 个字符之间"
        }
        if (password.all { it.isWhitespace() }) {
            return "密码不能全为空白字符"
        }
        return null
    }

    fun encrypt(plaintextUtf8: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val nonce = ByteArray(NONCE_BYTES).also { secureRandom.nextBytes(it) }
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val nonceB64 = Base64.getEncoder().encodeToString(nonce)

        val aad = buildAad(
            format = ENVELOPE_FORMAT,
            schemaVersion = ENVELOPE_SCHEMA_VERSION,
            kdf = KDF_ALGORITHM,
            iterations = DEFAULT_ITERATIONS,
            saltB64 = saltB64,
            cipher = CIPHER_ALGORITHM,
            nonceB64 = nonceB64,
            tagBits = TAG_BITS,
        )

        val keyBytes = deriveKey(password, salt, DEFAULT_ITERATIONS)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plaintextUtf8)
            val envelope = JSONObject().apply {
                put("format", ENVELOPE_FORMAT)
                put("schemaVersion", ENVELOPE_SCHEMA_VERSION)
                put("kdf", KDF_ALGORITHM)
                put("iterations", DEFAULT_ITERATIONS)
                put("salt", saltB64)
                put("cipher", CIPHER_ALGORITHM)
                put("nonce", nonceB64)
                put("tagBits", TAG_BITS)
                put("ciphertext", Base64.getEncoder().encodeToString(ciphertext))
            }
            return envelope.toString().toByteArray(StandardCharsets.UTF_8)
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(envelopeBytes: ByteArray, password: CharArray): ByteArray {
        val envelopeText = try {
            String(envelopeBytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            throw BackupCryptoException.InvalidEnvelope("备份文件格式无效")
        }
        val json = try {
            JSONObject(envelopeText)
        } catch (_: Exception) {
            throw BackupCryptoException.InvalidEnvelope("所选文件不是本应用的加密备份")
        }

        val format = json.optString("format", "")
        if (format != ENVELOPE_FORMAT) {
            throw BackupCryptoException.InvalidEnvelope("所选文件不是本应用的加密备份")
        }
        val schemaVersion = json.optInt("schemaVersion", -1)
        if (schemaVersion != ENVELOPE_SCHEMA_VERSION) {
            throw BackupCryptoException.InvalidEnvelope("不支持的备份文件版本")
        }
        val kdf = json.optString("kdf", "")
        if (kdf != KDF_ALGORITHM) {
            throw BackupCryptoException.InvalidEnvelope("不支持的密钥派生算法")
        }
        val iterations = json.optInt("iterations", -1)
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw BackupCryptoException.InvalidEnvelope("备份加密参数超出允许范围")
        }
        val cipherName = json.optString("cipher", "")
        if (cipherName != CIPHER_ALGORITHM) {
            throw BackupCryptoException.InvalidEnvelope("不支持的加密算法")
        }
        val tagBits = json.optInt("tagBits", -1)
        if (tagBits != TAG_BITS) {
            throw BackupCryptoException.InvalidEnvelope("备份认证参数无效")
        }

        val saltB64 = json.optString("salt", "")
        val nonceB64 = json.optString("nonce", "")
        val ciphertextB64 = json.optString("ciphertext", "")
        if (saltB64.isEmpty() || nonceB64.isEmpty() || ciphertextB64.isEmpty()) {
            throw BackupCryptoException.InvalidEnvelope("备份文件不完整")
        }

        val salt = decodeBase64Strict(saltB64)
        val nonce = decodeBase64Strict(nonceB64)
        val ciphertext = decodeBase64Strict(ciphertextB64)
        if (salt.size != SALT_BYTES || nonce.size != NONCE_BYTES || ciphertext.size < TAG_BITS / 8) {
            throw BackupCryptoException.InvalidEnvelope("备份文件加密字段损坏")
        }

        val aad = buildAad(
            format = format,
            schemaVersion = schemaVersion,
            kdf = kdf,
            iterations = iterations,
            saltB64 = saltB64,
            cipher = cipherName,
            nonceB64 = nonceB64,
            tagBits = tagBits,
        )

        val keyBytes = deriveKey(password, salt, iterations)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(aad)
            return cipher.doFinal(ciphertext)
        } catch (e: AEADBadTagException) {
            throw BackupCryptoException.WrongPasswordOrCorrupted(e)
        } catch (e: Exception) {
            throw BackupCryptoException.WrongPasswordOrCorrupted(e)
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun decodeBase64Strict(encoded: String): ByteArray = try {
        Base64.getDecoder().decode(encoded)
    } catch (_: IllegalArgumentException) {
        throw BackupCryptoException.InvalidEnvelope("备份文件编码损坏")
    }

    private fun buildAad(
        format: String,
        schemaVersion: Int,
        kdf: String,
        iterations: Int,
        saltB64: String,
        cipher: String,
        nonceB64: String,
        tagBits: Int,
    ): ByteArray =
        "$format|$schemaVersion|$kdf|$iterations|$saltB64|$cipher|$nonceB64|$tagBits"
            .toByteArray(StandardCharsets.US_ASCII)
}
