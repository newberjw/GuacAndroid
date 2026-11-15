package dev.guacandroid

import org.json.JSONObject

/** Bound recursion before Android's JSONTokener builds objects from a network peer. */
internal fun networkObject(text: String): JSONObject {
    var depth = 0
    var quoted = false
    var escaped = false
    for (c in text) {
        if (quoted) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> quoted = false
            }
        } else when (c) {
            '"' -> quoted = true
            '{', '[' -> require(++depth <= 144) { "JSON nesting limit exceeded" }
            '}', ']' -> require(--depth >= 0) { "Malformed JSON" }
            // Android also accepts comments and single-quoted strings. Those aren't JSON
            // and would allow its parser and the depth check to disagree on delimiters.
            '/', '#', '\'' -> throw IllegalArgumentException("Malformed JSON")
        }
    }
    require(!quoted && depth == 0) { "Incomplete JSON" }
    return JSONObject(text)
}
