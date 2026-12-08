package com.routinefit.server.account.web

import com.routinefit.server.account.domain.RefreshTokenSecret
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Duration
import java.util.UUID

class AnonymousAccountApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jwtDecoder: JwtDecoder,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `본문 없이 부르면 201과 익명 계정의 두 토큰을 준다`() {
        val response = client.createAnonymous()

        assertThat(response.status).isEqualTo(201)
        val accountId = UUID.fromString(response.accountId)
        val jwt = jwtDecoder.decode(response.accessToken)
        assertThat(jwt.subject).isEqualTo(accountId.toString())
        assertThat(jwt.issuedAt).isEqualTo(MutableClock.START)
        assertThat(jwt.expiresAt).isEqualTo(MutableClock.START.plusSeconds(3600))
        assertThat(Duration.between(jwt.issuedAt, jwt.expiresAt)).isEqualTo(Duration.ofSeconds(3600))
        assertThat(response.body["accessTokenExpiresIn"].asLong()).isEqualTo(3600)
        assertThat(response.refreshToken).isNotBlank()
        assertThat(response.body.has("refreshTokenExpiresAt")).isTrue()
        assertThat(response.body["refreshTokenExpiresAt"].isNull).isTrue()
    }

    @Test
    fun `DB에는 익명 계정 1행과 원문이 아닌 해시를 담은 리프레시 토큰 1행이 생긴다`() {
        val response = client.createAnonymous()
        val accountId = UUID.fromString(response.accountId)

        val statuses =
            jdbc
                .sql("select status from account where id = :id")
                .param("id", accountId)
                .query(String::class.java)
                .list()
        assertThat(statuses).containsExactly("anonymous")

        val hashes =
            jdbc
                .sql("select token_hash from refresh_token where account_id = :id")
                .param("id", accountId)
                .query(String::class.java)
                .list()
        assertThat(hashes).hasSize(1)
        assertThat(hashes.single()).isNotEqualTo(response.refreshToken)
        assertThat(hashes.single()).isEqualTo(RefreshTokenSecret.hash(response.refreshToken))
    }
}
