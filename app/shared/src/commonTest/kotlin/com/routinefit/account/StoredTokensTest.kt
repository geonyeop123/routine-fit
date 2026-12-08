package com.routinefit.account

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class StoredTokensTest {
    @Test
    fun toStringHidesRawTokens() {
        val tokens = StoredTokens("raw-access", "raw-refresh")

        listOf(tokens.toString(), RefreshOutcome.Refreshed(tokens).toString()).forEach { text ->
            assertFalse("raw-access" in text || "raw-refresh" in text, text)
        }
    }

    @Test
    fun storedJsonWithUnknownFieldStillDecodes() {
        val json = """{"accessToken":"A1","refreshToken":"R1","addedLater":true}"""

        assertEquals(StoredTokens("A1", "R1"), StoredTokensJson.decodeFromString(StoredTokens.serializer(), json))
    }
}
