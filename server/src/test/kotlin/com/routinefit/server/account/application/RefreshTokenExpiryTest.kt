package com.routinefit.server.account.application

import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import java.time.Duration
import java.time.Instant
import java.util.UUID

class RefreshTokenExpiryTest(
    @Autowired private val service: AccountService,
    @Autowired private val clock: MutableClock,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    private fun setStatus(
        accountId: UUID,
        status: String,
    ) {
        jdbc
            .sql("update account set status = :status where id = :id")
            .param("status", status)
            .param("id", accountId)
            .update()
    }

    // 로그인 계정으로 바꾼 뒤 한 번 갱신해 90일 만료가 붙은 토큰을 받는다
    private fun linkedToken(): Pair<IssuedRefreshToken, Instant> {
        val created = service.createAnonymous()
        setStatus(created.accountId, "linked")
        clock.advance(Duration.ofMinutes(1))
        val refreshedAt = clock.instant()
        return service.refresh(created.refreshToken) to refreshedAt
    }

    @Test
    fun `익명 계정 토큰은 3650일 뒤에도 갱신된다`() {
        val created = service.createAnonymous()

        clock.advance(Duration.ofDays(3650))
        val refreshed = service.refresh(created.refreshToken)

        assertThat(created.refreshTokenExpiresAt).isNull()
        assertThat(refreshed.accountId).isEqualTo(created.accountId)
        assertThat(refreshed.refreshTokenExpiresAt).isNull()
    }

    @Test
    fun `로그인 계정 갱신 결과는 갱신 시각부터 90일 뒤 만료된다`() {
        val (linked, refreshedAt) = linkedToken()

        assertThat(linked.refreshTokenExpiresAt).isEqualTo(refreshedAt.plus(Duration.ofDays(90)))
    }

    @Test
    fun `로그인 계정 토큰은 90일 1초 전에는 갱신된다`() {
        val (linked, refreshedAt) = linkedToken()

        clock.set(refreshedAt.plus(Duration.ofDays(90)).minusSeconds(1))
        val refreshed = service.refresh(linked.refreshToken)

        assertThat(refreshed.accountId).isEqualTo(linked.accountId)
    }

    @Test
    fun `로그인 계정 토큰은 90일 1초 뒤에는 거절된다`() {
        val (linked, refreshedAt) = linkedToken()

        clock.set(refreshedAt.plus(Duration.ofDays(90)).plusSeconds(1))

        assertThrows<InvalidRefreshTokenException> { service.refresh(linked.refreshToken) }
    }

    @Test
    fun `삭제된 계정의 토큰은 거절된다`() {
        val created = service.createAnonymous()
        setStatus(created.accountId, "deleted")

        assertThrows<InvalidRefreshTokenException> { service.refresh(created.refreshToken) }
    }
}
