package com.routinefit.server.event.domain

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class Platform { IOS, ANDROID }

// propsJson은 검증을 마친 JSON 객체를 직렬화한 문자열이다
data class Event(
    val id: UUID,
    val accountId: UUID,
    val name: String,
    val propsJson: String,
    val occurredAt: Instant,
    // 기기 현지 날짜. 리텐션 활동일 계산에 쓴다
    val localDate: LocalDate,
    val receivedAt: Instant,
    val platform: Platform,
    val appVersion: String,
)
