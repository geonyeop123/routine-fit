package com.routinefit.server.account.web

import com.routinefit.server.account.application.AccountService
import com.routinefit.server.account.domain.AccountStatus
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class AccountController(
    private val accounts: AccountService,
    private val accessTokens: AccessTokenFactory,
) {
    @PostMapping("/accounts/anonymous")
    @ResponseStatus(HttpStatus.CREATED)
    fun createAnonymous(): TokenResponse {
        val issued = accounts.createAnonymous()
        return TokenResponse.of(issued, accessTokens.issue(issued.accountId))
    }

    // 서명은 맞아도 계정이 없거나 삭제됐으면 그 토큰으로는 아무것도 할 수 없으므로 인증 실패와 같은 401을 준다
    @GetMapping("/accounts/me")
    fun me(
        @AuthenticationPrincipal jwt: Jwt,
    ): ResponseEntity<AccountResponse> {
        val account = parseAccountId(jwt.subject)?.let { accounts.getAccount(it) }
        if (account == null || account.status == AccountStatus.DELETED) {
            return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, """Bearer error="invalid_token"""")
                .build()
        }
        return ResponseEntity.ok(AccountResponse(account.accountId, account.status.name.lowercase()))
    }

    private fun parseAccountId(subject: String?): UUID? =
        try {
            subject?.let(UUID::fromString)
        } catch (_: IllegalArgumentException) {
            null
        }
}
