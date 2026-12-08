package com.routinefit.account

import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * 인증 없이 부르는 계정 API. [client]에는 Bearer 인증을 설치하지 않은 클라이언트를 넘긴다.
 * 요청·응답 JSON은 여기서 직접 다루므로 [client]에 ContentNegotiation이 없어도 된다.
 */
class AccountApi(
    private val client: HttpClient,
    baseUrl: String,
) {
    private val baseUrl = baseUrl.trimEnd('/')

    /** `POST /accounts/anonymous`. 2xx가 아니거나 네트워크가 실패하면 예외를 던진다. */
    suspend fun createAnonymous(): StoredTokens {
        val response = client.post("$baseUrl/accounts/anonymous")
        check(response.status.isSuccess()) { "익명 계정 발급 실패: ${response.status}" }
        return response.tokens()
    }

    /**
     * `POST /auth/refresh`. 예외를 던지지 않는다(취소 제외).
     * 401 + `INVALID_REFRESH_TOKEN`만 [RefreshOutcome.Rejected]이고, 그 밖의 실패는 모두 [RefreshOutcome.Failed]다.
     */
    suspend fun refresh(refreshToken: String): RefreshOutcome =
        try {
            val response =
                client.post("$baseUrl/auth/refresh") {
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(RefreshRequest(refreshToken)))
                }
            when {
                response.status.isSuccess() -> RefreshOutcome.Refreshed(response.tokens())
                response.status == HttpStatusCode.Unauthorized && response.errorCode() == INVALID_REFRESH_TOKEN -> RefreshOutcome.Rejected
                else -> RefreshOutcome.Failed(IllegalStateException("토큰 갱신 실패: ${response.status}"))
            }
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            RefreshOutcome.Failed(e)
        } catch (e: Exception) {
            RefreshOutcome.Failed(e)
        }

    private suspend fun HttpResponse.tokens(): StoredTokens {
        val body = json.decodeFromString<TokenResponse>(bodyAsText())
        return StoredTokens(accessToken = body.accessToken, refreshToken = body.refreshToken)
    }

    private suspend fun HttpResponse.errorCode(): String? {
        val body = bodyAsText()
        return try {
            json.decodeFromString<ErrorResponse>(body).code
        } catch (_: SerializationException) {
            null
        }
    }

    @Serializable
    private class RefreshRequest(
        val refreshToken: String,
    )

    @Serializable
    private class TokenResponse(
        val accessToken: String,
        val refreshToken: String,
    )

    @Serializable
    private class ErrorResponse(
        val code: String? = null,
    )

    private companion object {
        const val INVALID_REFRESH_TOKEN = "INVALID_REFRESH_TOKEN"
        val json = Json { ignoreUnknownKeys = true }
    }
}
