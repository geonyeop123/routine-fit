package com.routinefit.server.account.web

import com.routinefit.server.account.application.IssuedRefreshToken
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

// 토큰을 든 객체가 로그에 찍혀도 원문이 나오지 않아야 한다
class TokenToStringTest {
    private val accountId = UUID.randomUUID()

    @Test
    fun `토큰을 든 객체의 toString에는 토큰 원문이 없다`() {
        val issued = IssuedRefreshToken(accountId, "raw-refresh", Instant.EPOCH)
        val access = AccessToken("raw-access", 3600)
        val texts =
            listOf(
                issued.toString(),
                access.toString(),
                TokenResponse.of(issued, access).toString(),
                RefreshRequest("raw-refresh").toString(),
            )

        texts.forEach { text ->
            assertThat(text).doesNotContain("raw-refresh", "raw-access").contains("***")
        }
        assertThat(issued.toString()).contains(accountId.toString())
    }
}
