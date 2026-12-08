package com.routinefit.server.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder

class JwtSecretValidationTest {
    private val runner =
        ApplicationContextRunner()
            .withUserConfiguration(ClockConfig::class.java, JwtConfig::class.java)

    @Test
    fun `31바이트 키로는 시작하지 못하고 설정 이름을 알려 준다`() {
        runner
            .withPropertyValues("routinefit.auth.jwt-secret=${"a".repeat(31)}")
            .run { context ->
                assertThat(context).hasFailed()
                assertThat(context.startupFailure).rootCause().hasMessageContaining("routinefit.auth.jwt-secret")
            }
    }

    @Test
    fun `32바이트 키로는 시작한다`() {
        runner
            .withPropertyValues("routinefit.auth.jwt-secret=${"a".repeat(32)}")
            .run { context ->
                assertThat(context).hasNotFailed()
                assertThat(context).hasSingleBean(JwtEncoder::class.java).hasSingleBean(JwtDecoder::class.java)
            }
    }
}
