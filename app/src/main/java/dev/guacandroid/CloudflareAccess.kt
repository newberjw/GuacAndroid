package dev.guacandroid

import com.iwebpp.crypto.TweetNaclFast
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import java.util.concurrent.TimeUnit

/** Provider-specific browser authentication; no browser cookies, WebView bridge or IdP credentials. */
class AccessFailure(message: String, val reauthenticate:Boolean=false, val retryable:Boolean=false) : IOException(message)

class AccessInfo(val server: ServerAddress, val domain: String, val audience: String, val keys: JSONObject)

/** Only an application-scoped token is retained, never the organization's SSO token. */
class AccessGrant(private val server: ServerAddress, token: String, private val expires: Long) : Closeable {
    @Volatile private var token: String? = token
    fun authorize(builder: Request.Builder): Request.Builder {
        if (!inScope(server.url, builder.build().url)) throw AccessFailure("Cloudflare authorization cannot be sent to a different server or deployment path.")
        val current = token ?: throw AccessFailure("Cloudflare sign-in was cleared. Sign in again.",true)
        if (System.currentTimeMillis()/1000 >= expires - 5) throw AccessFailure("Cloudflare sign-in expired. Sign in again.",true)
        return builder.header("cf-access-token", current)
    }
    override fun close() { token = null }
    internal fun forStorage():String {
        if(System.currentTimeMillis()/1000>=expires-5)throw AccessFailure("Cloudflare sign-in expired.")
        return token ?: throw AccessFailure("Cloudflare sign-in was cleared.")
    }
    override fun toString() = "AccessGrant(redacted)"
    companion object {
        internal fun inScope(base: HttpUrl, target: HttpUrl) = base.isHttps && target.isHttps &&
            base.host == target.host && base.port == target.port && target.encodedPath.startsWith(base.encodedPath)
    }
}

/** Strict RS256 verification matching cloudflared 2026.9.3; no algorithm negotiation or remote key URLs. */
internal object AccessJwt {
    private fun parts(raw: String): List<String> {
        if (raw.length !in 16..65536) throw AccessFailure("Cloudflare returned an invalid signed response.")
        return raw.split('.').also { if(it.size != 3 || it.any { p -> !p.matches(Regex("[A-Za-z0-9_-]+")) }) throw AccessFailure("Cloudflare returned an invalid signed response.") }
    }
    fun payload(raw: String) = networkObject(String(Base64.getUrlDecoder().decode(parts(raw)[1]), Charsets.UTF_8))
    fun domain(value: String): String {
        val host = value.lowercase()
        if (!host.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.cloudflareaccess\\.com")))
            throw AccessFailure("This Cloudflare authentication domain is not supported.")
        return host
    }
    fun verify(raw: String, jwks: JSONObject): JSONObject {
        try {
            val p = parts(raw)
            val header = networkObject(String(Base64.getUrlDecoder().decode(p[0]), Charsets.UTF_8))
            require(header.getString("alg") == "RS256" && !header.has("crit") && !header.has("b64"))
            val kid = header.getString("kid"); require(kid.length in 1..256)
            val keys = jwks.getJSONArray("keys"); require(keys.length() in 1..32)
            val candidates = (0 until keys.length()).map { keys.getJSONObject(it) }.filter { it.optString("kid") == kid }
            require(candidates.size == 1)
            val key = candidates.single()
            require(key.getString("kty") == "RSA" && key.optString("use", "sig") == "sig" && key.optString("alg", "RS256") == "RS256")
            val n = BigInteger(1, Base64.getUrlDecoder().decode(key.getString("n")))
            val e = BigInteger(1, Base64.getUrlDecoder().decode(key.getString("e")))
            require(n.bitLength() in 2048..8192 && e.bitLength() in 2..32 && e.testBit(0))
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, e))
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(publicKey); verifier.update("${p[0]}.${p[1]}".toByteArray(Charsets.US_ASCII))
            require(verifier.verify(Base64.getUrlDecoder().decode(p[2])))
            return payload(raw)
        } catch (_: Exception) { throw AccessFailure("Cloudflare's signed response could not be verified. No credentials were accepted.") }
    }
    fun metadata(raw: String, keys: JSONObject, server: ServerAddress, domain: String, now: Long): AccessInfo {
        val claims = verify(raw, keys)
        if (claims.optString("type") != "match" || !claims.optString("hostname").equals(server.url.host, true) ||
            claims.optString("auth_domain").lowercase() != domain || claims.optString("aud").isBlank() ||
            claims.optLong("iat") !in (now-86400)..(now+300))
            throw AccessFailure("Cloudflare's signed application metadata does not match this server.")
        return AccessInfo(server, domain, claims.getString("aud"), keys)
    }
    fun grant(raw: String, info: AccessInfo, now: Long): AccessGrant {
        val claims = verify(raw, info.keys)
        val audience = when(val aud = claims.opt("aud")) {
            is String -> listOf(aud)
            is org.json.JSONArray -> (0 until aud.length()).map { aud.getString(it) }
            else -> emptyList()
        }
        val expiry = claims.optLong("exp")
        if (info.audience !in audience || claims.optString("iss").trimEnd('/') != "https://${info.domain}" ||
            claims.optString("type") != "app" || expiry <= now+5 || claims.optLong("nbf") > now+60 ||
            claims.optLong("iat") > now+300)
            throw AccessFailure("Cloudflare returned a token for a different application or an expired session.")
        return AccessGrant(info.server, raw, expiry)
    }
}

