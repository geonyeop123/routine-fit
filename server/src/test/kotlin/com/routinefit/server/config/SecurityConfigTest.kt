package com.routinefit.server.config

import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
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
        // 컨트롤러가 생기기 전에는 404, 생긴 뒤에는 400이다. 어느 쪽이든 /error 전달을 거치므로 401이면 안 된다
        client
            .post()
            .uri("/auth/refresh")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{")
            .exchange()
            .expectStatus()
            .value { status -> assertThat(status).isNotEqualTo(HttpStatus.UNAUTHORIZED.value()) }
    }
}
