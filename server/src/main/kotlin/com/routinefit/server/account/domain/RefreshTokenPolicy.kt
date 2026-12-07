package com.routinefit.server.account.domain

import java.time.Duration
import java.time.Instant

object RefreshTokenPolicy {
    // 자식 토큰이 처음 쓰인 뒤 부모·형제를 더 받아 주는 시간
    val GRACE: Duration = Duration.ofSeconds(60)

    // 한 부모에서 쓰이지 않은 채 유효하게 남는 자식 수
    const val MAX_UNUSED_CHILDREN = 5

    val LINKED_LIFETIME: Duration = Duration.ofDays(90)

    // 익명 계정은 토큰이 유일한 열쇠라 만료가 없다. 로그인 계정은 갱신할 때마다 90일이 다시 시작된다
    fun expiresAt(
        status: AccountStatus,
        now: Instant,
    ): Instant? =
        when (status) {
            AccountStatus.ANONYMOUS -> null
            AccountStatus.LINKED -> now.plus(LINKED_LIFETIME)
            AccountStatus.DELETED -> throw IllegalArgumentException("삭제된 계정에는 리프레시 토큰을 발급하지 않는다")
        }
}
