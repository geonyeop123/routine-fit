package com.routinefit.server.sync.application

import com.routinefit.server.account.application.AccountService
import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.sync.domain.CompletionMethod
import com.routinefit.server.sync.domain.SyncRepository
import com.routinefit.server.sync.domain.SyncedRoutine
import com.routinefit.server.sync.web.EDITED_AT
import com.routinefit.server.sync.web.push
import com.routinefit.server.sync.web.pushJson
import com.routinefit.server.sync.web.routineJson
import com.routinefit.server.sync.web.routineRow
import com.routinefit.server.sync.web.syncVersion
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Instant
import java.util.UUID

// 두 계정이 같은 루틴 id를 동시에 처음 올리면 둘 다 미리 확인에서 "없음"을 본다.
// 그 경합은 재현하기 어려워, 미리 확인을 지나친 상태를 만들어 저장 단계의 계정 조건을 확인한다
class SyncRoutineOwnershipTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val repo: SyncRepository,
    @Autowired private val accounts: AccountService,
    @Autowired private val clock: Clock,
    @Autowired transactionManager: PlatformTransactionManager,
) : IntegrationTest() {
    private val tx = TransactionTemplate(transactionManager)

    @Test
    fun `다른 계정이 가진 루틴 id로 저장하면 아무것도 쓰지 않는다`() {
        val (ownerId, routineId) = routineOfAnotherAccount()
        val before = routineRow(jdbc, routineId.toString())
        val other = UUID.fromString(client.createAnonymous().accountId)

        val wrote = tx.execute { repo.upsertRoutine(routine(routineId, other), Instant.now(clock)) }

        assertThat(wrote).isFalse()
        val after = routineRow(jdbc, routineId.toString())!!
        assertThat(after).isEqualTo(before)
        assertThat(after.accountId).isEqualTo(ownerId)
    }

    @Test
    fun `미리 확인을 지나쳐도 다른 계정의 루틴은 INVALID로 거절하고 sync_version을 올리지 않는다`() {
        val (_, routineId) = routineOfAnotherAccount()
        val before = routineRow(jdbc, routineId.toString())
        val other = client.createAnonymous().accountId
        // 다른 계정의 행이 미리 확인 뒤에 커밋된 것처럼 조회가 늘 "없음"을 준다
        val racing =
            SyncService(
                object : SyncRepository by repo {
                    override fun findRoutine(id: UUID): SyncedRoutine? = null
                },
                accounts,
                clock,
            )

        val result = tx.execute { racing.push(UUID.fromString(other), input(routineId)) }

        assertThat(result.rejected).containsExactly(Rejection.routine(routineId.toString(), RejectReason.INVALID))
        assertThat(result.version).isEqualTo(0)
        assertThat(syncVersion(jdbc, other)).isEqualTo(0)
        assertThat(routineRow(jdbc, routineId.toString())).isEqualTo(before)
    }

    // 루틴 하나를 올린 다른 계정과 그 루틴 id
    private fun routineOfAnotherAccount(): Pair<UUID, UUID> {
        val owner = client.createAnonymous()
        val id = UUID.randomUUID()
        client.push(owner.accessToken, pushJson(routines = listOf(routineJson(id.toString()))))
        return UUID.fromString(owner.accountId) to id
    }

    private fun routine(
        id: UUID,
        accountId: UUID,
    ): SyncedRoutine =
        SyncedRoutine(
            id = id,
            accountId = accountId,
            name = "남의 이름",
            targetCount = 5,
            shortName = null,
            originalName = null,
            originalSchedule = null,
            originalTargetCount = null,
            completionMethod = CompletionMethod.MANUAL,
            deletedOn = null,
            clientUpdatedAt = EDITED_AT.plusSeconds(60),
            version = 1,
        )

    private fun input(id: UUID): PushInput =
        PushInput(
            sentAt = Instant.now(clock),
            routines =
                listOf(
                    RoutineInput(
                        id = id,
                        name = "남의 이름",
                        targetCount = 5,
                        shortName = null,
                        originalName = null,
                        originalSchedule = null,
                        originalTargetCount = null,
                        completionMethod = CompletionMethod.MANUAL,
                        deletedOn = null,
                        clientUpdatedAt = EDITED_AT.plusSeconds(60),
                    ),
                ),
            schedules = emptyList(),
            records = emptyList(),
        )
}
