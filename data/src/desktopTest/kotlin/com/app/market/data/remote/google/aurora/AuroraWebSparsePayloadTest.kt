package com.app.market.data.remote.google.aurora

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class AuroraWebSparsePayloadTest {
    @Test
    fun readsSparseWebPayloadFieldsByNumericIndex() {
        val payload = Json.parseToJsonElement("""{"177":["Play summary"]}""")

        assertEquals("Play summary", payload.digString(177, 0))
    }
}
