package com.routinefit.server.config

import org.springframework.boot.jackson.autoconfigure.JsonFactoryBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.core.StreamReadConstraints

@Configuration(proxyBeanMethods = false)
class JacksonConfig {
    // 요청 본문은 JSON 트리로 통째로 메모리에 올라가고, 익명 계정 토큰은 누구나 받으므로 문서 크기에 상한을 둔다.
    // 정상 묶음은 이벤트 100개 × 약 4.5KB(props 4096바이트 + 나머지 필드)라 450KB 안팎이다. 넘으면 읽기 오류가 되어 400이 된다.
    // Boot의 기본 customizer(순서 0)가 읽기 제약을 기본값으로 다시 놓으므로, 순서를 주지 않아 그 뒤에 적용되게 한다
    @Bean
    fun jsonDocumentLengthLimit(): JsonFactoryBuilderCustomizer =
        JsonFactoryBuilderCustomizer { builder ->
            builder.streamReadConstraints(StreamReadConstraints.builder().maxDocumentLength(MAX_DOCUMENT_BYTES).build())
        }

    companion object {
        const val MAX_DOCUMENT_BYTES = 1_048_576L
    }
}
