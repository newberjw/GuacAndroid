package dev.guacandroid

import com.iwebpp.crypto.TweetNaclFast
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.*
import java.security.*
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Entirely intercepted provider traffic; fixture identities/keys never enter the main APK. */
internal class GatewayFixture {
    private val rsa=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
    private fun enc(b:ByteArray)=Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private val key=rsa.public as RSAPublicKey
    private val jwks=JSONObject().put("keys",JSONArray().put(JSONObject().put("kid","fixture").put("kty","RSA")
        .put("n",enc(key.modulus.toByteArray())).put("e",enc(key.publicExponent.toByteArray()))))
    private fun signed(value:JSONObject):String{
        val body=enc("""{"alg":"RS256","kid":"fixture"}""".toByteArray())+"."+enc(value.toString().toByteArray())
        val signer=Signature.getInstance("SHA256withRSA");signer.initSign(rsa.private);signer.update(body.toByteArray())
        return body+"."+enc(signer.sign())
    }
    @Volatile var mode="network"
    @Volatile var clock=System.nanoTime()
    @Volatile var transfers=0
    var entered=CountDownLatch(1);var release=CountDownLatch(1)
    val profile=ServerProfile("gateway-lifecycle-fixture","Gateway fixture","https://gateway.example.invalid/guacamole/","")
    val provider=CloudflareAccess(OkHttpClient.Builder().addInterceptor{chain->
        val r=chain.request();val now=System.currentTimeMillis()/1000
        val response=Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
        when {
            r.method=="HEAD"->{
                if(mode=="unsupported")response.code(302).header("Location","https://unsupported.example.invalid/")
                else response.header("cf-access-metadata",signed(JSONObject().put("type","match").put("hostname",r.url.host)
                    .put("auth_domain","fixture.cloudflareaccess.com").put("aud","fixture-audience").put("iat",now)))
                response.body("".toResponseBody()).build()
            }
            r.url.host=="fixture.cloudflareaccess.com"->{
                if(mode=="late")clock+=TimeUnit.MINUTES.toNanos(6)
                response.body(jwks.toString().toResponseBody("application/json".toMediaType())).build()
            }
            r.url.host=="login.cloudflareaccess.org"->{
                transfers++
                if(mode=="blocked"){entered.countDown();release.await(10,TimeUnit.SECONDS)}
                when(mode){
                    "network","blocked"->throw java.net.SocketTimeoutException("fixture")
                    "invalid"->response.body("invalid encrypted transfer".toResponseBody()).build()
                    else->{
                        val app=signed(JSONObject().put("type","app").put("iss","https://fixture.cloudflareaccess.com")
                            .put("aud",JSONArray().put(if(mode=="mismatch")"wrong-audience" else "fixture-audience")).put("iat",now).put("exp",now+3600))
                        val sender=TweetNaclFast.Box.keyPair();val nonce=ByteArray(24).also{SecureRandom().nextBytes(it)}
                        val receiver=Base64.getUrlDecoder().decode(r.url.pathSegments.last())
                        val packet=nonce+TweetNaclFast.Box(receiver,sender.secretKey).box(JSONObject().put("app_token",app).put("org_token","ignored-fixture").toString().toByteArray(),nonce)
                        response.header("service-public-key",enc(sender.publicKey)).body(Base64.getEncoder().encodeToString(packet).toResponseBody()).build()
                    }
                }
            }
            else->throw AssertionError("Fixture blocked unexpected outbound request")
        }
    }.build(),{clock},{Thread.sleep(10)})
}
