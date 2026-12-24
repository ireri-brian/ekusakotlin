package org.ekusa.ekusapp.core.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Encrypted, account-scoped snapshots. Expired entries are never returned. */
@Singleton
class OfflineCache @Inject constructor(@ApplicationContext private val context: Context) {
    private val root = File(context.noBackupFilesDir, "offline-v1")
    private val alias = "ekus_offline_v1"
    val json = Json { ignoreUnknownKeys = true }
    private val identity = context.getSharedPreferences("offline_identity", Context.MODE_PRIVATE)
    fun isOnline(): Boolean = org.ekusa.ekusapp.core.network.hasInternetConnection(context)
    fun activeUser(): String? = identity.getString("user", null)
    @Synchronized fun rememberUser(user: String) {
        if (activeUser() != null && activeUser() != user) clear()
        identity.edit().putString("user", user).apply()
    }
    private val lifetime = 60 * 60 * 1000L

    @Synchronized private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private fun file(user: String, key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(("$user:$key").toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(root, hash)
    }

    @Synchronized fun get(user: String?, key: String): ByteArray? {
        if (user == null || user != activeUser()) return null
        val f = file(user, key)
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() !in 0..lifetime) {
            f.delete()
            return null
        }
        return try {
            val data = f.readBytes()
            require(data.size > 12)
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
                updateAAD(("$user:$key").toByteArray())
                doFinal(data.copyOfRange(12, data.size))
            }
        } catch (_: Exception) { f.delete(); null }
    }

    @Synchronized fun put(user: String?, key: String, bytes: ByteArray) {
        if (user == null || user != activeUser() || bytes.size > 5 * 1024 * 1024) return
        runCatching {
            root.mkdirs()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret())
            cipher.updateAAD(("$user:$key").toByteArray())
            val encrypted = cipher.iv + cipher.doFinal(bytes)
            val target = file(user, key)
            val temp = File(root, target.name + ".tmp")
            temp.writeBytes(encrypted)
            if (!temp.renameTo(target)) { target.delete(); check(temp.renameTo(target)) }
            root.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }?.let { files ->
                var total = 0L
                files.forEach { f ->
                    total += f.length()
                    if (total > 64L * 1024 * 1024 || System.currentTimeMillis() - f.lastModified() > lifetime) f.delete()
                }
            }
        }
    }

    fun remove(user: String?, key: String) { if (user != null) file(user, key).delete() }
    inline fun <reified T> read(user: String?, key: String): T? =
        get(user, key)?.let { runCatching { json.decodeFromString<T>(it.decodeToString()) }.getOrNull() }
    inline fun <reified T> write(user: String?, key: String, value: T) {
        if (user != null) runCatching { put(user, key, json.encodeToString(value).encodeToByteArray()) }
    }
    @Synchronized fun clearContent() { root.deleteRecursively() }
    @Synchronized fun clear() {
        identity.edit().clear().apply()
        root.deleteRecursively()
        File(context.cacheDir, "community_public_images").deleteRecursively()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) } }
    }
}

