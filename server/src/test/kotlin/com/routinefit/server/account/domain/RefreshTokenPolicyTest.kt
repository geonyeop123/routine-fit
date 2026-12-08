package com.routinefit.server.account.domain

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Instant
import java.util.UUID

class RefreshTokenPolicyTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")

    private fun token(
        expiresAt: Instant? = null,
        retireAt: Instant? = null,
    ) = RefreshToken(
        id = UUID.randomUUID(),
        accountId = UUID.randomUUID(),
        parentId = null,
        tokenHash = "hash",
        createdAt = now,
        expiresAt = expiresAt,
        usedAt = null,
        retireAt = retireAt,
    )

    @Test
    fun `만료도 폐기 예정도 없으면 언제든 쓸 수 있다`() {
        assertThat(token().isUsableAt(now.plus(Duration.ofDays(3650)))).isTrue()
    }

    @Test
    fun `폐기 시각 당일까지는 쓸 수 있고 1초 뒤부터는 못 쓴다`() {
        val retireAt = now.plusSeconds(60)

        assertThat(token(retireAt = retireAt).isUsableAt(retireAt)).isTrue()
        assertThat(token(retireAt = retireAt).isUsableAt(retireAt.plusSeconds(1))).isFalse()
    }

    @Test
    fun `만료 시각 직전까지만 쓸 수 있다`() {
        val expiresAt = now.plus(Duration.ofDays(90))

        assertThat(token(expiresAt = expiresAt).isUsableAt(expiresAt.minusSeconds(1))).isTrue()
        assertThat(token(expiresAt = expiresAt).isUsableAt(expiresAt)).isFalse()
    }

    @Test
    fun `익명 계정 토큰은 만료가 없다`() {
        assertThat(RefreshTokenPolicy.expiresAt(AccountStatus.ANONYMOUS, now)).isNull()
    }

    @Test
    fun `로그인 계정 토큰은 발급 90일 뒤 만료된다`() {
        assertThat(RefreshTokenPolicy.expiresAt(AccountStatus.LINKED, now)).isEqualTo(now.plus(Duration.ofDays(90)))
    }

    @Test
    fun `삭제된 계정에는 만료 시각을 정하지 않는다`() {
        assertThrows<IllegalArgumentException> { RefreshTokenPolicy.expiresAt(AccountStatus.DELETED, now) }
    }
}
