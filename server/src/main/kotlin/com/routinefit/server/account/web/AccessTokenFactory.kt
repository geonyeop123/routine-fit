package com.routinefit.server.account.web

import com.routinefit.server.config.JwtConfig
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

// 액세스 토큰은 HTTP 자격 증명이라 web 계층에서 만든다. application은 계정 id만 넘긴다
@Component
class AccessTokenFactory(
    private val encoder: JwtEncoder,
    private val clock: Clock,
) {
    fun issue(accountId: UUID): AccessToken {
        // JWT 시각은 초 단위다. 미리 잘라 두어 exp - iat가 정확히 수명이 되게 한다
        val issuedAt = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS)
        val claims =
            JwtClaimsSet
                .builder()
                .issuer(JwtConfig.ISSUER)
                .subject(accountId.toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(LIFETIME))
                .build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        val value = encoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
        return AccessToken(value, LIFETIME.seconds)
    }

    companion object {
        val LIFETIME: Duration = Duration.ofHours(1)
    }
}

data class AccessToken(
    val value: String,
    val expiresInSeconds: Long,
) {
    // 로그에 찍혀도 토큰 원문이 새지 않게 가린다
    override fun toString(): String = "AccessToken(value=***, expiresInSeconds=$expiresInSeconds)"
}
