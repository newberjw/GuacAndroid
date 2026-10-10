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
            store.remove(server)
            val grant=AccessJwt.grant(raw,info,now)
            store.save(server,grant);grant.close()
            val prefs=context.getSharedPreferences("cloudflare-authorization",0)
            assertFalse(prefs.all.values.any{it.toString().contains(raw)})
            val restored=AccessGrantStore(context).load(info)!!
            assertEquals(raw,restored.forStorage());restored.close()
            val other=AccessInfo(ServerAddress.parse("https://storage-fixture.example.invalid/other/"),info.domain,info.audience,keys)
            assertNull(store.load(other))
            val revision=store.revision(server);store.remove(server)
            val delayed=AccessJwt.grant(raw,info,now);store.save(server,delayed,revision);delayed.close()
            assertNull(store.load(info))
            // The storage boundary never trusts a cached expiry: verify the JWT again on read.
            val expired=AccessGrant(server,token(now-1),now+3600)
            store.save(server,expired);expired.close();assertNull(store.load(info))
        } finally {store.remove(server)}
    }
}
