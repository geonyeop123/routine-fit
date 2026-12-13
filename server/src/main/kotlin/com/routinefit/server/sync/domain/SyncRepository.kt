package com.routinefit.server.sync.domain

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

interface SyncRepository {
    // 계정과 상관없이 찾는다. 다른 계정의 루틴 id인지 확인하는 데 쓴다
    fun findRoutine(id: UUID): SyncedRoutine?

    // 썼으면 true. 같은 id의 행이 다른 계정 것이면 쓰지 않고 false다
    fun upsertRoutine(
        routine: SyncedRoutine,
        updatedAt: Instant,
    ): Boolean

    fun findSchedule(
        routineId: UUID,
        effectiveFrom: LocalDate,
    ): RoutineSchedule?

    fun upsertSchedule(
        schedule: RoutineSchedule,
        updatedAt: Instant,
    )

    fun findRecord(
        accountId: UUID,
        routineId: UUID,
        date: LocalDate,
    ): DayRecord?

    fun upsertRecord(
        record: DayRecord,
        updatedAt: Instant,
    )

    // 아래 셋은 version > since인 행을 version 오름차순으로 최대 limit개 준다
    fun routinesAfter(
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<SyncedRoutine>

    fun schedulesAfter(
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<RoutineSchedule>

    fun recordsAfter(
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<DayRecord>
}