class CloudflareAccess(internal val http:OkHttpClient = defaultHttp(),
    internal val clock:()->Long=android.os.SystemClock::elapsedRealtimeNanos, internal val pollPause:()->Unit={Thread.sleep(500)}) {

    // Idempotent metadata/key reads may reuse a socket the server has already closed.
    // Keep redirect/TLS policy and the call deadline; do not apply replay to token transfer.
    private val metadataHttp=http.newBuilder().retryOnConnectionFailure(true).build()
    fun discover(server: ServerAddress): AccessInfo? {
        if (!server.url.isHttps) return null
        val request = Request.Builder().url(server.url).head().header("cf-access-metadata-request", "true").build()
        val raw = metadataHttp.newCall(request).execute().use { response ->
            response.header("cf-access-metadata") ?: run {
                if (response.code in 300..399) throw AccessFailure("This address redirects before Guacamole. Use its final base URL; this version supports the Cloudflare Access browser gateway.")
                if (!response.isSuccessful && response.code != 405) throw AccessFailure("The server access check failed (HTTP ${response.code}).")
                return null
            }
        }
        // Unverified data can only choose a validated Cloudflare team hostname, never a general URL.
        val domain = AccessJwt.domain(AccessJwt.payload(raw).getString("auth_domain"))
        val keys = fetchKeys(domain)
        return AccessJwt.metadata(raw, keys, server, domain, System.currentTimeMillis()/1000)
    }
    internal fun fetchKeys(domain: String): JSONObject = metadataHttp.newCall(Request.Builder()
        .url("https://${AccessJwt.domain(domain)}/cdn-cgi/access/certs").build()).execute().use {
        if(it.code != 200) throw AccessFailure("Cloudflare signing keys could not be retrieved.")
        networkObject(readLimited(it, 1024*1024))
    }
    fun begin(info: AccessInfo) = AccessAttempt(this, info)
    companion object {
        private fun defaultHttp() = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS).retryOnConnectionFailure(false).build()
        internal fun readLimited(response: Response, limit: Int): String {
            val source = response.body?.source() ?: throw AccessFailure("Cloudflare returned an empty response.")
            source.request(limit.toLong()+1)
            if(source.buffer.size > limit) throw AccessFailure("Cloudflare response exceeded the size limit.")
            return source.readUtf8()
        }
    }
}

