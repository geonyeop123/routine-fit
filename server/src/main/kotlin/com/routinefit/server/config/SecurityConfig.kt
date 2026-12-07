package com.routinefit.server.config

import jakarta.servlet.DispatcherType
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher

@Configuration(proxyBeanMethods = false)
class SecurityConfig {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http {
            csrf { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                // 토큰이 없는 상태에서 불러야 하는 경로만 연다
                authorize(HttpMethod.GET, "/actuator/health", permitAll)
                authorize(HttpMethod.POST, "/accounts/anonymous", permitAll)
                authorize(HttpMethod.POST, "/auth/refresh", permitAll)
                // sendError로 /error에 넘어온 내부 전달은 원래 상태 코드를 지킨다. 바깥에서 /error를 직접 부르면 막힌다
                authorize(DispatcherTypeRequestMatcher(DispatcherType.ERROR), permitAll)
                authorize(anyRequest, authenticated)
            }
            oauth2ResourceServer { jwt { } }
        }
        return http.build()
    }
}
