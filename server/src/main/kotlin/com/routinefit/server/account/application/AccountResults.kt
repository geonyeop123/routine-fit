package com.routinefit.server.account.application

import com.routinefit.server.account.domain.AccountStatus
import java.time.Instant
import java.util.UUID

// refreshToken은 원문이다. 응답으로 한 번 내주고 서버에는 해시만 남는다
data class IssuedRefreshToken(
    val accountId: UUID,
    val refreshToken: String,
    // null이면 만료가 없다(익명 계정)
    val refreshTokenExpiresAt: Instant?,
) {
    // 로그에 찍혀도 토큰 원문이 새지 않게 가린다
    override fun toString(): String =
        "IssuedRefreshToken(accountId=$accountId, refreshToken=***, refreshTokenExpiresAt=$refreshTokenExpiresAt)"
}

data class AccountView(
    val accountId: UUID,
    val status: AccountStatus,
) {
    // 다른 기능은 account.domain을 볼 수 없으므로 삭제 여부를 여기서 알려 준다
    val isDeleted: Boolean get() = status == AccountStatus.DELETED
}

// 없는 토큰, 만료·폐기된 토큰, 삭제된 계정의 토큰을 구분하지 않고 같은 예외로 거절한다
class InvalidRefreshTokenException : RuntimeException("유효하지 않은 리프레시 토큰")
