package com.routinefit.account

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class TokenLossGuardTest {
    private val original = StoredTokens("A0", "R0")

    private class Fixture(
        val server: FakeServer,
        val store: FakeTokenStore,
    ) {
        val client = createAuthenticatedClient(server.engine, BASE_URL, AccountSession(server.accountApi(), store))
    }

    /** `/accounts/me`는 A1·A3·A9만 받는다. 갱신 응답은 [refresh]가 정한다. */
    private fun fixture(
        store: FakeTokenStore = FakeTokenStore(original),
        refresh: suspend MockRequestHandleScope.(RecordedRequest) -> HttpResponseData,
    ): Fixture =
        Fixture(
            FakeServer { call ->
                when (call.path) {
                    ME -> if (call.authorization in setOf("Bearer A1", "Bearer A3", "Bearer A9")) me() else unauthorizedChallenge()
                    REFRESH -> refresh(call)
                    ANONYMOUS -> tokens("A9", "R9", HttpStatusCode.Created)
                    else -> error("예상하지 않은 요청 ${call.path}")
                }
            },
            store,
        )

    private suspend fun assertTransientFailureKeepsTokens(fixture: Fixture) {
        val response = fixture.client.get("accounts/me")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(original, fixture.store.tokens)
        assertEquals(0, fixture.server.calls(ANONYMOUS).size)
        assertEquals(listOf("R0"), fixture.server.calls(REFRESH).map { it.refreshTokenInBody() })
        assertEquals(listOf("Bearer A0"), fixture.server.calls(ME).map { it.authorization })
    }

    @Test
    fun networkErrorOnRefreshKeepsTokensAndDoesNotIssue() =
        runTest {
            assertTransientFailureKeepsTokens(fixture { throw IOException("연결 끊김") })
        }

    @Test
    fun serverErrorOnRefreshKeepsTokensAndDoesNotIssue() =
        runTest {
            assertTransientFailureKeepsTokens(fixture { respond("", HttpStatusCode.InternalServerError) })
        }

    @Test
    fun unauthorizedWithoutCodeOnRefreshKeepsTokensAndDoesNotIssue() =
        runTest {
            assertTransientFailureKeepsTokens(fixture { unauthorizedChallenge() })
        }

    @Test
    fun rejectedButStoreHoldsAnotherRefreshTokenRetriesWithItInsteadOfIssuing() =
        runTest {
            val store = FakeTokenStore(original)
            val fixture =
                fixture(store) { call ->
                    when (call.refreshTokenInBody()) {
                        "R0" -> {
                            // 이 갱신이 오가는 사이 다른 쪽이 먼저 갱신해 저장소를 바꿨다
                            store.replaceFromOutside(StoredTokens("A2", "R2"))
                            invalidRefreshToken()
                        }

                        "R2" -> {
                            tokens("A3", "R3")
                        }

                        else -> {
                            invalidRefreshToken()
                        }
                    }
                }

            val response = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(listOf("R0", "R2"), fixture.server.calls(REFRESH).map { it.refreshTokenInBody() })
            assertEquals(0, fixture.server.calls(ANONYMOUS).size)
            assertEquals(StoredTokens("A3", "R3"), store.tokens)
            assertEquals(listOf("Bearer A0", "Bearer A3"), fixture.server.calls(ME).map { it.authorization })
        }

    @Test
    fun retryWithStoredRefreshTokenRejectedAgainWhileStoreStillHoldsItIssuesOnce() =
        runTest {
            val store = FakeTokenStore(original)
            val fixture =
                fixture(store) { call ->
                    if (call.refreshTokenInBody() == "R0") store.replaceFromOutside(StoredTokens("A2", "R2"))
                    invalidRefreshToken()
                }

            val response = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(listOf("R0", "R2"), fixture.server.calls(REFRESH).map { it.refreshTokenInBody() })
            assertEquals(1, fixture.server.calls(ANONYMOUS).size)
            assertEquals(StoredTokens("A9", "R9"), store.tokens)
            assertEquals(listOf("Bearer A0", "Bearer A9"), fixture.server.calls(ME).map { it.authorization })
        }

    @Test
    fun retryRejectedAgainAfterAThirdWriterReplacedStoreGivesUpWithoutIssuing() =
        runTest {
            val store = FakeTokenStore(original)
            val fixture =
                fixture(store) { call ->
                    when (call.refreshTokenInBody()) {
                        "R0" -> store.replaceFromOutside(StoredTokens("A2", "R2"))

                        // 두 번째 거절을 확인하기 전에 또 다른 쪽이 저장소를 바꿨다
                        "R2" -> store.replaceFromOutside(StoredTokens("A3", "R3"))
                    }
                    invalidRefreshToken()
                }

            val response = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals(listOf("R0", "R2"), fixture.server.calls(REFRESH).map { it.refreshTokenInBody() })
            assertEquals(0, fixture.server.calls(ANONYMOUS).size)
            assertEquals(StoredTokens("A3", "R3"), store.tokens)
            assertEquals(listOf("Bearer A0"), fixture.server.calls(ME).map { it.authorization })
        }

    @Test
    fun rejectedWithSameStoredRefreshTokenIssuesNewAnonymousAccount() =
        runTest {
            val fixture = fixture { invalidRefreshToken() }

            val response = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(1, fixture.server.calls(ANONYMOUS).size)
            assertEquals(StoredTokens("A9", "R9"), fixture.store.tokens)
            assertEquals(listOf("Bearer A0", "Bearer A9"), fixture.server.calls(ME).map { it.authorization })
        }

    @Test
    fun failedWriteAfterRefreshDoesNotUseNewTokenAndNextRefreshSendsOldRefreshToken() =
        runTest {
            val store = FakeTokenStore(original).apply { failWrites = true }
            val fixture = fixture(store) { tokens("A1", "R1") }

            val first = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.Unauthorized, first.status)
            assertEquals(listOf("Bearer A0"), fixture.server.calls(ME).map { it.authorization })
            assertEquals(original, store.tokens)

            store.failWrites = false
            val second = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.OK, second.status)
            assertEquals(listOf("R0", "R0"), fixture.server.calls(REFRESH).map { it.refreshTokenInBody() })
            assertEquals(listOf("Bearer A0", "Bearer A0", "Bearer A1"), fixture.server.calls(ME).map { it.authorization })
            assertEquals(StoredTokens("A1", "R1"), store.tokens)
        }

    @Test
    fun failedWriteAfterIssuingDoesNotUseNewTokenAndKeepsStore() =
        runTest {
            val store = FakeTokenStore(original).apply { failWrites = true }
            val fixture = fixture(store) { invalidRefreshToken() }

            val response = fixture.client.get("accounts/me")

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals(1, fixture.server.calls(ANONYMOUS).size)
            assertEquals(listOf("Bearer A0"), fixture.server.calls(ME).map { it.authorization })
            assertEquals(original, store.tokens)
        }
}
