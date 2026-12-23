/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.sync

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/** Raised when an encrypted WebDAV payload cannot be decrypted or authenticated. */
class SyncDecryptionException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * End-to-end encryption helper for WebDAV sync payloads.
 *
 * Uses PBKDF2-HMAC-SHA256 (150,000 iterations, random 16-byte salt) to derive a
 * 256-bit AES key, and AES-256-GCM (random 12-byte IV, 128-bit auth tag) with
 * module-scoped AAD so ciphertexts cannot be swapped across sync modules.
 */
object SyncCrypto {

    private const val ENVELOPE_VERSION = 1
    private const val ALG_NAME = "AES-256-GCM"
    private const val KDF_NAME = "PBKDF2-HMAC-SHA256"
    private const val KDF_ITERATIONS = 150_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val AAD_PREFIX = "huiguang-webdav-e2e-v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun encrypt(plaintext: String, passphrase: String, moduleName: String): String {
        require(passphrase.isNotEmpty()) { "Sync passphrase must not be blank" }
        require(moduleName.isNotBlank()) { "Module name must not be blank" }

        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)
        val keyBytes = deriveKey(passphrase, salt, KDF_ITERATIONS)
        val ciphertext = try {
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD("$AAD_PREFIX$moduleName".toByteArray(Charsets.UTF_8))
            cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        } finally {
            keyBytes.fill(0)
        }

        val encoder = Base64.getEncoder()
        return JSONObject()
            .put("v", ENVELOPE_VERSION)
            .put("alg", ALG_NAME)
            .put("kdf", KDF_NAME)
            .put("iter", KDF_ITERATIONS)
            .put("salt", encoder.encodeToString(salt))
            .put("iv", encoder.encodeToString(iv))
            .put("ct", encoder.encodeToString(ciphertext))
            .toString()
    }

    fun decrypt(envelopeJson: String, passphrase: String, moduleName: String): String {
        if (passphrase.isEmpty()) {
            throw SyncDecryptionException("Sync passphrase is required to decrypt module '$moduleName'")
        }
        val obj = runCatching { JSONObject(envelopeJson) }.getOrElse {
            throw SyncDecryptionException("Malformed encrypted envelope for module '$moduleName'", it)
        }
        val version = obj.optInt("v", -1)
        val alg = obj.optString("alg")
        val kdf = obj.optString("kdf")
        val iterations = obj.optInt("iter", -1)
        if (version != ENVELOPE_VERSION || alg != ALG_NAME || kdf != KDF_NAME) {
            throw SyncDecryptionException("Unsupported encryption envelope format for module '$moduleName'")
        }
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw SyncDecryptionException("Unsupported KDF iteration count for module '$moduleName'")
        }
        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(obj.optString("salt")) }.getOrElse {
            throw SyncDecryptionException("Invalid salt encoding for module '$moduleName'", it)
        }
        val iv = runCatching { decoder.decode(obj.optString("iv")) }.getOrElse {
            throw SyncDecryptionException("Invalid IV encoding for module '$moduleName'", it)
        }
        val ct = runCatching { decoder.decode(obj.optString("ct")) }.getOrElse {
            throw SyncDecryptionException("Invalid ciphertext encoding for module '$moduleName'", it)
        }
        if (salt.size < 8 || iv.size != IV_BYTES || ct.size < GCM_TAG_BITS / 8) {
            throw SyncDecryptionException("Truncated encrypted payload for module '$moduleName'")
        }

        val keyBytes = deriveKey(passphrase, salt, iterations)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD("$AAD_PREFIX$moduleName".toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw SyncDecryptionException("Wrong passphrase or tampered payload for module '$moduleName'", e)
        } catch (e: Exception) {
            throw SyncDecryptionException("Failed to decrypt module '$moduleName'", e)
        } finally {
            keyBytes.fill(0)
        }
    }

    fun isEncryptedEnvelope(raw: String): Boolean {
        val trimmed = raw.trimStart()
        if (!trimmed.startsWith('{')) return false
        return runCatching {
            val obj = JSONObject(trimmed)
            obj.has("v") &&
                obj.optString("alg") == ALG_NAME &&
                obj.optString("kdf") == KDF_NAME &&
                obj.optString("salt").isNotEmpty() &&
                obj.optString("iv").isNotEmpty() &&
                obj.optString("ct").isNotEmpty()
        }.getOrDefault(false)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
