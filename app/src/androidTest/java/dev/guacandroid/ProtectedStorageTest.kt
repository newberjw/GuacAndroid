package dev.guacandroid

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

class ProtectedStorageTest {
    @Test fun encryptedAuthorizationSurvivesStoreRecreationAndHonorsScopeExpiryAndForget() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val server=ServerAddress.parse("https://storage-fixture.example.invalid/guac/")
        val pair=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
        fun encode(bytes:ByteArray)=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val key=pair.public as RSAPublicKey
        val keys=JSONObject().put("keys",JSONArray().put(JSONObject().put("kid","fixture").put("kty","RSA")
            .put("n",encode(key.modulus.toByteArray())).put("e",encode(key.publicExponent.toByteArray()))))
        val info=AccessInfo(server,"fixture.cloudflareaccess.com","fixture-audience",keys)
        val now=System.currentTimeMillis()/1000
        fun token(expiry:Long):String {
            val input=encode("""{"alg":"RS256","kid":"fixture"}""".toByteArray())+"."+encode(JSONObject()
                .put("iss","https://fixture.cloudflareaccess.com").put("type","app").put("aud","fixture-audience").put("iat",now).put("exp",expiry).toString().toByteArray())
            val sig=Signature.getInstance("SHA256withRSA").apply{initSign(pair.private);update(input.toByteArray())}.sign()
            return "$input.${encode(sig)}"
        }
        val raw=token(now+3600);val store=AccessGrantStore(context)
        try {
            store.remove("one",server)
            val grant=AccessJwt.grant(raw,info,now)
            store.save("one",server,grant);grant.close()
            val prefs=context.getSharedPreferences("cloudflare-authorization",0)
            assertFalse(prefs.all.values.any{it.toString().contains(raw)})
            assertNull(store.load("two",info))
            val restored=AccessGrantStore(context).load("one",info)!!
            assertEquals(raw,restored.forStorage());restored.close()
            // Recreate the exact v1 envelope under the stopped-upgrade profile list.
            val isolated=object:android.content.ContextWrapper(context){
                override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("grant-migration-fixture",mode)
            }
            val legacyPrefs=isolated.getSharedPreferences("",0)
            val profile=ServerProfile("first","Migration fixture",server.toString(),"dummy")
            val digest=java.security.MessageDigest.getInstance("SHA-256").digest(server.toString().toByteArray()).joinToString(""){"%02x".format(it)}
            val keyStore=java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
            val cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply{
                init(javax.crypto.Cipher.ENCRYPT_MODE,keyStore.getKey("dev.guacandroid.cloudflare.v1",null))
                updateAAD(server.toString().toByteArray())
            }
            val record=JSONObject().put("v",1).put("iv",Base64.getEncoder().encodeToString(cipher.iv))
                .put("data",Base64.getEncoder().encodeToString(cipher.doFinal(raw.toByteArray()))).toString()
            try {
                for(ambiguous in listOf(false,true)){
                    legacyPrefs.edit().clear().putString(digest,record).commit()
                    val migrated=AccessGrantStore(isolated)
                    migrated.indexLegacy(if(ambiguous)listOf(profile,profile.copy(id="second")) else listOf(profile))
                    assertNull(migrated.load("second",info))
                    if(ambiguous){
                        migrated.indexLegacy(listOf(profile))
                        assertNull(migrated.load(profile.id,info))
                        assertTrue(legacyPrefs.contains(digest))
                    }else{
                        migrated.load(profile.id,info)!!.use{assertEquals(raw,it.forStorage())}
                        assertFalse(legacyPrefs.contains(digest))
                        AccessGrantStore(isolated).load(profile.id,info)!!.close()
                    }
                }
            } finally { legacyPrefs.edit().clear().commit() }
            val other=AccessInfo(ServerAddress.parse("https://storage-fixture.example.invalid/other/"),info.domain,info.audience,keys)
            assertNull(store.load("one",other))
            val revision=store.revision("one",server);store.remove("one",server)
            val delayed=AccessJwt.grant(raw,info,now);store.save("one",server,delayed,revision);delayed.close()
            assertNull(store.load("one",info))
            // The storage boundary never trusts a cached expiry: verify the JWT again on read.
            val expired=AccessGrant(server,token(now-1),now+3600)
            store.save("one",server,expired);expired.close();assertNull(store.load("one",info))
        } finally {store.remove("one",server)}
    }
}
