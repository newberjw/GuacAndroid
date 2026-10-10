package dev.guacandroid

import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** All version-sensitive Guacamole 1.6.0 REST and tunnel URL conventions live here. */
class ServerAddress private constructor(val url: HttpUrl) {
    fun endpoint(vararg parts: String): HttpUrl = url.newBuilder().apply {
        parts.forEach { addPathSegment(it) }
    }.build()
    override fun toString() = url.toString()
    companion object {
        fun parse(input: String, debug: Boolean = false): ServerAddress {
            val value = input.trim()
            require(value.startsWith("https://", true) || value.startsWith("http://", true)) {
                "Enter a full HTTPS base URL, including the deployment path if needed."
            }
            val url = value.toHttpUrlOrNull() ?: error("Invalid server URL.")
            require(url.username.isEmpty() && url.password.isEmpty()) { "Do not put credentials in the URL." }
            require(url.query == null && url.fragment == null) { "Use the base URL without a query or # fragment." }
            require(url.isHttps || (debug && url.host == "10.0.2.2")) {
                if (debug) "HTTPS is required; emulator HTTP testing is limited to the host alias." else "HTTPS is required. Use a trusted certificate and your server's HTTPS base URL."
            }
            val normalized = url.newBuilder().encodedPath(url.encodedPath.trimEnd('/') + "/").build()
            return ServerAddress(normalized)
        }
    }
}

// Deliberately not a data class: toString() must never print authentication tokens.
class LoginSession(val server: ServerAddress, val token: String, val username: String, val sources: List<String>, val access: AccessGrant? = null) {
    override fun toString() = "LoginSession(redacted)"
}
data class RemoteConnection(val source: String, val id: String, val name: String, val protocol: String, val type: String = "c")
data class ConnectionFolder(val source: String, val id: String, val name: String, val groups: List<ConnectionFolder>, val connections: List<RemoteConnection>)
data class CredentialField(val name: String, val type: String)
class ApiFailure(val safeMessage: String, val status: Int = 0, val kind: String = "", val expected: List<CredentialField> = emptyList()) : IOException(safeMessage)

object SessionFailure {
    fun invalidates(error: Throwable) = (error is AccessFailure && error.reauthenticate) ||
        (error is ApiFailure && error.kind in setOf("ACCESS_GATEWAY","SESSION_EXPIRED"))
}

object GuacamoleJson {
    fun login(server: ServerAddress, json: JSONObject): LoginSession {
        val token = json.getString("authToken")
        require(token.isNotBlank()) { "The server returned an empty authentication token." }
        val sources = json.getJSONArray("availableDataSources").strings().distinct()
        return LoginSession(server, token, json.getString("username"), sources)
    }
    fun folder(source: String, json: JSONObject, depth: Int = 0): ConnectionFolder {
        require(depth < 64) { "Connection folders are nested too deeply." }
        return ConnectionFolder(source, json.getString("identifier"), json.optString("name", "Connections"),
            json.optJSONArray("childConnectionGroups").objects().map { folder(source, it, depth + 1) },
            json.optJSONArray("childConnections").objects().map {
                RemoteConnection(source, it.getString("identifier"), it.getString("name"), it.optString("protocol"))
            })
    }
    fun failure(code: Int, json: JSONObject): ApiFailure {
        val kind = json.optString("type")
        val fields = json.optJSONArray("expected").objects().map {
            CredentialField(it.optString("name").take(100), it.optString("type").take(60))
        }
        val detail = when (kind) {
            "INSUFFICIENT_CREDENTIALS" -> "The server requires additional authentication. This version supports username/password only."
            "INVALID_CREDENTIALS" -> "Sign-in was rejected. Check your Guacamole username and password."
            "PERMISSION_DENIED" -> "Permission denied or session expired. Sign in again if needed."
            "NOT_FOUND" -> "Guacamole resource not found. Check the base URL and connection permissions."
            else -> "Guacamole request failed (HTTP $code)."
        }
        // Preserve verified challenge names/types without rendering arbitrary server messages or secret values.
        return ApiFailure(detail, code, kind, fields)
    }
    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}

