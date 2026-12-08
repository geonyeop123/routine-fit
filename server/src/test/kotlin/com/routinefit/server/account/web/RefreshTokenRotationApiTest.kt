package com.routinefit.server.account.web

import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Duration
import java.time.Instant

class RefreshTokenRotationApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val clock: MutableClock,
) : IntegrationTest() {
    @Test
    fun `새 토큰이 쓰이기 전까지 부모는 갱신되고, 자식이 쓰인 시각 t부터 60초까지만 받아 준다`() {
        val (root, firstChild, usedAt) = rotateUntilSecondChildIsUsed()

        clock.set(usedAt.plusSeconds(60))
        assertRefreshed(client.refresh(root))
        assertRefreshed(client.refresh(firstChild))

        clock.set(usedAt.plusSeconds(61))
        assertRejected(client.refresh(root))
        assertRejected(client.refresh(firstChild))
    }

    @Test
    fun `유예 안에 한 번도 쓰지 않은 부모와 형제도 t+61초에는 거절된다`() {
        val (root, firstChild, usedAt) = rotateUntilSecondChildIsUsed()

        clock.set(usedAt.plusSeconds(61))
        assertRejected(client.refresh(root))
        assertRejected(client.refresh(firstChild))
    }

    @Test
    fun `존재하지 않는 토큰은 401 INVALID_REFRESH_TOKEN`() {
        assertRejected(client.refresh("no-such-token"))
    }

    @Test
    fun `본문이 없거나 refreshToken이 비었거나 JSON이 깨지면 400`() {
        val noBody =
            client
                .post()
                .uri("/auth/refresh")
                .exchange()
                .toApiResponse()
        assertBadRequest(noBody)

        listOf("{}", """{"refreshToken":""}""", """{"refreshToken":"   "}""", """{"refreshToken":null}""", "{").forEach { body ->
            val response =
                client
                    .post()
                    .uri("/auth/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange()
                    .toApiResponse()
            assertBadRequest(response)
        }
    }

    // T로 C1을 받고, 1시간 뒤 C1을 쓰지 않은 채 T로 C2를 받은 다음, C2로 갱신한다. 그 갱신 시각이 t다
    private fun rotateUntilSecondChildIsUsed(): Triple<String, String, Instant> {
        val root = client.createAnonymous().refreshToken

        val first = client.refresh(root)
        assertRefreshed(first)
        assertThat(first.refreshToken).isNotEqualTo(root)

        clock.advance(Duration.ofHours(1))
        val second = client.refresh(root)
        assertRefreshed(second)

        clock.advance(Duration.ofMinutes(1))
        val usedAt = clock.instant()
        assertRefreshed(client.refresh(second.refreshToken))
        return Triple(root, first.refreshToken, usedAt)
    }

    private fun assertRefreshed(response: ApiResponse) {
        assertThat(response.status).isEqualTo(200)
        assertThat(response.refreshToken).isNotBlank()
        assertThat(response.accessToken).isNotBlank()
    }

    private fun assertRejected(response: ApiResponse) {
        assertThat(response.status).isEqualTo(401)
        assertThat(response.body).isEqualTo(INVALID_REFRESH_TOKEN_BODY)
    }

    private fun assertBadRequest(response: ApiResponse) {
        assertThat(response.status).isEqualTo(400)
        // /error 전달이 아니라 advice가 응답했는지 본문으로 확인한다
        assertThat(response.body).isEqualTo(json("""{"code":"INVALID_REQUEST"}"""))
    }
}
