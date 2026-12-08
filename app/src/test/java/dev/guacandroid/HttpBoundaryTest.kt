package dev.guacandroid

import okhttp3.FormBody
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class HttpBoundaryTest {
    @Test fun accountRedirectDoesNotForwardCredentialsOrReplayPost() {
        MockWebServer().use { origin -> MockWebServer().use { other ->
            origin.start();other.start()
            origin.enqueue(MockResponse().setResponseCode(307).setHeader("Location",other.url("/capture")))
            val api=GuacamoleApi()
            val request=Request.Builder().url(origin.url("/api/tokens"))
                .post(FormBody.Builder().add("username","test-user").add("password","test-password").build()).build()
            assertThrows(ApiFailure::class.java){api.request(request)}
            assertEquals(1,origin.requestCount);assertEquals(0,other.requestCount)
            assertFalse(api.http.followRedirects);assertFalse(api.http.followSslRedirects)
            assertFalse(api.http.retryOnConnectionFailure)
            api.http.connectionPool.evictAll();api.http.dispatcher.executorService.shutdown()
        }}
    }
    @Test fun malformedOversizedAndDeepResponsesAreRejectedWithoutEchoingContent() {
        MockWebServer().use { peer ->
            peer.start();val api=GuacamoleApi()
            val secretMarker="synthetic-do-not-echo"
            val payloads=listOf("<html>$secretMarker</html>","{".repeat(180)+secretMarker,
                " ".repeat(4*1024*1024+1))
            for(payload in payloads){
                peer.enqueue(MockResponse().setHeader("Content-Type","application/json").setBody(payload))
                val failure=assertThrows(ApiFailure::class.java){api.request(Request.Builder().url(peer.url("/api/tokens")).build())}
                assertFalse(failure.safeMessage.contains(secretMarker))
            }
            api.http.connectionPool.evictAll();api.http.dispatcher.executorService.shutdown()
        }
    }
}
