package com.routinefit.account

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthenticatedClientTest {
    @Test
    fun attachesStoredAccessTokenThenRefreshesOn401AndRetriesWithNewToken() =
        runTest {
            val server =
                FakeServer { call ->
                    when (call.path) {
                        ME -> if (call.authorization == "Bearer A1") me() else unauthorizedChallenge()
                        REFRESH -> if (call.refreshTokenInBody() == "R0") tokens("A1", "R1") else invalidRefreshToken()
                        else -> error("예상하지 않은 요청 ${call.path}")
                    }
                }
            val store = FakeTokenStore(StoredTokens("A0", "R0"))
            val client = createAuthenticatedClient(server.engine, BASE_URL, store, AccountSession(server.accountApi(), store))

            val response = client.get("accounts/me")

            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.bodyAsText().contains("ANONYMOUS"))
            assertEquals(listOf("Bearer A0", "Bearer A1"), server.calls(ME).map { it.authorization })
            val refresh = server.calls(REFRESH).single()
            assertEquals(HttpMethod.Post, refresh.method)
            assertNull(refresh.authorization)
            assertEquals("R0", refresh.refreshTokenInBody())
            assertEquals(StoredTokens("A1", "R1"), store.tokens)
            assertEquals(0, server.calls(ANONYMOUS).size)
        }

    @Test
    fun followingRequestsUseTheRefreshedTokenWithoutAnotherRefresh() =
        runTest {
            val server =
                FakeServer { call ->
                    when (call.path) {
                        ME -> if (call.authorization == "Bearer A1") me() else unauthorizedChallenge()
                        REFRESH -> tokens("A1", "R1")
                        else -> error("예상하지 않은 요청 ${call.path}")
                    }
                }
            val store = FakeTokenStore(StoredTokens("A0", "R0"))
            val client = createAuthenticatedClient(server.engine, BASE_URL, store, AccountSession(server.accountApi(), store))

            client.get("accounts/me")
            val second = client.get("accounts/me")

            assertEquals(HttpStatusCode.OK, second.status)
            assertEquals(listOf("Bearer A0", "Bearer A1", "Bearer A1"), server.calls(ME).map { it.authorization })
            assertEquals(1, server.calls(REFRESH).size)
        }
}
