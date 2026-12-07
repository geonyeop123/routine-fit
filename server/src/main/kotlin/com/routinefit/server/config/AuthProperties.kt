package com.routinefit.server.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("routinefit.auth")
class AuthProperties(
    val jwtSecret: String,
) {
    init {
        // HS256 키는 256비트 이상이어야 한다. 짧은 키로 뜨지 않게 시작 단계에서 막는다
        val length = jwtSecret.toByteArray(Charsets.UTF_8).size
        require(length >= MIN_SECRET_BYTES) {
            "routinefit.auth.jwt-secret은 UTF-8 기준 ${MIN_SECRET_BYTES}바이트 이상이어야 한다(지금 ${length}바이트)"
        }
    }

    companion object {
        const val MIN_SECRET_BYTES = 32
    }
}