class GuacamoleApi(val http: OkHttpClient = defaultHttp()) {
    companion object { private fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS).retryOnConnectionFailure(false).build() }

    fun login(server: ServerAddress, username: String, password: String, access: AccessGrant? = null): LoginSession {
        val body = FormBody.Builder().add("username", username).add("password", password).build()
        val url = server.endpoint("api", "tokens")
        val builder = Request.Builder().url(url).post(body)
        access?.authorize(builder, url)
        val auth = GuacamoleJson.login(server, request(builder.build()))
        return LoginSession(auth.server, auth.token, auth.username, auth.sources, access)
    }
    fun authorize(session: LoginSession, builder: Request.Builder): Request.Builder {
        session.access?.authorize(builder, builder.build().url)
        return builder
    }
    fun tree(session: LoginSession, source: String): ConnectionFolder {
        require(source in session.sources)
        val url = session.server.endpoint("api", "session", "data", source, "connectionGroups", "ROOT", "tree")
            .newBuilder().addQueryParameter("token", session.token).build()
        return GuacamoleJson.folder(source, request(authorize(session, Request.Builder().url(url)).build()))
    }
    /** Stock 1.6.0 SessionResource @HEAD checks token validity without connection permissions. */
    fun validateSession(session: LoginSession) {
        val url=session.server.endpoint("api","session").newBuilder().addQueryParameter("token",session.token).build()
        validateSession(authorize(session,Request.Builder().url(url).head()).build())
    }
    internal fun validateSession(request:Request) {
        http.newCall(request).execute().use {response->
            if(response.isSuccessful)return
            val json=response.header("Content-Type")?.substringBefore(';')?.trim()=="application/json"
            if(request.header("cf-access-token")!=null && (response.code in 300..399 || (response.code in setOf(401,403)&&!json)))
                throw ApiFailure("Cloudflare authorization expired or was revoked.",response.code,"ACCESS_GATEWAY")
            if(response.code in setOf(401,403)&&json)
                throw ApiFailure("Your Guacamole sign-in expired or was rejected.",response.code,"SESSION_EXPIRED")
            throw ApiFailure("Server sign-in could not be verified (HTTP ${response.code}).",response.code)
        }
    }
    fun logout(session: LoginSession) {
        http.newCall(authorize(session, Request.Builder().url(session.server.endpoint("api", "tokens", session.token)).delete()).build()).execute().use {
            if (!it.isSuccessful && it.code != 404) throw ApiFailure("Local session cleared; server token revocation could not be confirmed.", it.code)
        }
    }
    fun tunnelUrl(session: LoginSession, connection: RemoteConnection, width: Int, height: Int, dpi: Int, audio:List<String> = emptyList()): HttpUrl {
        require(connection.source in session.sources)
        return session.server.endpoint("websocket-tunnel").newBuilder()
            .addQueryParameter("token", session.token)
            .addQueryParameter("GUAC_DATA_SOURCE", connection.source)
            .addQueryParameter("GUAC_ID", connection.id)
            .addQueryParameter("GUAC_TYPE", connection.type)
            .addQueryParameter("GUAC_WIDTH", width.coerceIn(320, 4096).toString())
            .addQueryParameter("GUAC_HEIGHT", height.coerceIn(240, 4096).toString())
            .addQueryParameter("GUAC_DPI", dpi.coerceIn(96, 300).toString())
            .addQueryParameter("GUAC_TIMEZONE", java.util.TimeZone.getDefault().id)
            .addQueryParameter("GUAC_IMAGE", "image/png")
            .addQueryParameter("GUAC_IMAGE", "image/jpeg")
            .addQueryParameter("GUAC_IMAGE", "image/webp")
            .apply {audio.distinct().filter{it in setOf("audio/L8","audio/L16")}.forEach{addQueryParameter("GUAC_AUDIO",it)}}.build()
    }
    internal fun request(request: Request): JSONObject {
        http.newCall(request).execute().use { response ->
            if(request.header("cf-access-token")!=null && (response.code in 300..399 || (response.code in setOf(401,403)&&response.body?.contentType()?.subtype!="json")))
                throw ApiFailure("Cloudflare authorization expired or was revoked. Continue in your browser to sign in again.",response.code,"ACCESS_GATEWAY")
            if (response.code in 300..399) throw ApiFailure("The server redirected this request. Cloudflare sign-in may have expired: return to servers and connect again. Other sign-in gateways require separate support.", response.code)
            val mime = response.body?.contentType()
            if (mime?.subtype != "json") throw ApiFailure("Expected Guacamole JSON but received a web page or another format. Check the deployment path or sign-in gateway.", response.code)
            val body = response.body ?: throw ApiFailure("The server returned an empty response.")
            if (body.contentLength() > 4 * 1024 * 1024) throw ApiFailure("Server response is too large.")
            val text = run {
                val source = body.source()
                source.request(4L * 1024 * 1024 + 1)
                if (source.buffer.size > 4L * 1024 * 1024) throw ApiFailure("Server response is too large.")
                source.readUtf8()
            }
            val json = try { JSONObject(text) } catch (_: Exception) { throw ApiFailure("The server returned malformed JSON.", response.code) }
            if (!response.isSuccessful) throw GuacamoleJson.failure(response.code, json)
            return json
        }
    }
}

fun safeError(error: Throwable): String = when (error) {
    is AccessFailure -> error.message ?: "Cloudflare sign-in failed. Try again."
    is ApiFailure -> error.safeMessage + if (error.expected.isEmpty()) "" else "\nRequested fields: " + error.expected.joinToString { "${it.name} (${it.type})" }
    is javax.net.ssl.SSLException -> "TLS certificate validation failed. Use the correct HTTPS hostname and a trusted certificate."
    is java.net.UnknownHostException -> "Server hostname could not be resolved."
    is java.net.SocketTimeoutException, is java.io.InterruptedIOException -> "The server did not respond in time."
    is IOException -> "Could not reach the server. Check its address and network availability."
    else -> "The server response could not be used. Check compatibility and try again."
}
