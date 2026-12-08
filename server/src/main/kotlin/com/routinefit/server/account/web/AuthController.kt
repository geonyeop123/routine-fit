package com.routinefit.server.account.web

import com.routinefit.server.account.application.AccountService
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
class AuthController(
    private val accounts: AccountService,
    private val accessTokens: AccessTokenFactory,
) {
    @PostMapping("/auth/refresh")
    fun refresh(
        @RequestBody request: RefreshRequest,
    ): TokenResponse {
        val refreshToken = request.refreshToken
        if (refreshToken.isNullOrBlank()) throw InvalidRequestException()
        val issued = accounts.refresh(refreshToken)
        return TokenResponse.of(issued, accessTokens.issue(issued.accountId))
    }
}

// 요청 본문은 읽었지만 값이 비어 있을 때
class InvalidRequestException : RuntimeException("요청 본문이 올바르지 않다")
