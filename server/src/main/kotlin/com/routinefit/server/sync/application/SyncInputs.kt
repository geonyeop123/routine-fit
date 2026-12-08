package com.routinefit.server.sync.application

import com.routinefit.server.sync.domain.CompletionMethod
import com.routinefit.server.sync.domain.DayRecord
import com.routinefit.server.sync.domain.RoutineSchedule
import com.routinefit.server.sync.domain.SyncedRoutine
import com.routinefit.server.sync.domain.WeeklySchedule
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

// 형식 검증을 마친 push 한 번. 시각은 기기 시계 그대로이고 서비스가 보정한다
data class PushInput(
    // 기기가 보낸 시각. 받은 시각과 비교해 기기 시계 오차를 잰다
    val sentAt: Instant,
    val routines: List<RoutineInput>,
    val schedules: List<ScheduleInput>,
    val records: List<RecordInput>,
)

data class RoutineInput(
    val id: UUID,
    val name: String,
    val targetCount: Int,
    val shortName: String?,
    val originalName: String?,
    val originalSchedule: WeeklySchedule?,
    val originalTargetCount: Int?,
    val completionMethod: CompletionMethod,
    val deletedOn: LocalDate?,
    val clientUpdatedAt: Instant,
)

data class ScheduleInput(
    val routineId: UUID,
    val effectiveFrom: LocalDate,
    val schedule: WeeklySchedule,
    val clientUpdatedAt: Instant,
)

data class RecordInput(
    val routineId: UUID,
    val date: LocalDate,
    val count: Int,
    val targetCount: Int,
    // 기기가 마지막으로 받은 이 기록의 버전. 0 = 받은 적 없음
    val baseVersion: Long,
    val clientUpdatedAt: Instant,
)

enum class RejectReason {
    // 형식·범위 위반, 다른 계정의 루틴 id. 다시 보내도 같다
    INVALID,

    // 그 계정에 그 루틴이 아직 없다. 루틴을 올린 뒤 다시 보내면 받는다
    UNKNOWN_ROUTINE,
}

// 거절한 행 하나. 앱이 어느 행인지 찾도록 그 종류의 키를 보낸 그대로 싣는다(나머지 키는 null)
data class Rejection(
    // routine, schedule, record
    val type: String,
    val id: String?,
    val routineId: String?,
    val effectiveFrom: String?,
    val date: String?,
    val reason: RejectReason,
) {
    companion object {
        fun routine(
            id: String?,
            reason: RejectReason,
        ): Rejection = Rejection("routine", id, null, null, null, reason)

        fun schedule(
            routineId: String?,
            effectiveFrom: String?,
            reason: RejectReason,
        ): Rejection = Rejection("schedule", null, routineId, effectiveFrom, null, reason)

        fun record(
            routineId: String?,
            date: String?,
            reason: RejectReason,
        ): Rejection = Rejection("record", null, routineId, null, date, reason)
    }
}

data class PushResult(
    // 커밋 시점 계정의 sync_version
    val version: Long,
    val rejected: List<Rejection>,
    // 거절하지 않은 기록 행마다 이번 병합 뒤의 서버 값(바뀌지 않았어도). 키 순, 같은 키는 한 번
    val records: List<DayRecord>,
)

data class PullResult(
    val version: Long,
    val hasMore: Boolean,
    val routines: List<SyncedRoutine>,
    val schedules: List<RoutineSchedule>,
    val records: List<DayRecord>,
)

// 토큰의 계정이 없거나 삭제됐다. 그 토큰으로는 동기화할 수 없다
class UnknownSyncAccountException : RuntimeException("없거나 삭제된 계정")
