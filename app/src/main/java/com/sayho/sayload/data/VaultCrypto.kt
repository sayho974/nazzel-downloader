package com.sayho.sayload.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AES-256-GCM encryption for the private vault, keyed by the Android Keystore.
 * File layout: "SYLD1" magic (5 bytes) + 12-byte IV + GCM ciphertext.
 */
@Singleton
class VaultCrypto @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val ALIAS = "sayload_vault_key"
        private val MAGIC = byteArrayOf(0x53, 0x59, 0x4C, 0x44, 0x31)
        private const val IV_SIZE = 12
        private const val TAG_BITS = 128
        private const val BUFFER = 64 * 1024
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun isEncrypted(file: File): Boolean {
        if (!file.exists() || file.length() < MAGIC.size + IV_SIZE) return false
        return runCatching {
            val head = ByteArray(MAGIC.size)
            file.inputStream().use { it.read(head) }
            head.contentEquals(MAGIC)
        }.getOrDefault(false)
    }

    fun encrypt(src: File, dest: File) {
        val iv = ByteArray(IV_SIZE).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        dest.outputStream().use { out ->
            out.write(MAGIC)
            out.write(iv)
            src.inputStream().use { input ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(cipher.update(buffer, 0, read))
                }
            }
            out.write(cipher.doFinal())
        }
    }

    /** Decrypts [src] into [dest]. Plain (legacy) vault files are copied as-is. */
    fun decrypt(src: File, dest: File): Boolean {
        if (!isEncrypted(src)) return runCatching { src.copyTo(dest, overwrite = true); true }.getOrDefault(false)
        return runCatching {
            src.inputStream().use { input ->
                input.skip(MAGIC.size.toLong())
                val iv = ByteArray(IV_SIZE)
                var read = 0
                while (read < IV_SIZE) {
                    val n = input.read(iv, read, IV_SIZE - read)
                    if (n <= 0) break
                    read += n
                }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
                dest.outputStream().use { out ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        out.write(cipher.update(buffer, 0, n))
                    }
                    out.write(cipher.doFinal())
                }
            }
            true
        }.getOrDefault(false)
    }
}
