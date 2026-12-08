package com.routinefit.server.sync.domain

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

// 주기: 그 요일들(ISO 번호, 월=1..일=7)에 예정
data class WeeklySchedule(
    val days: Set<Int>,
) {
    init {
        require(days.isNotEmpty()) { "주기에는 요일이 하나 이상 있어야 한다" }
        require(days.all { it in 1..7 }) { "요일은 1..7이어야 한다" }
    }
}

enum class CompletionMethod { MANUAL }

data class SyncedRoutine(
    val id: UUID,
    val accountId: UUID,
    val name: String,
    val targetCount: Int,
    val shortName: String?,
    val originalName: String?,
    val originalSchedule: WeeklySchedule?,
    val originalTargetCount: Int?,
    val completionMethod: CompletionMethod,
    // null = 살아 있음. 값이 있으면 이날부터 예정 없음
    val deletedOn: LocalDate?,
    val clientUpdatedAt: Instant,
    val version: Long,
)

// effectiveFrom부터 이 주기를 쓴다. 그날의 주기 = 그날 이전(포함) 가장 늦은 effectiveFrom 행
data class RoutineSchedule(
    val routineId: UUID,
    val accountId: UUID,
    val effectiveFrom: LocalDate,
    val schedule: WeeklySchedule,
    val clientUpdatedAt: Instant,
    val version: Long,
)

data class DayRecord(
    val accountId: UUID,
    val routineId: UUID,
    val date: LocalDate,
    val targetCount: Int,
    val count: Int,
    val clientUpdatedAt: Instant,
    val version: Long,
)
