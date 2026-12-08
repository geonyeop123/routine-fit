package com.routinefit.server.account.web

import com.routinefit.server.account.application.IssuedRefreshToken
import java.util.UUID

// POST /accounts/anonymous, POST /auth/refresh의 응답
data class TokenResponse(
    val accountId: UUID,
    val accessToken: String,
    // 초
    val accessTokenExpiresIn: Long,
    val refreshToken: String,
    // ISO-8601. null이면 만료가 없다(익명 계정)
    val refreshTokenExpiresAt: String?,
) {
    // 로그에 찍혀도 토큰 원문이 새지 않게 가린다
    override fun toString(): String =
        "TokenResponse(accountId=$accountId, accessToken=***, accessTokenExpiresIn=$accessTokenExpiresIn, " +
            "refreshToken=***, refreshTokenExpiresAt=$refreshTokenExpiresAt)"

    companion object {
        fun of(
            issued: IssuedRefreshToken,
            accessToken: AccessToken,
        ): TokenResponse =
            TokenResponse(
                accountId = issued.accountId,
                accessToken = accessToken.value,
                accessTokenExpiresIn = accessToken.expiresInSeconds,
                refreshToken = issued.refreshToken,
                refreshTokenExpiresAt = issued.refreshTokenExpiresAt?.toString(),
            )
    }
}

// GET /accounts/me의 응답. status는 소문자(anonymous, linked)
data class AccountResponse(
    val accountId: UUID,
    val status: String,
)

// 필드가 빠진 요청을 컨트롤러에서 400으로 돌려보내려고 nullable로 받는다
data class RefreshRequest(
    val refreshToken: String?,
) {
    // 로그에 찍혀도 토큰 원문이 새지 않게 가린다
    override fun toString(): String = "RefreshRequest(refreshToken=${if (refreshToken == null) "null" else "***"})"
}

data class ErrorResponse(
    val code: String,
)
