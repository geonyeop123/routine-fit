package com.routinefit.server.account.web

import com.routinefit.server.config.JwtConfig
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Duration
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

class AccessTokenAuthenticationTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val clock: MutableClock,
    @Autowired private val jwtEncoder: JwtEncoder,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `발급받은 액세스 토큰으로 내 계정을 조회한다`() {
        val issued = client.createAnonymous()

        val response = client.me(issued.accessToken)

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accountId":"${issued.accountId}","status":"anonymous"}"""))
    }

    @Test
    fun `토큰이 없으면 401`() {
        assertThat(client.me(null).status).isEqualTo(401)
    }

    @Test
    fun `다른 키로 서명한 토큰은 401`() {
        val issued = client.createAnonymous()
        val otherKey = SecretKeySpec("another-key-that-is-at-least-32-bytes-long".toByteArray(), "HmacSHA256")
        val forged = sign(NimbusJwtEncoder.withSecretKey(otherKey).build(), issued.accountId)

        assertThat(client.me(forged).status).isEqualTo(401)
    }

    @Test
    fun `발급 뒤 3601초가 지난 토큰은 401`() {
        val issued = client.createAnonymous()

        clock.advance(Duration.ofSeconds(3601))

        assertThat(client.me(issued.accessToken).status).isEqualTo(401)
    }

    @Test
    fun `없는 계정이나 삭제된 계정의 토큰은 401`() {
        val missing = sign(jwtEncoder, UUID.randomUUID().toString())
        assertThat(client.me(missing).status).isEqualTo(401)

        val issued = client.createAnonymous()
        jdbc
            .sql("update account set status = 'deleted' where id = :id")
            .param("id", UUID.fromString(issued.accountId))
            .update()
        assertThat(client.me(issued.accessToken).status).isEqualTo(401)
    }

    @Test
    fun `토큰 없이 미등록 경로를 부르면 401`() {
        client
            .get()
            .uri("/accounts/unknown-path")
            .exchange()
            .expectStatus()
            .isUnauthorized()
    }

    @Test
    fun `토큰 없이 헬스 체크는 200`() {
        client
            .get()
            .uri("/actuator/health")
            .exchange()
            .expectStatus()
            .isOk()
    }

    private fun sign(
        encoder: JwtEncoder,
        subject: String,
    ): String {
        val now = clock.instant()
        val claims =
            JwtClaimsSet
                .builder()
                .issuer(JwtConfig.ISSUER)
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .build()
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).tokenValue
    }
}
