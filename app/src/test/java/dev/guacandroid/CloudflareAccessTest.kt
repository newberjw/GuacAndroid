package dev.guacandroid

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

class CloudflareAccessTest {
    companion object {
        private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        private val publicKey = pair.public as RSAPublicKey
        private val keys = JSONObject().put("keys", JSONArray().put(JSONObject().put("kid","fixture-key").put("kty","RSA")
            .put("n",encode(publicKey.modulus.toByteArray())).put("e",encode(publicKey.publicExponent.toByteArray()))))
    }
    private val now = 1800000000L
    private val server = ServerAddress.parse("https://remote.example.com:8443/nested/guac/")
    private fun signed(body: JSONObject, alg: String = "RS256"): String {
        val header = encode(JSONObject().put("alg",alg).put("kid","fixture-key").toString().toByteArray())
        val payload = encode(body.toString().toByteArray())
        val input = "$header.$payload"
        val signer = Signature.getInstance("SHA256withRSA"); signer.initSign(pair.private); signer.update(input.toByteArray())
        return "$input.${encode(signer.sign())}"
    }
    private fun metadata() = JSONObject().put("type","match").put("hostname",server.url.host)
        .put("auth_domain","fixture.cloudflareaccess.com").put("aud","fixture-audience").put("iat",now)
    private fun info() = AccessJwt.metadata(signed(metadata()),keys,server,"fixture.cloudflareaccess.com",now)
    private fun token() = JSONObject().put("type","app").put("iss","https://fixture.cloudflareaccess.com")
        .put("aud",JSONArray().put("fixture-audience")).put("exp",now+3600).put("iat",now).put("nbf",now-1)
    private fun hex(value: String) = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun metadataMustBeSignedFreshAndMatchExactHost() {
        assertEquals("fixture-audience",info().audience)
        assertThrows(AccessFailure::class.java) { AccessJwt.metadata(signed(metadata().put("hostname","attacker.example")),keys,server,"fixture.cloudflareaccess.com",now) }
        assertThrows(AccessFailure::class.java) { AccessJwt.metadata(signed(metadata().put("iat",now-86401)),keys,server,"fixture.cloudflareaccess.com",now) }
        assertThrows(AccessFailure::class.java) { AccessJwt.metadata(signed(metadata().put("iat",now+301)),keys,server,"fixture.cloudflareaccess.com",now) }
        assertThrows(AccessFailure::class.java) { AccessJwt.verify(signed(metadata(),"none"),keys) }
        val raw = signed(metadata()); val split = raw.split('.')
        val altered = split[0]+"."+encode(metadata().put("aud","other").toString().toByteArray())+"."+split[2]
        assertThrows(AccessFailure::class.java) { AccessJwt.verify(altered,keys) }
    }
    @Test fun discoveryCannotSendKeyRequestsToArbitraryUrls() {
        listOf("evil.example", "fixture.cloudflareaccess.com.evil.example", "u@fixture.cloudflareaccess.com", "fixture.cloudflareaccess.com:443", "fixture.cloudflareaccess.com/path", "https://fixture.cloudflareaccess.com").forEach {
            assertThrows(AccessFailure::class.java) { AccessJwt.domain(it) }
        }
        assertEquals("fixture.cloudflareaccess.com",AccessJwt.domain("Fixture.CloudflareAccess.com"))
    }
    @Test fun grantChecksIssuerAudienceTypeAndExpiry() {
        AccessJwt.grant(signed(token()),info(),now).close()
        listOf(token().put("iss","https://other.cloudflareaccess.com"),token().put("aud","other"),token().put("type","org"),
            token().put("exp",now),token().put("nbf",now+61)).forEach {
            assertThrows(AccessFailure::class.java) { AccessJwt.grant(signed(it),info(),now) }
        }
    }
    @Test fun credentialsStayWithinOriginAndDeploymentPathAndAreCleared() {
        val grant = AccessGrant(server,"fixture-token",System.currentTimeMillis()/1000+3600)
        val target = server.endpoint("websocket-tunnel")
        assertEquals("fixture-token",grant.authorize(Request.Builder().url(target)).build().header("cf-access-token"))
        listOf("https://remote.example.com:8443/nested/guac-evil/api/", "https://other.example.com:8443/nested/guac/",
            "https://remote.example.com/nested/guac/", "http://remote.example.com:8443/nested/guac/", "https://remote.example.com:8443/nested/else/").forEach {
            val url=it.toHttpUrl();assertThrows(AccessFailure::class.java) {grant.authorize(Request.Builder().url(url))}
        }
        assertFalse(grant.toString().contains("fixture-token"))
        grant.close();assertThrows(AccessFailure::class.java) {grant.authorize(Request.Builder().url(target))}
    }
    @Test fun browserHandoffKeepsBasePathAndUsesFreshKeys() {
        val first=CloudflareAccess().begin(info());val second=CloudflareAccess().begin(info())
        try {
            val url=first.browserUrl.toHttpUrl()
            assertEquals("/cdn-cgi/access/cli",url.encodedPath)
            assertEquals(8443,url.port)
            assertEquals("/nested/guac/",url.queryParameter("redirect_url")!!.toHttpUrl().encodedPath)
            assertNotEquals(url.queryParameter("token"),second.browserUrl.toHttpUrl().queryParameter("token"))
            assertEquals(32,Base64.getUrlDecoder().decode(url.queryParameter("token")).size)
        } finally {first.close();second.close()}
    }
    @Test fun cancelledAttemptCannotStartATransfer() {
        val attempt=CloudflareAccess().begin(info())
        attempt.close()
        assertThrows(AccessFailure::class.java) {attempt.awaitGrant()}
    }
    @Test fun restOperationsCarryTheVerifiedGrant() {
        val requests=mutableListOf<Request>()
        val client=okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request=chain.request();requests+=request
            val json=when(request.method) {
                "POST" -> """{"authToken":"guac-fixture","username":"fixture-user","availableDataSources":["fixture-db"]}"""
                "DELETE" -> "{}"
                else -> """{"identifier":"ROOT","name":"ROOT","childConnections":[],"childConnectionGroups":[]}"""
            }
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("OK")
                .body(json.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val grant=AccessGrant(server,"access-fixture",System.currentTimeMillis()/1000+3600)
        val api=GuacamoleApi(client)
        val auth=api.login(server,"fixture-user","fixture-password",grant)
        api.tree(auth,"fixture-db");api.logout(auth)
        assertEquals(3,requests.size)
        assertTrue(requests.all {it.header("cf-access-token")=="access-fixture" && AccessGrant.inScope(server.url,it.url)})
        val ws=api.authorize(auth,Request.Builder().url(api.tunnelUrl(auth,RemoteConnection("fixture-db","11","Fixture","rdp"),800,600,96))).build()
        assertEquals("access-fixture",ws.header("cf-access-token"))
        grant.close()
        assertThrows(AccessFailure::class.java) {api.tree(auth,"fixture-db")}
        assertEquals(3,requests.size)
    }
    @Test fun decryptsIndependentLibsodiumVectorAndRejectsTampering() {
        // libsodium 1.0.20 test/default/box.c + box.exp; standard public NaCl test keys, not credentials.
        val fixture=JSONObject(javaClass.getResourceAsStream("/libsodium-box-vector.json")!!.bufferedReader().readText())
        val packet=hex(fixture.getString("nonce"))+hex(fixture.getString("ciphertext"))
        val secret=hex(fixture.getString("aliceSecret"));val sender=hex(fixture.getString("bobPublic"))
        assertArrayEquals(hex(fixture.getString("plaintext")),AccessAttempt.decrypt(packet,sender,secret))
        packet[30]=(packet[30].toInt() xor 1).toByte()
        assertThrows(AccessFailure::class.java) {AccessAttempt.decrypt(packet,sender,secret)}
        assertThrows(AccessFailure::class.java) {AccessAttempt.decrypt(byteArrayOf(1),sender,secret)}
        assertThrows(AccessFailure::class.java) {AccessAttempt.decrypt(ByteArray(40),ByteArray(1),secret)}
    }
    @Test fun transientTransferFailureRetainsSameRequestButDeadlineDoesNotReset() {
        var now=0L;var calls=0
        val http=okhttp3.OkHttpClient.Builder().addInterceptor{calls++;throw java.net.SocketTimeoutException("fixture")}.build()
        val attempt=CloudflareAccess(http,{now},{}).begin(info());val url=attempt.browserUrl
        assertTrue(assertThrows(AccessFailure::class.java){attempt.awaitGrant()}.retryable)
        assertTrue(attempt.usable);assertEquals(url,attempt.browserUrl)
        now=java.util.concurrent.TimeUnit.MINUTES.toNanos(5)
        assertFalse(assertThrows(AccessFailure::class.java){attempt.awaitGrant()}.retryable)
        assertFalse(attempt.usable);assertEquals(1,calls)
    }
    @Test fun retriesAreBoundedAcrossManualChecksAndTlsFailureIsTerminal() {
        var calls=0
        val provider=CloudflareAccess(okhttp3.OkHttpClient.Builder().addInterceptor{calls++;throw java.io.IOException("fixture")}.build(),{0},{})
        val attempt=provider.begin(info())
        repeat(10){assertThrows(AccessFailure::class.java){attempt.awaitGrant()}}
        assertFalse(attempt.usable);assertEquals(10,calls)
        assertThrows(AccessFailure::class.java){attempt.awaitGrant()};assertEquals(10,calls)
        val tls=CloudflareAccess(okhttp3.OkHttpClient.Builder().addInterceptor{throw javax.net.ssl.SSLHandshakeException("fixture")}.build()).begin(info())
        assertFalse(assertThrows(AccessFailure::class.java){tls.awaitGrant()}.retryable);assertFalse(tls.usable)
    }
    @Test fun pendingApprovalCannotCreateDuplicateCollectorsAndCancelRejectsLateWork() {
        val entered=java.util.concurrent.CountDownLatch(1);val release=java.util.concurrent.CountDownLatch(1)
        var calls=0
        val attempt=CloudflareAccess(okhttp3.OkHttpClient.Builder().addInterceptor{
            calls++;entered.countDown();release.await(3,java.util.concurrent.TimeUnit.SECONDS);throw java.io.IOException("fixture")
        }.build()).begin(info())
        val executor=java.util.concurrent.Executors.newSingleThreadExecutor()
        try{
            val task=executor.submit<AccessFailure>{assertThrows(AccessFailure::class.java){attempt.awaitGrant()}}
            assertTrue(entered.await(3,java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(assertThrows(AccessFailure::class.java){attempt.awaitGrant()}.retryable)
            assertEquals(1,calls);attempt.close();release.countDown();task.get(3,java.util.concurrent.TimeUnit.SECONDS)
            assertFalse(attempt.usable)
        }finally{release.countDown();attempt.close();executor.shutdownNow()}
    }
    @Test fun localNetworkGuidanceDoesNotClassifyPublicNamesByNumericPrefix() {
        listOf("10.0.2.2","192.168.1.4","172.16.3.2","localhost","printer.local","[::1]","fd00::1","fe80::1234").forEach{assertTrue(it,LocalServer.likely(it))}
        listOf("example.com","10.example.com","192.168.public.example","172.32.1.2","2001:4860::8888","8.8.8.8").forEach{assertFalse(it,LocalServer.likely(it))}
    }
}
