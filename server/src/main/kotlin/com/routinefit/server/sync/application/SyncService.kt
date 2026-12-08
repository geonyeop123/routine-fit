package com.routinefit.server.sync.application

import com.routinefit.server.account.application.AccountService
import com.routinefit.server.sync.domain.DayRecord
import com.routinefit.server.sync.domain.RoutineSchedule
import com.routinefit.server.sync.domain.SyncMerge
import com.routinefit.server.sync.domain.SyncRepository
import com.routinefit.server.sync.domain.SyncRules
import com.routinefit.server.sync.domain.SyncedRoutine
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class SyncService(
    private val repo: SyncRepository,
    private val accounts: AccountService,
    private val clock: Clock,
) {
    /**
     * 한 push를 한 트랜잭션에서 병합한다. 계정 행을 FOR UPDATE로 잠가 같은 계정의 push를 한 줄로 세우고,
     * 바뀐 행마다 다음 버전을 붙인 뒤 끝에 계정 sync_version을 마지막 버전으로 올린다.
     * 처리 순서는 routines → schedules → records, 각 배열 안은 키 순이다(교착 방지·결정적 결과). 같은 키는 보낸 순서대로 병합한다.
     */
    @Transactional
    fun push(
        accountId: UUID,
        input: PushInput,
    ): PushResult {
        val start = accounts.lockForSync(accountId) ?: throw UnknownSyncAccountException()
        val receivedAt = now()
        val push = Push(accountId, receivedAt, SyncRules.clockCorrection(input.sentAt, receivedAt), start)

        input.routines.sortedBy { it.id }.forEach { push.routine(it) }
        input.schedules.sortedWith(compareBy({ it.routineId }, { it.effectiveFrom })).forEach { push.schedule(it) }
        input.records.sortedWith(compareBy({ it.routineId }, { it.date })).forEach { push.record(it) }

        if (push.version != start) accounts.advanceSyncVersion(accountId, push.version)
        return PushResult(push.version, push.rejected, push.records.values.toList())
    }

    /**
     * version > since인 행을 버전 순으로 최대 한 페이지 준다. 세 테이블을 한 REPEATABLE READ 스냅샷에서 읽어
     * 문장 사이에 커밋된 push가 커서를 건너뛰게 하지 않는다.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun pull(
        accountId: UUID,
        since: Long,
    ): PullResult {
        val current = accounts.syncVersionIfActive(accountId) ?: throw UnknownSyncAccountException()
        // 테이블마다 한 행 더 읽어 다음 페이지가 있는지 안다
        val limit = SyncRules.MAX_PULL_ROWS + 1
        val routines = repo.routinesAfter(accountId, since, limit)
        val schedules = repo.schedulesAfter(accountId, since, limit)
        val records = repo.recordsAfter(accountId, since, limit)

        // 한 계정 안에서 버전은 행마다 다르다. 그래서 상위 한 페이지의 마지막 버전으로 자르면 정확히 한 페이지가 남는다
        val versions = (routines.map { it.version } + schedules.map { it.version } + records.map { it.version }).sorted()
        if (versions.size <= SyncRules.MAX_PULL_ROWS) return PullResult(current, false, routines, schedules, records)
        val last = versions[SyncRules.MAX_PULL_ROWS - 1]
        return PullResult(
            version = last,
            hasMore = true,
            routines = routines.filter { it.version <= last },
            schedules = schedules.filter { it.version <= last },
            records = records.filter { it.version <= last },
        )
    }

    // DB(timestamptz)가 마이크로초까지만 두므로 시각을 맞춘다
    private fun now(): Instant = Instant.now(clock).truncatedTo(ChronoUnit.MICROS)

    // push 한 번의 진행 상태. 바뀐 행마다 version을 하나씩 올린다
    private inner class Push(
        val accountId: UUID,
        val receivedAt: Instant,
        val correction: Duration,
        var version: Long,
    ) {
        val rejected = mutableListOf<Rejection>()

        // 기록은 pull 없이도 다음 push의 baseVersion을 알도록 병합 뒤 서버 값을 돌려준다
        val records = linkedMapOf<Pair<UUID, LocalDate>, DayRecord>()

        fun routine(input: RoutineInput) {
            val reject = { reason: RejectReason -> rejected += Rejection.routine(input.id.toString(), reason) }
            val at = correct(input.clientUpdatedAt) ?: return reject(RejectReason.INVALID)
            val stored = repo.findRoutine(input.id)
            // 병합은 이긴 쪽의 계정을 그대로 옮기므로 다른 계정의 루틴은 병합 전에 거절한다
            if (stored != null && stored.accountId != accountId) return reject(RejectReason.INVALID)
            val incoming =
                SyncedRoutine(
                    id = input.id,
                    accountId = accountId,
                    name = input.name,
                    targetCount = input.targetCount,
                    shortName = input.shortName,
                    originalName = input.originalName,
                    originalSchedule = input.originalSchedule,
                    originalTargetCount = input.originalTargetCount,
                    completionMethod = input.completionMethod,
                    deletedOn = input.deletedOn,
                    clientUpdatedAt = at,
                    version = 0,
                )
            val merged = SyncMerge.routine(stored, incoming) ?: return
            // 미리 확인 뒤에 다른 계정이 같은 id를 먼저 넣었으면 저장이 쓰지 않는다. 버전을 쓰지 않고 거절한다
            if (!repo.upsertRoutine(merged.copy(version = version + 1), receivedAt)) return reject(RejectReason.INVALID)
            version++
        }

        fun schedule(input: ScheduleInput) {
            val reject = { reason: RejectReason ->
                rejected += Rejection.schedule(input.routineId.toString(), input.effectiveFrom.toString(), reason)
            }
            val at = correct(input.clientUpdatedAt) ?: return reject(RejectReason.INVALID)
            val routine = repo.findRoutine(input.routineId) ?: return reject(RejectReason.UNKNOWN_ROUTINE)
            if (routine.accountId != accountId) return reject(RejectReason.INVALID)
            val incoming = RoutineSchedule(input.routineId, accountId, input.effectiveFrom, input.schedule, at, version = 0)
            val merged = SyncMerge.schedule(repo.findSchedule(input.routineId, input.effectiveFrom), incoming) ?: return
            repo.upsertSchedule(merged.copy(version = ++version), receivedAt)
        }

        // 지운 루틴의 기록도 받는다. 지우기 전에 한 체크가 늦게 올라올 수 있다
        fun record(input: RecordInput) {
            val reject = { reason: RejectReason ->
                rejected += Rejection.record(input.routineId.toString(), input.date.toString(), reason)
            }
            val at = correct(input.clientUpdatedAt) ?: return reject(RejectReason.INVALID)
            // 어느 기기의 오늘도 받은 시각의 UTC+14 날짜보다 늦지 않다
            if (input.date > SyncRules.latestRecordDate(receivedAt)) return reject(RejectReason.INVALID)
            val routine = repo.findRoutine(input.routineId) ?: return reject(RejectReason.UNKNOWN_ROUTINE)
            if (routine.accountId != accountId) return reject(RejectReason.INVALID)
            val incoming = DayRecord(accountId, input.routineId, input.date, input.targetCount, input.count, at, version = 0)
            val stored = repo.findRecord(accountId, input.routineId, input.date)
            val merged = SyncMerge.record(stored, incoming, input.baseVersion)?.copy(version = version + 1)
            if (merged != null) {
                repo.upsertRecord(merged, receivedAt)
                version++
            }
            // 병합이 null이면 저장 값 그대로다. 저장 값이 없으면 병합은 늘 들어온 값을 준다
            records[input.routineId to input.date] = merged ?: checkNotNull(stored)
        }

        // 기기 시계 오차를 보정한 시각. 보정이 2000년보다 앞으로 밀면 믿을 수 없는 시각이라 그 행을 거절한다(null)
        private fun correct(clientUpdatedAt: Instant): Instant? =
            SyncRules
                .correct(clientUpdatedAt, correction, receivedAt)
                .truncatedTo(ChronoUnit.MICROS)
                .takeIf { !it.isBefore(SyncRules.EARLIEST) }
    }
}
