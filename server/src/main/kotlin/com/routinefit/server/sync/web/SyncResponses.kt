package com.routinefit.server.sync.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.routinefit.server.sync.application.PullResult
import com.routinefit.server.sync.application.PushResult
import com.routinefit.server.sync.application.Rejection
import com.routinefit.server.sync.domain.DayRecord
import com.routinefit.server.sync.domain.RoutineSchedule
import com.routinefit.server.sync.domain.SyncedRoutine
import com.routinefit.server.sync.domain.WeeklySchedule

// 시각은 UTC ISO-8601, 날짜는 yyyy-MM-dd 문자열로 준다

// POST /sync/push의 응답. rejected에 없는 행은 반영됐거나 서버의 더 새 값에 졌다
data class PushResponse(
    // 커밋 시점 계정의 sync_version
    val version: Long,
    val rejected: List<RejectionResponse>,
    // 거절하지 않은 기록 행마다 이번 병합 뒤의 서버 값. 앱은 이 version을 다음 push의 baseVersion으로, 횟수를 화면 값으로 쓴다
    val records: List<PushedRecordResponse>,
) {
    companion object {
        fun of(result: PushResult): PushResponse =
            PushResponse(result.version, result.rejected.map(RejectionResponse::of), result.records.map(PushedRecordResponse::of))
    }
}

data class PushedRecordResponse(
    val routineId: String,
    val date: String,
    val count: Int,
    val targetCount: Int,
    val version: Long,
) {
    companion object {
        fun of(record: DayRecord): PushedRecordResponse =
            PushedRecordResponse(
                routineId = record.routineId.toString(),
                date = record.date.toString(),
                count = record.count,
                targetCount = record.targetCount,
                version = record.version,
            )
    }
}

// 행 종류마다 키가 달라 그 종류의 키만 싣는다
@JsonInclude(JsonInclude.Include.NON_NULL)
data class RejectionResponse(
    // routine, schedule, record
    val type: String,
    val id: String?,
    val routineId: String?,
    val effectiveFrom: String?,
    val date: String?,
    // INVALID: 다시 보내도 같으니 버린다. UNKNOWN_ROUTINE: 루틴을 올린 뒤 다시 보낸다
    val reason: String,
) {
    companion object {
        fun of(rejection: Rejection): RejectionResponse =
            RejectionResponse(
                type = rejection.type,
                id = rejection.id,
                routineId = rejection.routineId,
                effectiveFrom = rejection.effectiveFrom,
                date = rejection.date,
                reason = rejection.reason.name,
            )
    }
}

// GET /sync/pull의 응답. hasMore면 version은 이번에 준 마지막 행의 버전이고 그 값으로 다시 부른다
data class PullResponse(
    val version: Long,
    val hasMore: Boolean,
    val routines: List<RoutineResponse>,
    val schedules: List<ScheduleResponse>,
    val records: List<RecordResponse>,
) {
    companion object {
        fun of(result: PullResult): PullResponse =
            PullResponse(
                version = result.version,
                hasMore = result.hasMore,
                routines = result.routines.map(RoutineResponse::of),
                schedules = result.schedules.map(ScheduleResponse::of),
                records = result.records.map(RecordResponse::of),
            )
    }
}

data class ScheduleJson(
    val type: String,
    // ISO 요일 번호(월=1..일=7) 오름차순
    val days: List<Int>,
) {
    companion object {
        const val WEEKDAYS = "weekdays"

        fun of(schedule: WeeklySchedule): ScheduleJson = ScheduleJson(WEEKDAYS, schedule.days.sorted())
    }
}

data class RoutineResponse(
    val id: String,
    val name: String,
    val targetCount: Int,
    val shortName: String?,
    val originalName: String?,
    val originalSchedule: ScheduleJson?,
    val originalTargetCount: Int?,
    val completionMethod: String,
    val deleted: Boolean,
    val deletedOn: String?,
    val clientUpdatedAt: String,
    val version: Long,
) {
    companion object {
        fun of(routine: SyncedRoutine): RoutineResponse =
            RoutineResponse(
                id = routine.id.toString(),
                name = routine.name,
                targetCount = routine.targetCount,
                shortName = routine.shortName,
                originalName = routine.originalName,
                originalSchedule = routine.originalSchedule?.let(ScheduleJson::of),
                originalTargetCount = routine.originalTargetCount,
                completionMethod = routine.completionMethod.name.lowercase(),
                deleted = routine.deletedOn != null,
                deletedOn = routine.deletedOn?.toString(),
                clientUpdatedAt = routine.clientUpdatedAt.toString(),
                version = routine.version,
            )
    }
}

data class ScheduleResponse(
    val routineId: String,
    val effectiveFrom: String,
    val schedule: ScheduleJson,
    val clientUpdatedAt: String,
    val version: Long,
) {
    companion object {
        fun of(schedule: RoutineSchedule): ScheduleResponse =
            ScheduleResponse(
                routineId = schedule.routineId.toString(),
                effectiveFrom = schedule.effectiveFrom.toString(),
                schedule = ScheduleJson.of(schedule.schedule),
                clientUpdatedAt = schedule.clientUpdatedAt.toString(),
                version = schedule.version,
            )
    }
}

data class RecordResponse(
    val routineId: String,
    val date: String,
    val count: Int,
    val targetCount: Int,
    val clientUpdatedAt: String,
    // 앱이 다음 push의 baseVersion으로 쓴다
    val version: Long,
) {
    companion object {
        fun of(record: DayRecord): RecordResponse =
            RecordResponse(
                routineId = record.routineId.toString(),
                date = record.date.toString(),
                count = record.count,
                targetCount = record.targetCount,
                clientUpdatedAt = record.clientUpdatedAt.toString(),
                version = record.version,
            )
    }
}

data class SyncErrorResponse(
    val code: String,
)
