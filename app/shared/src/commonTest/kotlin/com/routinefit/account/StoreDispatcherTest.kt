package com.routinefit.account

import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runTest
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 저장소 입출력이 호출한 스레드가 아니라 [AccountSession]에 준 디스패처에서 도는지 본다. */
class StoreDispatcherTest {
    /** [Dispatchers.Default]로 넘기되, 실행하는 동안 [running]을 켠다. 이 디스패처는 저장소 호출만 쓴다. */
    private class FlaggingDispatcher : CoroutineDispatcher() {
        @Volatile
        var running = false
            private set

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            Dispatchers.Default.dispatch(context) {
                running = true
                try {
                    block.run()
                } finally {
                    running = false
                }
            }
        }
    }

    /** 호출마다 그때 [dispatcher]가 실행 중이었는지 기록한다. */
    private class RecordingStore(
        private val dispatcher: FlaggingDispatcher,
        initial: StoredTokens? = null,
    ) : TokenStore {
        private val delegate = FakeTokenStore(initial)
        val calls = mutableListOf<Pair<String, Boolean>>()

        override fun read(): StoredTokens? {
            calls += "read" to dispatcher.running
            return delegate.read()
        }

        override fun write(tokens: StoredTokens) {
            calls += "write" to dispatcher.running
            delegate.write(tokens)
        }
    }

    @Test
    fun ensureAccountReadsAndWritesOnStoreDispatcher() =
        runTest {
            val server = FakeServer { tokens("A1", "R1", HttpStatusCode.Created) }
            val dispatcher = FlaggingDispatcher()
            val store = RecordingStore(dispatcher)

            AccountSession(server.accountApi(), store, dispatcher).ensureAccount()

            assertEquals(listOf("read" to true, "write" to true), store.calls)
        }

    @Test
    fun authenticatedClientLoadsTokensOnStoreDispatcher() =
        runTest {
            val server = FakeServer { me() }
            val dispatcher = FlaggingDispatcher()
            val store = RecordingStore(dispatcher, StoredTokens("A0", "R0"))
            val client = createAuthenticatedClient(server.engine, BASE_URL, AccountSession(server.accountApi(), store, dispatcher))

            client.get("accounts/me")

            assertEquals("Bearer A0", server.calls(ME).single().authorization)
            assertTrue(store.calls.isNotEmpty())
            assertTrue(store.calls.all { (_, onDispatcher) -> onDispatcher }, "디스패처 밖 저장소 호출: ${store.calls}")
        }
}
