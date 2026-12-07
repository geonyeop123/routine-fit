package com.routinefit.account

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.concurrent.Volatile

const val BASE_URL = "http://api.test"

/** 메모리 저장소. [failWrites]를 켜면 [write]가 예외를 던지고 저장된 쌍은 그대로 남는다. 저장소 디스패처의 다른 스레드에서 불려도 보이게 volatile. */
class FakeTokenStore(
    initial: StoredTokens? = null,
) : TokenStore {
    @Volatile
    var tokens: StoredTokens? = initial
        private set

    @Volatile
    var failWrites = false

    override fun read(): StoredTokens? = tokens

    override fun write(tokens: StoredTokens) {
        if (failWrites) throw IllegalStateException("저장 실패")
        this.tokens = tokens
    }

    /** 다른 쪽(다른 프로세스 등)이 저장소를 바꾼 상황을 흉내 낸다. */
    fun replaceFromOutside(tokens: StoredTokens) {
        this.tokens = tokens
    }
}

data class RecordedRequest(
    val method: HttpMethod,
    val path: String,
    val authorization: String?,
    val body: String,
) {
    fun refreshTokenInBody(): String =
        Json
            .parseToJsonElement(body)
            .jsonObject
            .getValue("refreshToken")
            .jsonPrimitive
            .content
}

/** 요청을 기록하고 [handler]로 답하는 가짜 서버. */
class FakeServer(
    private val handler: suspend MockRequestHandleScope.(RecordedRequest) -> HttpResponseData,
) {
    private val lock = Mutex()
    private val recorded = mutableListOf<RecordedRequest>()

    val engine =
        MockEngine { request ->
            val call =
                RecordedRequest(
                    method = request.method,
                    path = request.url.encodedPath,
                    authorization = request.headers[HttpHeaders.Authorization],
                    body = request.body.toByteArray().decodeToString(),
                )
            lock.withLock { recorded += call }
            handler(call)
        }

    suspend fun calls(path: String): List<RecordedRequest> = lock.withLock { recorded.filter { it.path == path } }

    fun accountApi(): AccountApi = AccountApi(HttpClient(engine), BASE_URL)
}

fun MockRequestHandleScope.tokens(
    accessToken: String,
    refreshToken: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData =
    respond(
        content =
            """{"accountId":"7d1c1f0e-0000-4000-8000-000000000001","accessToken":"$accessToken","accessTokenExpiresIn":3600,""" +
                """"refreshToken":"$refreshToken","refreshTokenExpiresAt":"2099-01-01T00:00:00Z","addedLater":true}""",
        status = status,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )

fun MockRequestHandleScope.unauthorizedChallenge(): HttpResponseData =
    respond(content = "", status = HttpStatusCode.Unauthorized, headers = headersOf(HttpHeaders.WWWAuthenticate, "Bearer"))

fun MockRequestHandleScope.invalidRefreshToken(): HttpResponseData =
    respond(
        content = """{"code":"INVALID_REFRESH_TOKEN"}""",
        status = HttpStatusCode.Unauthorized,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )

fun MockRequestHandleScope.me(): HttpResponseData =
    respond(
        content = """{"accountId":"7d1c1f0e-0000-4000-8000-000000000001","status":"ANONYMOUS"}""",
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )

const val ANONYMOUS = "/accounts/anonymous"
const val REFRESH = "/auth/refresh"
const val ME = "/accounts/me"
