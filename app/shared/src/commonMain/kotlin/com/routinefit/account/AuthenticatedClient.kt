package com.routinefit.account

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * 서버 API를 부르는 인증 클라이언트. 요청마다 저장된 액세스 토큰을 `Authorization: Bearer`로 붙이고,
 * 401을 받으면 [AccountSession.refreshAfterUnauthorized]로 갱신한 뒤 원 요청을 한 번 다시 보낸다.
 *
 * 갱신이 null이면(일시 실패·저장 실패) 원래 401 응답이 호출자에게 돌아간다. 이때 Ktor는 캐시한 토큰을 비우므로
 * 다음 요청은 저장소를 다시 읽는다. 저장소 읽기는 [AccountSession.currentTokens]로 해 호출 스레드에서 입출력을 하지 않는다.
 *
 * 경로는 [baseUrl] 기준 상대 경로로 준다(예: `client.get("accounts/me")`).
 * 시간 초과 같은 플러그인은 [configure]로 더한다.
 */
fun createAuthenticatedClient(
    engine: HttpClientEngine,
    baseUrl: String,
    session: AccountSession,
    configure: HttpClientConfig<*>.() -> Unit = {},
): HttpClient =
    HttpClient(engine) {
        configure()
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
        defaultRequest { url(baseUrl) }
        install(Auth) {
            bearer {
                loadTokens { session.currentTokens()?.toBearer() }
                refreshTokens { session.refreshAfterUnauthorized()?.toBearer() }
                sendWithoutRequest { true }
            }
        }
    }

private fun StoredTokens.toBearer(): BearerTokens = BearerTokens(accessToken = accessToken, refreshToken = refreshToken)
