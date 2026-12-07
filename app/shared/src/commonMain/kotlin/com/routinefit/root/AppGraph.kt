package com.routinefit.root

import com.routinefit.account.AccountApi
import com.routinefit.account.AccountSession
import com.routinefit.account.TokenStore
import com.routinefit.account.createAuthenticatedClient
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout

/**
 * 앱 객체를 조립한다. 플랫폼 진입점이 서버 주소, HTTP 엔진, 토큰 저장소를 만들어 넘긴다.
 *
 * 두 클라이언트는 [engine]을 함께 쓴다. 엔진 수명은 이 그래프를 만든 쪽이 관리한다.
 * [accountSession]은 네트워크 호출 동안 Mutex를 잡고 있으므로 두 클라이언트 모두 요청 시간 초과를 둔다.
 */
class AppGraph(
    baseUrl: String,
    engine: HttpClientEngine,
    store: TokenStore,
) {
    private val unauthenticatedClient: HttpClient = HttpClient(engine) { requestTimeout() }

    val accountSession: AccountSession = AccountSession(AccountApi(unauthenticatedClient, baseUrl), store)

    /** 우리 서버 API 전용. 모든 요청에 액세스 토큰을 붙이므로 다른 주소에 쓰지 않는다. */
    val authenticatedClient: HttpClient =
        createAuthenticatedClient(engine, baseUrl, store, accountSession) { requestTimeout() }
}

private const val REQUEST_TIMEOUT_MILLIS = 30_000L

private fun HttpClientConfig<*>.requestTimeout() {
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
    }
}
