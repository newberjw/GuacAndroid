package dev.guacandroid

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.Request

class CompatibilityTest {
    @Test fun basePathAndPortArePreserved() {
        val address=ServerAddress.parse(" https://Example.com:8443/company/remote/// ")
        assertEquals("https://example.com:8443/company/remote/", address.toString())
        assertEquals("https://example.com:8443/company/remote/api/session/data/a%2Fb/connectionGroups/ROOT/tree", address.endpoint("api","session","data","a/b","connectionGroups","ROOT","tree").toString())
    }
    @Test fun insecureAndAmbiguousAddressesAreRejected() {
        listOf("example.com","ftp://example.com/","https://u:p@example.com/","https://example.com/?token=x","https://example.com/#/","http://example.com/").forEach {
            assertThrows(IllegalArgumentException::class.java){ServerAddress.parse(it,true)}
        }
        assertThrows(IllegalArgumentException::class.java){ServerAddress.parse("http://10.0.2.2:8080/")}
        assertEquals("http://10.0.2.2:8080/",ServerAddress.parse("http://10.0.2.2:8080",true).toString())
    }
    @Test fun loginRetainsEveryDataSource() {
        val auth=GuacamoleJson.login(ServerAddress.parse("https://example.com/"),JSONObject("""{"authToken":"test-token","username":"reader","dataSource":"ldap","availableDataSources":["ldap","postgresql"]}"""))
        assertEquals(listOf("ldap","postgresql"),auth.sources)
        assertFalse(auth.toString().contains("test-token"))
    }
    @Test fun treePreservesNamesIdentifiersAndGroups() {
        val tree=GuacamoleJson.folder("other-source",JSONObject("""{"identifier":"ROOT","name":"Root","childConnectionGroups":[{"identifier":"g1","name":"Engineering","childConnections":[{"identifier":"001","name":"Desktop α","protocol":"rdp"}]}]}"""))
        val c=tree.groups.single().connections.single()
        assertEquals("other-source",c.source);assertEquals("001",c.id);assertEquals("Desktop α",c.name)
    }
    @Test fun challengesKeepVerifiedFieldMetadata() {
        val error=GuacamoleJson.failure(403,JSONObject("""{"type":"INSUFFICIENT_CREDENTIALS","message":"not shown","expected":[{"name":"guac-totp","type":"PASSWORD"}]}"""))
        assertEquals(CredentialField("guac-totp","PASSWORD"),error.expected.single())
        assertTrue(safeError(error).contains("guac-totp"));assertFalse(safeError(error).contains("not shown"))
    }
    @Test fun tunnelUsesRealIdsAndEncodesToken() {
        val auth=LoginSession(ServerAddress.parse("https://example.com:8443/nested/"),"t &?","u",listOf("source/a"))
        val url=GuacamoleApi().tunnelUrl(auth,RemoteConnection("source/a","id?&","same name","rdp"),1024,768,120)
        assertEquals("/nested/websocket-tunnel",url.encodedPath)
        assertEquals("t &?",url.queryParameter("token"));assertEquals("id?&",url.queryParameter("GUAC_ID"))
        assertEquals("source/a",url.queryParameter("GUAC_DATA_SOURCE"))
    }
    @Test fun audioNegotiationIsAnExplicitFormatAllowlist() {
        val auth=LoginSession(ServerAddress.parse("https://example.com:8443/nested/"),"fixture-token","u",listOf("fixture"))
        val c=RemoteConnection("fixture","1","Fixture","rdp")
        assertTrue(GuacamoleApi().tunnelUrl(auth,c,1440,3168,96).queryParameterValues("GUAC_AUDIO").isEmpty())
        val url=GuacamoleApi().tunnelUrl(auth,c,1440,3168,96,listOf("audio/L16","audio/L8","audio/L16","not-supported"))
        assertEquals(listOf("audio/L16","audio/L8"),url.queryParameterValues("GUAC_AUDIO"))
        assertEquals("/nested/websocket-tunnel",url.encodedPath)
    }
    @Test fun redirectDoesNotForwardCredentials() {
        MockWebServer().use {server->MockWebServer().use {other->
            server.enqueue(MockResponse().setResponseCode(307).setHeader("Location",other.url("/steal")))
            val failure=assertThrows(ApiFailure::class.java){GuacamoleApi().request(Request.Builder().url(server.url("/api/tokens")).post(okhttp3.FormBody.Builder().add("password","fixture-only").build()).build())}
            assertEquals(307,failure.status);assertEquals(0,other.requestCount)
        }}
    }
    @Test fun unknownServerErrorsCannotEchoUntrustedTypeOrMessage() {
        val marker="synthetic-sensitive-marker"
        val error=GuacamoleJson.failure(500,JSONObject().put("type",marker).put("message",marker))
        assertFalse(safeError(error).contains(marker))
        assertTrue(safeError(error).contains("500"))
    }
    @Test fun htmlAndInvalidCredentialsAreClear() {
        MockWebServer().use {server->
            server.enqueue(MockResponse().setHeader("Content-Type","text/html").setBody("<html>Login</html>"))
            assertTrue(assertThrows(ApiFailure::class.java){GuacamoleApi().request(Request.Builder().url(server.url("/")).build())}.safeMessage.contains("web page"))
            server.enqueue(MockResponse().setResponseCode(403).setHeader("Content-Type","application/json").setBody("""{"type":"INVALID_CREDENTIALS"}"""))
            assertEquals("INVALID_CREDENTIALS",assertThrows(ApiFailure::class.java){GuacamoleApi().request(Request.Builder().url(server.url("/")).build())}.kind)
        }
    }
}
