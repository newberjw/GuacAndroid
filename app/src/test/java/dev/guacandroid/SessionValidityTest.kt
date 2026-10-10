package dev.guacandroid

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class SessionValidityTest {
    @Test fun forbiddenConnectionIsNotAutomaticallyLogout() {
        assertFalse(SessionFailure.invalidates(ApiFailure("denied",403,"PERMISSION_DENIED")))
        assertFalse(SessionFailure.invalidates(java.io.IOException("offline")))
        assertTrue(SessionFailure.invalidates(ApiFailure("expired",403,"SESSION_EXPIRED")))
        assertTrue(SessionFailure.invalidates(AccessFailure("expired",true)))
    }
    @Test fun stockHeadAllowsValidSessionAndIdentifiesExpiredSession() {
        MockWebServer().use {server->
            val request=Request.Builder().url(server.url("/deployment/api/session?token=fixture-only")).head().build()
            server.enqueue(MockResponse().setResponseCode(200))
            GuacamoleApi().validateSession(request)
            assertEquals("HEAD",server.takeRequest().method)
            server.enqueue(MockResponse().setResponseCode(403).setHeader("Content-Type","application/json"))
            val failure=assertThrows(ApiFailure::class.java){GuacamoleApi().validateSession(request)}
            assertEquals("SESSION_EXPIRED",failure.kind)
        }
    }
    @Test fun gatewayRedirectNeverForwardsAuthorization() {
        MockWebServer().use {server->MockWebServer().use {other->
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location",other.url("/login")))
            val request=Request.Builder().url(server.url("/api/session")).header("cf-access-token","fixture-only").head().build()
            assertEquals("ACCESS_GATEWAY",assertThrows(ApiFailure::class.java){GuacamoleApi().validateSession(request)}.kind)
            assertEquals(0,other.requestCount)
        }}
    }
    @Test fun unsupportedProbeDoesNotDiscardAuthentication() {
        MockWebServer().use {server->
            server.enqueue(MockResponse().setResponseCode(405))
            val error=assertThrows(ApiFailure::class.java){GuacamoleApi().validateSession(Request.Builder().url(server.url("/api/session")).head().build())}
            assertFalse(SessionFailure.invalidates(error))
        }
    }
}
