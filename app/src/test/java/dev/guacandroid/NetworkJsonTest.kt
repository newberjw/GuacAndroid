package dev.guacandroid

import org.junit.Assert.*
import org.junit.Test

class NetworkJsonTest {
    @Test fun nestedPeerInputIsRejectedBeforeParsing() {
        for (text in listOf("[".repeat(10000) + "]".repeat(10000), "{/* \" */'fake':[]}")) {
            assertThrows(IllegalArgumentException::class.java) { networkObject(text) }
        }
    }
    @Test fun delimitersAndEscapesInsideTextDoNotConsumeDepthBudget() {
        val name = "]".repeat(300) + "\\\" /# ["
        val json = org.json.JSONObject().put("name",name)
        assertEquals(name,networkObject(json.toString()).getString("name"))
    }
}
