package com.routinefit.server.account.web

import org.assertj.core.api.Assertions.assertThat
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.MissingNode

// 계정 API 테스트가 함께 쓰는 호출 도우미. 상태 코드와 JSON 본문을 그대로 돌려줘 테스트가 직접 판정한다
private val mapper = JsonMapper()

internal data class ApiResponse(
    val status: Int,
    val body: JsonNode,
) {
    val refreshToken: String get() = field("refreshToken")
    val accessToken: String get() = field("accessToken")
    val accountId: String get() = field("accountId")

    // 앞 단계 응답이 실패했으면 NPE 대신 상태 코드와 본문을 보여 주며 실패한다
    private fun field(name: String): String {
        val node = body[name]
        assertThat(node).withFailMessage("응답(%d)에 %s가 없다: %s", status, name, body).isNotNull()
        return node.asString()
    }
}

internal val INVALID_REFRESH_TOKEN_BODY: JsonNode = json("""{"code":"INVALID_REFRESH_TOKEN"}""")

internal fun json(text: String): JsonNode = mapper.readTree(text)

internal fun RestTestClient.ResponseSpec.toApiResponse(): ApiResponse {
    val result = returnResult(String::class.java)
    val raw = result.responseBody
    return ApiResponse(result.status.value(), if (raw.isNullOrBlank()) MissingNode.getInstance() else mapper.readTree(raw))
}

internal fun RestTestClient.createAnonymous(): ApiResponse =
    post()
        .uri("/accounts/anonymous")
        .exchange()
        .toApiResponse()

internal fun RestTestClient.refresh(refreshToken: String): ApiResponse =
    post()
        .uri("/auth/refresh")
        .contentType(MediaType.APPLICATION_JSON)
        .body(mapper.writeValueAsString(mapOf("refreshToken" to refreshToken)))
        .exchange()
        .toApiResponse()

internal fun RestTestClient.me(accessToken: String?): ApiResponse =
    get()
        .uri("/accounts/me")
        .headers { headers -> accessToken?.let { headers.set(HttpHeaders.AUTHORIZATION, "Bearer $it") } }
        .exchange()
        .toApiResponse()
