package com.um.decrypt.keys

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 密钥的加密落盘（默认关闭，PRD §5.6）。
 *
 * 用 Android Keystore 里的 AES-256-GCM 密钥加密，密钥材料本身不出 TEE。
 * 文件格式：`[ivLen(1)][iv][ciphertext]`，明文是 `id\tekey` 行。
 *
 * 酷狗与酷我各用一个实例（不同文件、不同 Keystore 别名）。
 */
class KeyVault(
    context: Context,
    private val fileName: String = "kugou_keys.bin",
    private val alias: String = "um_kugou_keys",
) {

    private val file = File(context.filesDir, fileName)

    fun save(keys: Map<String, String>) {
        val plaintext = keys.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        file.outputStream().use { out ->
            out.write(iv.size)
            out.write(iv)
            out.write(encrypted)
        }
    }

    fun load(): Map<String, String>? {
        if (!file.exists()) return null
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 3) return null
            val ivLen = bytes[0].toInt() and 0xff
            if (ivLen <= 0 || bytes.size < 1 + ivLen + 1) return null
            val iv = bytes.copyOfRange(1, 1 + ivLen)
            val ciphertext = bytes.copyOfRange(1 + ivLen, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            val plaintext = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            plaintext.lineSequence()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    val parts = line.split('\t')
                    if (parts.size == 2) parts[0] to parts[1] else null
                }
                .toMap()
        }.getOrNull()
    }

    fun clear() {
        if (file.exists()) file.delete()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
