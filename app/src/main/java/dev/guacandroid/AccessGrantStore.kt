package dev.guacandroid

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Only Cloudflare application authorization is remembered. Guacamole tokens/passwords never enter this store. */
class AccessGrantStore(context:Context) {
    private val prefs=context.getSharedPreferences("cloudflare-authorization",Context.MODE_PRIVATE)
    private val alias="dev.guacandroid.cloudflare.v1"
    private val revisions=mutableMapOf<String,Int>()
    @Synchronized fun revision(server:ServerAddress)=revisions[keyId(server)] ?: 0
    private fun keyId(server:ServerAddress)=MessageDigest.getInstance("SHA-256").digest(server.toString().toByteArray()).joinToString(""){"%02x".format(it)}
    @Synchronized private fun key():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    fun save(server:ServerAddress,grant:AccessGrant,revision:Int=revision(server)) {
        val clear=grant.forStorage().toByteArray(Charsets.UTF_8)
        try {
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key());updateAAD(server.toString().toByteArray())}
            val encrypted=cipher.doFinal(clear)
            val record=JSONObject().put("v",1).put("iv",Base64.getEncoder().encodeToString(cipher.iv)).put("data",Base64.getEncoder().encodeToString(encrypted))
            synchronized(this) {
                if(revision!=revision(server))return // A logout/forget/cancel happened while encryption was running.
                check(prefs.edit().putString(keyId(server),record.toString()).commit())
            }
        } finally {clear.fill(0)}
    }
    fun load(info:AccessInfo):AccessGrant? {
        val stored=prefs.getString(keyId(info.server),null) ?: return null
        return try {
            require(stored.length<100000)
            val record=JSONObject(stored);require(record.getInt("v")==1)
            val iv=Base64.getDecoder().decode(record.getString("iv"));require(iv.size==12)
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv));updateAAD(info.server.toString().toByteArray())
            }
            val clear=cipher.doFinal(Base64.getDecoder().decode(record.getString("data")))
            try {AccessJwt.grant(String(clear,Charsets.UTF_8),info,System.currentTimeMillis()/1000)}finally{clear.fill(0)}
        } catch(_:Exception) {remove(info.server);null} // Never fall back to plaintext or accept an unverified/expired token.
    }
    @Synchronized fun remove(server:ServerAddress) {
        revisions[keyId(server)]=revision(server)+1
        prefs.edit().remove(keyId(server)).apply()
    }
}
