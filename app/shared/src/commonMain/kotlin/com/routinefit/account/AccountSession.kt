package com.routinefit.account

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 익명 계정의 토큰 쌍을 발급·갱신해 [store]에 보관한다. 발급과 갱신은 같은 [Mutex]로 묶여 한 번에 하나만 돈다.
 *
 * 토큰을 버리는 조건은 하나뿐이다: `/auth/refresh`가 401 `INVALID_REFRESH_TOKEN`을 돌려주고, 저장소의 리프레시 토큰이
 * 방금 거절된 그 토큰일 때. 그 밖의 실패(네트워크 오류, 5xx, 시간 초과, 코드 없는 401)는 저장소를 그대로 둔다.
 * 받은 토큰은 [TokenStore.write]가 성공한 뒤에만 돌려준다.
 */
class AccountSession(
    private val api: AccountApi,
    private val store: TokenStore,
) {
    private val mutex = Mutex()

    /** 저장된 쌍이 있으면 그대로 돌려주고, 없으면 익명 계정을 발급해 저장한 뒤 돌려준다. 발급·저장 실패는 예외로 올린다. */
    suspend fun ensureAccount(): StoredTokens = mutex.withLock { store.read() ?: issueAndStore() }

    /**
     * 401을 받은 뒤 부른다. 새로 저장한 쌍을 돌려주고, 저장된 쌍을 바꾸지 못했으면 null을 돌려준다(예외를 던지지 않는다, 취소 제외).
     * 저장소가 비어 있으면 [ensureAccount]와 같은 발급 경로를 탄다.
     */
    suspend fun refreshAfterUnauthorized(): StoredTokens? =
        mutex.withLock {
            val stored = store.read() ?: return@withLock orNull { issueAndStore() }
            refreshFrom(stored.refreshToken)
        }

    private suspend fun refreshFrom(initial: String): StoredTokens? {
        var sent = initial
        repeat(MAX_REFRESH_ATTEMPTS) {
            when (val outcome = api.refresh(sent)) {
                is RefreshOutcome.Refreshed -> {
                    return orNull { outcome.tokens.also { store.write(it) } }
                }

                is RefreshOutcome.Failed -> {
                    return null
                }

                RefreshOutcome.Rejected -> {
                    val current = store.read()
                    if (current == null || current.refreshToken == sent) return orNull { issueAndStore() }
                    // 다른 쪽이 먼저 갱신해 저장소에 새 리프레시 토큰이 있다. 그것으로 한 번 더 갱신한다.
                    sent = current.refreshToken
                }
            }
        }
        return null
    }

    private suspend fun issueAndStore(): StoredTokens = api.createAnonymous().also { store.write(it) }

    private inline fun orNull(block: () -> StoredTokens): StoredTokens? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private companion object {
        /** 처음 보낸 리프레시 토큰 + 거절 뒤 저장소에서 다시 읽은 토큰 한 번. */
        const val MAX_REFRESH_ATTEMPTS = 2
    }
}
