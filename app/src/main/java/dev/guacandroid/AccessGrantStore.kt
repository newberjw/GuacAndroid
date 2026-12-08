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
    private fun digest(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
    private fun scope(profileId:String,server:ServerAddress)=org.json.JSONArray().put(profileId).put(server.toString()).toString()
    @Synchronized fun revision(profileId:String,server:ServerAddress)=revisions[scope(profileId,server)] ?: 0
    @Synchronized fun contains(profileId:String,server:ServerAddress):Boolean {
        val old=digest(server.toString())
        return prefs.contains(digest(scope(profileId,server))) || (prefs.getString("owner-$old",null)==profileId && prefs.contains(old))
    }

    /** Claim unambiguous v1 ciphertext once, using the profile list as it existed at upgrade. */
    @Synchronized fun indexLegacy(profiles:List<ServerProfile>) {
        if(prefs.getBoolean("indexed-v2",false))return
        val editor=prefs.edit()
        val servers=profiles.mapNotNull { profile ->
            runCatching { ServerAddress.parse(profile.url,BuildConfig.DEBUG).toString() to profile.id }.getOrNull()
        }.groupBy({it.first},{it.second})
        for((url,ids) in servers) {
            val old=digest(url)
            if(ids.size==1 && prefs.contains(old))editor.putString("owner-$old",ids.single())
        }
        editor.putBoolean("indexed-v2",true).commit()
    }
    @Synchronized private fun key():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    @Synchronized fun save(profileId:String,server:ServerAddress,grant:AccessGrant,revision:Int=revision(profileId,server)) {
        if(revision!=revision(profileId,server))return
        val binding=scope(profileId,server)
        val clear=grant.forStorage().toByteArray(Charsets.UTF_8)
        try {
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key());updateAAD(binding.toByteArray())}
            val encrypted=cipher.doFinal(clear)
            val record=JSONObject().put("v",2).put("iv",Base64.getEncoder().encodeToString(cipher.iv)).put("data",Base64.getEncoder().encodeToString(encrypted))
            val editor=prefs.edit().putString(digest(binding),record.toString())
            val old=digest(server.toString())
            if(prefs.getString("owner-$old",null)==profileId)editor.remove(old).remove("owner-$old")
            check(editor.commit())
        } finally {clear.fill(0)}
    }
    @Synchronized fun load(profileId:String,info:AccessInfo):AccessGrant? {
        val binding=scope(profileId,info.server)
        val old=digest(info.server.toString())
        val current=prefs.getString(digest(binding),null)
        val legacy=current==null && prefs.getString("owner-$old",null)==profileId
        val stored=current ?: (if(legacy)prefs.getString(old,null) else null) ?: return null
        return try {
            require(stored.length<100000)
            val record=JSONObject(stored);require(record.getInt("v")==if(legacy)1 else 2)
            val iv=Base64.getDecoder().decode(record.getString("iv"));require(iv.size==12)
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv));updateAAD((if(legacy)info.server.toString() else binding).toByteArray())
            }
            val clear=cipher.doFinal(Base64.getDecoder().decode(record.getString("data")))
            try {
                val grant=AccessJwt.grant(String(clear,Charsets.UTF_8),info,System.currentTimeMillis()/1000)
                if(legacy)try { save(profileId,info.server,grant) } catch(e:Exception){grant.close();throw e}
                grant
            }finally{clear.fill(0)}
        } catch(_:Exception) {null}
    }
    @Synchronized fun remove(profileId:String,server:ServerAddress):Boolean {
        val binding=scope(profileId,server)
        revisions[binding]=revision(profileId,server)+1
        val old=digest(server.toString())
        val editor=prefs.edit().remove(digest(binding))
        val owner=prefs.getString("owner-$old",null)
        if(owner==null || owner==profileId)editor.remove(old).remove("owner-$old")
        return editor.commit()
    }
}