/** A fresh, cancellable cryptographic transfer for each explicit browser sign-in attempt. */
class AccessAttempt(private val provider: CloudflareAccess, private val info: AccessInfo) : Closeable {
    private val pair = TweetNaclFast.Box.keyPair()
    private val publicKey = Base64.getUrlEncoder().encodeToString(pair.publicKey)
    @Volatile private var cancelled = false
    @Volatile private var call: Call? = null
    private val deadline=provider.clock()+TimeUnit.MINUTES.toNanos(5)
    private val collecting=java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var polls=0
    val usable get()=!cancelled && provider.clock()<deadline && polls<10
    val browserUrl: String = browserUrl(info.server.url, info.audience, publicKey).toString()
    fun awaitGrant(): AccessGrant {
        if(!collecting.compareAndSet(false,true))throw AccessFailure("The active browser request is already being checked.",retryable=true)
        val client = provider.http.newBuilder().callTimeout(65, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
        var phase = "waiting for the browser handoff"
        try {
            while(usable) {
                polls++
                val request = Request.Builder().url("https://login.cloudflareaccess.org/transfer/".toHttpUrl().newBuilder().addPathSegment(publicKey).build()).build()
                val active = client.newCall(request); call = active
                active.timeout().timeout((deadline-provider.clock()).coerceIn(1,TimeUnit.SECONDS.toNanos(65)),TimeUnit.NANOSECONDS)
                if(cancelled) active.cancel()
                active.execute().use { response ->
                    if(cancelled) throw AccessFailure("Cloudflare sign-in was cancelled.")
                    if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid", "Cloudflare transfer response http=${response.code}")
                    if(response.code == 200) {
                        phase = "decrypting the browser handoff"
                        val encrypted = Base64.getDecoder().decode(CloudflareAccess.readLimited(response, 256*1024).trim())
                        val sender = Base64.getUrlDecoder().decode(response.header("service-public-key") ?: "")
                        val decoded = decrypt(encrypted, sender, pair.secretKey)
                        val json = try { networkObject(String(decoded, Charsets.UTF_8)) } finally { decoded.fill(0) }
                        val token = json.getString("app_token") // Ignore org_token: never store or use organization-wide authorization.
                        phase = "verifying the application token"
                        val refreshed = AccessInfo(info.server, info.domain, info.audience, provider.fetchKeys(info.domain))
                        if(cancelled || provider.clock()>=deadline)throw AccessFailure("This browser request expired or was cancelled. Begin a fresh request.")
                        return AccessJwt.grant(token, refreshed, System.currentTimeMillis()/1000).also {
                            close()
                            if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid", "Cloudflare application authorization verified")
                        }
                    }
                    if(response.code !in setOf(204, 404, 408)) throw AccessFailure("Cloudflare sign-in transfer failed (HTTP ${response.code}).")
                }
                if(cancelled) throw AccessFailure("Cloudflare sign-in was cancelled.")
                provider.pollPause()
            }
            throw AccessFailure("Cloudflare sign-in timed out. Return to the app and try again.")
        } catch(e: Exception) {
            // Fixed phase and class names only: exception messages/URLs may contain sensitive transfer identifiers.
            val reason = when {
                e.message?.contains("reset", true) == true -> "connection_reset"
                e.message?.contains("closed", true) == true -> "socket_closed"
                e.message?.contains("unreachable", true) == true -> "network_unreachable"
                e.message?.contains("permitted", true) == true -> "network_not_permitted"
                else -> "unspecified"
            }
            if(BuildConfig.DEBUG) android.util.Log.w("GuacAndroid", "Cloudflare transfer failed phase=$phase type=${e.javaClass.simpleName} cause=${e.cause?.javaClass?.simpleName ?: "none"} reason=$reason")
            val retry=usable && e is IOException && e !is AccessFailure && e !is javax.net.ssl.SSLException
            if(!retry)close()
            if(e is AccessFailure) throw e
            throw AccessFailure(if(retry)"The browser handoff could not be reached. Check your connection, then check this request again."
                else "Cloudflare sign-in failed while $phase. Begin a fresh request.",retryable=retry)
        } finally { call=null;collecting.set(false) }
    }
    override fun close() { cancelled = true; call?.cancel(); pair.secretKey.fill(0) }
    override fun toString() = "AccessAttempt(redacted)"
    companion object {
        internal fun browserUrl(base: HttpUrl, audience: String, key: String): HttpUrl {
            require(base.isHttps)
            val redirect = base.newBuilder().addQueryParameter("token", key).addQueryParameter("aud", audience).build()
            return base.newBuilder().encodedPath("/cdn-cgi/access/cli").addQueryParameter("token", key)
                .addQueryParameter("aud", audience).addQueryParameter("redirect_url", redirect.toString())
                .addQueryParameter("send_org_token", "true").addQueryParameter("edge_token_transfer", "true").build()
        }
        internal fun decrypt(data: ByteArray, sender: ByteArray, secret: ByteArray): ByteArray {
            if(data.size < 40 || sender.size != 32 || secret.size != 32) throw AccessFailure("Cloudflare returned an invalid encrypted transfer.")
            return TweetNaclFast.Box(sender, secret).open(data.copyOfRange(24, data.size), data.copyOfRange(0,24))
                ?: throw AccessFailure("Cloudflare's encrypted transfer could not be authenticated.")
        }
    }
}
