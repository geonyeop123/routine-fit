package com.routinefit.server.sync.domain

import kotlin.math.max

// 저장된 값과 들어온 값을 합친다. 시각은 모두 시계 보정을 거친 값이다.
// null = 저장 값 그대로(쓰지 않고 버전도 올리지 않는다). 그래서 재전송은 보정 시각이 조금 달라도 no-op이다.
// 돌려준 값의 version은 의미가 없다. 호출자가 새 버전을 채운다.
object SyncMerge {
    // 나중 수정 승리(엄격히 늦을 때만). 삭제는 시각과 상관없이 이기고 되돌아가지 않으며, 두 삭제일 중 이른 날을 남긴다
    fun routine(
        stored: SyncedRoutine?,
        incoming: SyncedRoutine,
    ): SyncedRoutine? {
        if (stored == null) return incoming
        val winner = if (incoming.clientUpdatedAt > stored.clientUpdatedAt) incoming else stored
        val merged =
            winner.copy(
                deletedOn = listOfNotNull(stored.deletedOn, incoming.deletedOn).minOrNull(),
                clientUpdatedAt = maxOf(stored.clientUpdatedAt, incoming.clientUpdatedAt),
                version = stored.version,
            )
        val unchanged = merged.copy(clientUpdatedAt = stored.clientUpdatedAt) == stored
        return if (unchanged) null else merged
    }

    fun schedule(
        stored: RoutineSchedule?,
        incoming: RoutineSchedule,
    ): RoutineSchedule? {
        if (stored == null) return incoming
        val wins = incoming.clientUpdatedAt > stored.clientUpdatedAt && incoming.schedule != stored.schedule
        return if (wins) incoming else null
    }

    // 기기가 마지막으로 받은 버전(baseVersion)이 서버 버전과 같으면 그 기기가 최신을 보고 고친 것이라 그대로 쓴다.
    // 다르면 그 사이 다른 기기가 고쳤으므로 횟수는 큰 값, 목표 횟수는 나중 수정 승리로 합친다
    fun record(
        stored: DayRecord?,
        incoming: DayRecord,
        baseVersion: Long,
    ): DayRecord? {
        if (stored == null) return incoming
        val clientUpdatedAt = maxOf(stored.clientUpdatedAt, incoming.clientUpdatedAt)
        val merged =
            if (baseVersion == stored.version) {
                stored.copy(count = incoming.count, targetCount = incoming.targetCount, clientUpdatedAt = clientUpdatedAt)
            } else {
                val incomingIsLater = incoming.clientUpdatedAt > stored.clientUpdatedAt
                stored.copy(
                    count = max(stored.count, incoming.count),
                    targetCount = if (incomingIsLater) incoming.targetCount else stored.targetCount,
                    clientUpdatedAt = clientUpdatedAt,
                )
            }
        val unchanged = merged.count == stored.count && merged.targetCount == stored.targetCount
        return if (unchanged) null else merged
    }
}
