package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.model.ProviderApiKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedEnvelope(
    val encrypted: Boolean = true,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 120_000,
    val salt: String,
    val iv: String,
    val ciphertext: String
)

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for provider API keys,
 * plus PBKDF2 + AES-256-GCM passphrase encryption for optional SAF backup bundles.
 * Zero key logging in debug or release builds.
 */
class SecureKeyVault(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val vaultFile: File get() = File(context.filesDir, "keystore_api_vault.bin")

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "prompt_optimizer_api_vault_v1"
        private const val AES_GCM_MODE = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_LEN = 12
        private const val MIN_KDF_ITERATIONS = 10_000
        private const val MAX_KDF_ITERATIONS = 600_000

        /*
         * Process-wide locks. MainActivity, ProcessTextActivity, QuickLibrarySheetActivity and the
         * widget each build their own repository, and so their own SecureKeyVault. Per-instance
         * locks let two of them both see "no key" on first launch, both generate one, and the
         * second overwrite the Keystore alias, so the saved API keys could no longer be decrypted.
         */
        private val vaultMutex = Mutex()
        private val keyCreationLock = Any()
    }

    private fun getOrCreateKeyStoreKey(): SecretKey = synchronized(keyCreationLock) {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return@synchronized existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        keyGenerator.init(spec)
        keyGenerator.generateKey()
    }

    suspend fun saveKeys(keys: ProviderApiKeys) = withContext(Dispatchers.IO) {
        vaultMutex.withLock {
        val plainBytes = json.encodeToString(keys).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(AES_GCM_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeyStoreKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainBytes)

        val payload = ByteArray(1 + iv.size + cipherBytes.size)
        payload[0] = iv.size.toByte()
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(cipherBytes, 0, payload, 1 + iv.size, cipherBytes.size)

        val tmp = File(context.filesDir, "keystore_api_vault.bin.tmp")
        tmp.writeBytes(payload)
        if (!tmp.renameTo(vaultFile)) {
            vaultFile.writeBytes(payload)
            tmp.delete()
        }
        }
    }

    suspend fun loadKeys(): ProviderApiKeys = withContext(Dispatchers.IO) {
        vaultMutex.withLock {
        if (!vaultFile.exists()) return@withContext ProviderApiKeys()
        runCatching {
            val payload = vaultFile.readBytes()
            if (payload.size < 2) return@withContext ProviderApiKeys()
            val ivLen = payload[0].toInt() and 0xFF
            if (payload.size <= 1 + ivLen) return@withContext ProviderApiKeys()
            val iv = payload.copyOfRange(1, 1 + ivLen)
            val cipherBytes = payload.copyOfRange(1 + ivLen, payload.size)

            val cipher = Cipher.getInstance(AES_GCM_MODE)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeyStoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
            json.decodeFromString<ProviderApiKeys>(plain)
        }.getOrDefault(ProviderApiKeys())
        }
    }

    fun encryptWithPassphrase(plainText: String, passphrase: String): String {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = derivePassphraseKey(passphrase, salt, 120_000)

        val cipher = Cipher.getInstance(AES_GCM_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedEnvelope(
            salt = Base64.encodeToString(salt, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertext = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        )
        return json.encodeToString(envelope)
    }

    fun decryptWithPassphrase(envelopeJson: String, passphrase: String): String {
        val env = json.decodeFromString<EncryptedEnvelope>(envelopeJson)
        if (env.iterations !in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) {
            throw IllegalArgumentException("Unsupported encryption iteration count.")
        }
        val salt = Base64.decode(env.salt, Base64.NO_WRAP)
        val iv = Base64.decode(env.iv, Base64.NO_WRAP)
        val cipherBytes = Base64.decode(env.ciphertext, Base64.NO_WRAP)
        val key = derivePassphraseKey(passphrase, salt, env.iterations)

        val cipher = Cipher.getInstance(AES_GCM_MODE)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
    }

    fun isEncryptedEnvelope(raw: String): Boolean {
        return raw.trimStart().startsWith("{") && raw.contains("\"encrypted\"") && raw.contains("\"ciphertext\"")
    }

    private fun derivePassphraseKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(chars, salt, iterations, 256)
        var bytes: ByteArray? = null
        return try {
            bytes = factory.generateSecret(spec).encoded
            SecretKeySpec(bytes, "AES")
        } finally {
            bytes?.fill(0)
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
