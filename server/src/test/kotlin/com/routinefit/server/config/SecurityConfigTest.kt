package com.routinefit.server.config

import com.routinefit.server.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient

class SecurityConfigTest(
    @Autowired private val client: RestTestClient,
) : IntegrationTest() {
    @Test
    fun `토큰 없이 보호 경로를 부르면 401`() {
        client
            .get()
            .uri("/accounts/me")
            .exchange()
            .expectStatus()
            .isUnauthorized()
    }

    @Test
    fun `토큰 없이 error 경로를 직접 부르면 401`() {
        client
            .get()
            .uri("/error")
            .exchange()
            .expectStatus()
            .isUnauthorized()
    }

    @Test
    fun `공개 경로의 오류 응답은 401로 바뀌지 않는다`() {
        // 토큰 없이 부른 공개 경로의 요청 오류는 인증 실패(401)가 아니라 400이어야 한다
        client
            .post()
            .uri("/auth/refresh")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{")
            .exchange()
            .expectStatus()
            .isBadRequest()
    }

    @Test
    fun `공개 경로에서 sendError로 넘어간 오류도 401로 바뀌지 않는다`() {
        // 지원하지 않는 Content-Type(415)은 컨트롤러 advice가 아니라 /error 전달로 응답한다. 그 전달이 막히면 401이 된다
        client
            .post()
            .uri("/auth/refresh")
            .contentType(MediaType.TEXT_PLAIN)
            .body("token")
            .exchange()
            .expectStatus()
            .isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    }
}
