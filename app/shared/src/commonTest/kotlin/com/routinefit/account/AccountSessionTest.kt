package com.routinefit.account

import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountSessionTest {
    private val issued = StoredTokens("A1", "R1")

    private fun server(delayMillis: Long = 0) =
        FakeServer { call ->
            if (delayMillis > 0) delay(delayMillis)
            when (call.path) {
                ANONYMOUS -> tokens(issued.accessToken, issued.refreshToken, HttpStatusCode.Created)
                else -> error("예상하지 않은 요청 ${call.path}")
            }
        }

    @Test
    fun emptyStoreIssuesAnonymousAccountOnceAndStoresBothTokens() =
        runTest {
            val server = server()
            val store = FakeTokenStore()

            val result = AccountSession(server.accountApi(), store).ensureAccount()

            val calls = server.calls(ANONYMOUS)
            assertEquals(1, calls.size)
            assertEquals(HttpMethod.Post, calls.single().method)
            assertNull(calls.single().authorization)
            assertEquals(issued, store.tokens)
            assertEquals(issued, result)
        }

    @Test
    fun storedTokensSkipTheServer() =
        runTest {
            val server = server()
            val stored = StoredTokens("A0", "R0")
            val store = FakeTokenStore(stored)

            val result = AccountSession(server.accountApi(), store).ensureAccount()

            assertEquals(0, server.calls(ANONYMOUS).size)
            assertEquals(stored, store.tokens)
            assertEquals(stored, result)
        }

    @Test
    fun tenConcurrentCallsOnEmptyStoreIssueOnlyOnce() =
        runTest {
            val server = server(delayMillis = 200)
            val store = FakeTokenStore()
            val session = AccountSession(server.accountApi(), store)

            coroutineScope { repeat(10) { launch { session.ensureAccount() } } }

            assertEquals(1, server.calls(ANONYMOUS).size)
            assertEquals(issued, store.tokens)
        }
}
