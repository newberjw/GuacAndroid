package dev.guacandroid

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** New, independent storage: never migrates or clears existing profile/settings stores. */
class SavedPasswordStore(context: Context) {
    private val prefs = context.getSharedPreferences("guacamole-passwords-v1", Context.MODE_PRIVATE)
    private val revisions = mutableMapOf<String, Int>()
    private fun hash(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    private fun id(profile: ServerProfile) = hash(profile.id)
    internal fun alias(profile: ServerProfile) = "dev.guacandroid.password.v1." + id(profile)
    private fun scope(profile: ServerProfile) = JSONArray().put(profile.id)
        .put(ServerAddress.parse(profile.url, BuildConfig.DEBUG).toString()).put(profile.username).toString().toByteArray(Charsets.UTF_8)
    private fun record(profile: ServerProfile): JSONObject? = runCatching {
        JSONObject(prefs.getString(id(profile), null) ?: return null).takeIf {
            it.getInt("v") == 1 && it.getString("scope") == hash(String(scope(profile), Charsets.UTF_8))
        }
    }.getOrNull()
    @Synchronized fun contains(profile: ServerProfile) = record(profile) != null
    @Synchronized fun automaticAllowed(profile: ServerProfile) = record(profile)?.optBoolean("automatic", false) == true
    @Synchronized fun revision(profile: ServerProfile) = revisions[id(profile)] ?: 0
    @Synchronized fun remove(profile: ServerProfile) {
        revisions[id(profile)] = revision(profile) + 1
        check(prefs.edit().remove(id(profile)).commit()) { "Protected storage unavailable" }
        // The non-exportable key can be reused with a fresh IV; no password remains in storage.
    }
    @Synchronized fun pauseAutomatic(profile: ServerProfile) {
        record(profile)?.let { check(prefs.edit().putString(id(profile), it.put("automatic", false).toString()).commit()) }
    }
    private fun key(profile: ServerProfile, create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias(profile), null) as? SecretKey)?.let { return it }
        check(create) { "Protected password key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias(profile), KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    /** Call encryption/decryption off the UI thread. Revisions prevent a late save after Forget. */
    @Synchronized fun save(profile: ServerProfile, password: String, expectedRevision: Int): Boolean {
        if (revision(profile) != expectedRevision) return false
        require(password.isNotEmpty() && password.length <= 65536)
        val clear = password.toByteArray(Charsets.UTF_8)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, key(profile, true)); updateAAD(scope(profile))
            }
            val encrypted = cipher.doFinal(clear)
            val value = JSONObject().put("v", 1).put("scope", hash(String(scope(profile), Charsets.UTF_8)))
                .put("automatic", true).put("iv", Base64.getEncoder().encodeToString(cipher.iv))
                .put("data", Base64.getEncoder().encodeToString(encrypted))
            check(prefs.edit().putString(id(profile), value.toString()).commit()) { "Protected storage unavailable" }
            return true
        } finally { clear.fill(0) }
    }
    @Synchronized fun load(profile: ServerProfile): CharArray? {
        val value = record(profile) ?: return null
        try {
            val iv = Base64.getDecoder().decode(value.getString("iv")); require(iv.size == 12)
            val encrypted = Base64.getDecoder().decode(value.getString("data")); require(encrypted.size <= 262160)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(profile, false), GCMParameterSpec(128, iv)); updateAAD(scope(profile))
            }
            val clear = cipher.doFinal(encrypted)
            return try { Charsets.UTF_8.decode(java.nio.ByteBuffer.wrap(clear)).let { chars ->
                CharArray(chars.remaining()).also { chars.get(it); if(chars.hasArray()) chars.array().fill('\u0000') }
            } } finally { clear.fill(0) }
        } catch (_: Exception) {
            remove(profile)
            // Isolated per-profile alias: an invalidated key cannot damage other saved accounts.
            runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias(profile)) } }
            throw PasswordUnavailable()
        }
    }
}

class PasswordUnavailable : Exception("Saved password is unavailable. Enter it again to continue.")
