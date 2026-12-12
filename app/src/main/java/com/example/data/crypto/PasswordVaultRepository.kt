package com.example.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.model.VaultPasswordEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class PasswordVaultRepository(private val context: Context) {
    private val vaultFile = File(context.filesDir, "archiver_yv_vault.json")
    private val _entries = MutableStateFlow<List<VaultPasswordEntry>>(emptyList())
    val entries: StateFlow<List<VaultPasswordEntry>> = _entries.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    suspend fun savePassword(label: String, plainPassword: String): VaultPasswordEntry =
        withContext(Dispatchers.IO) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(plainPassword.toByteArray(StandardCharsets.UTF_8))
            val iv = cipher.iv

            val entry = VaultPasswordEntry(
                id = UUID.randomUUID().toString(),
                label = label.ifBlank { "Archive Password" },
                encryptedPayloadBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
                ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
                createdAt = System.currentTimeMillis()
            )
            val updated = listOf(entry) + _entries.value
            _entries.value = updated
            persistToDisk(updated)
            entry
        }

    suspend fun decryptPassword(entry: VaultPasswordEntry): String = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(entry.ivBase64, Base64.NO_WRAP)
        val encrypted = Base64.decode(entry.encryptedPayloadBase64, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    suspend fun deleteEntry(id: String) = withContext(Dispatchers.IO) {
        val updated = _entries.value.filterNot { it.id == id }
        _entries.value = updated
        persistToDisk(updated)
    }

    private fun loadFromDisk() {
        if (!vaultFile.exists()) {
            _entries.value = emptyList()
            return
        }
        runCatching {
            val arr = JSONArray(vaultFile.readText())
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        VaultPasswordEntry(
                            id = obj.getString("id"),
                            label = obj.getString("label"),
                            encryptedPayloadBase64 = obj.getString("payload"),
                            ivBase64 = obj.getString("iv"),
                            createdAt = obj.getLong("createdAt")
                        )
                    )
                }
            }
            _entries.value = list
        }
    }

    private fun persistToDisk(list: List<VaultPasswordEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("payload", item.encryptedPayloadBase64)
                    put("iv", item.ivBase64)
                    put("createdAt", item.createdAt)
                }
            )
        }
        vaultFile.writeText(arr.toString())
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "archiver_yv_aes256_vault"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
