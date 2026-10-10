package dev.guacandroid

import java.net.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.*
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    private fun api() = GuacamoleApi(GuacamoleApi().http.newBuilder()
        .proxy(Proxy.NO_PROXY)
        // The emulator host alias is not a host-PC loopback address. Redirect only this fixture's I/O.
        .addInterceptor { chain ->
            val request = chain.request()
            chain.proceed(request.newBuilder().url(request.url.newBuilder().host("127.0.0.1").build()).build())
        }.build())
    private fun auth(server: MockWebServer) = LoginSession(
        ServerAddress.parse("http://10.0.2.2:${server.port}/nested/", true),
        "fixture-token", "fixture-user", listOf("fixture-source"))

    @Test fun repeatedOpenAndCloseCannotCreateExtraTunnels() {
        MockWebServer().use { server ->
            val opened = CountDownLatch(1)
            val received = CountDownLatch(1)
            server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text == "4.sync,1.0;") received.countDown()
                }
                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, null) }
            }).setHeader("Sec-WebSocket-Protocol", "guacamole"))
            val transport = RemoteTransport(api(), auth(server), RemoteConnection("fixture-source", "42", "Test", "rdp")) { type, _, _ ->
                if (type == "open") opened.countDown()
            }
            try {
                transport.open(1024, 768, 96)
                transport.open(1024, 768, 96)
                assertTrue("WebSocket opened", opened.await(5, TimeUnit.SECONDS))
                transport.send("4.sync,1.0;")
                assertTrue("Transport delivered protocol bytes", received.await(5, TimeUnit.SECONDS))
                transport.close(); transport.close()
                transport.open(1024, 768, 96)
                assertNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                assertNull("Reconnect requires a new controller", server.takeRequest(250, TimeUnit.MILLISECONDS))
                assertEquals(1, server.requestCount)
            } finally { transport.close() }
        }
    }

    @Test fun logoutRevokesOnlyItsOwnTokenAtConfiguredBasePath() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            api().logout(auth(server))
            val request = server.takeRequest(1, TimeUnit.SECONDS)!!
            assertEquals("DELETE", request.method)
            assertEquals("/nested/api/tokens/fixture-token", request.path)
            assertEquals(1, server.requestCount)
        }
    }
}
