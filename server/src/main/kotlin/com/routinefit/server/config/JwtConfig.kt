package com.routinefit.server.config

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import java.time.Clock
import java.time.Duration
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties::class)
class JwtConfig {
    @Bean
    fun jwtSecretKey(properties: AuthProperties): SecretKey = SecretKeySpec(properties.jwtSecret.toByteArray(Charsets.UTF_8), "HmacSHA256")

    @Bean
    fun jwtEncoder(key: SecretKey): JwtEncoder = NimbusJwtEncoder.withSecretKey(key).build()

    @Bean
    fun jwtDecoder(
        key: SecretKey,
        clock: Clock,
    ): JwtDecoder {
        // 만료 판정도 주입한 Clock으로 해야 테스트에서 시각을 돌려 확인할 수 있다
        val timestamps = JwtTimestampValidator(Duration.ZERO).apply { setClock(clock) }
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().apply {
            setJwtValidator(DelegatingOAuth2TokenValidator(timestamps, JwtIssuerValidator(ISSUER)))
        }
    }

    companion object {
        // 액세스 토큰의 iss. 발급과 검증이 같은 값을 쓴다
        const val ISSUER = "routinefit"
    }
}
