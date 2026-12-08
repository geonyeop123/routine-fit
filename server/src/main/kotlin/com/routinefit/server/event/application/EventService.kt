package com.routinefit.server.event.application

import com.routinefit.server.account.application.AccountService
import com.routinefit.server.event.domain.Event
import com.routinefit.server.event.domain.EventRepository
import com.routinefit.server.event.domain.EventRules
import com.routinefit.server.event.domain.Platform
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class EventService(
    private val events: EventRepository,
    private val accounts: AccountService,
    private val clock: Clock,
) {
    // 묶음 전체를 한 트랜잭션에 넣는다. DB 오류면 모두 롤백되므로 앱이 같은 묶음을 다시 보내도 안전하다.
    // 계정 행의 공유 잠금도 이 트랜잭션 끝까지 잡아, 삭제·합치기가 이벤트를 옮기는 동안 원래 계정 id로 행이 새로 생기지 않게 한다
    @Transactional
    fun record(
        accountId: UUID,
        platform: Platform,
        appVersion: String,
        events: List<EventInput>,
    ): RecordResult {
        if (!accounts.lockIfActive(accountId)) throw UnknownAccountException()

        // 받은 시각은 한 번 읽어 묶음 전체에 쓴다
        val receivedAt = now()
        // 겹치는 id를 다른 순서로 넣는 동시 요청이 서로의 행을 기다리는 교착을 막으려고 id 순으로 넣는다(같은 id는 앞선 것이 먼저)
        val accepted =
            events.sortedBy { it.id }.count { input ->
                val occurrence = EventRules.occurrence(input.occurredAt, receivedAt)
                this.events.insertIfAbsent(
                    Event(
                        id = input.id,
                        accountId = accountId,
                        name = input.name,
                        propsJson = input.propsJson,
                        occurredAt = occurrence.at,
                        localDate = occurrence.localDate,
                        receivedAt = receivedAt,
                        platform = platform,
                        appVersion = appVersion,
                    ),
                )
            }
        return RecordResult(accepted = accepted, duplicates = events.size - accepted)
    }

    /**
     * from 계정의 이벤트를 모두 to 계정으로 옮기고 옮긴 행 수를 돌려준다.
     * 다시 설치한 로그인 사용자가 새 코호트로 잡히지 않게 하는 용도다(로그인 합치기, 계정 삭제 때 무작위 대체 id로 바꾸기).
     *
     * 옮기기 전에 from 계정 행을 FOR UPDATE로 잠근다. 그래서 진행 중인 수집(공유 잠금)이 끝난 뒤에 옮긴다.
     * 호출자(#9)는 트랜잭션을 열고 그 안에서 이 메서드를 부르고 from 계정의 상태도 바꾼다. 잠금이 커밋까지 이어지므로 옮긴 뒤 온 수집은 바뀐 상태를 보고 401이 된다.
     * 트랜잭션 없이 부르면 옮기기만 커밋되고 잠금이 풀려 수집이 옛 계정 id로 다시 행을 만들 수 있으므로 IllegalTransactionStateException을 던진다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun reassignAccount(
        from: UUID,
        to: UUID,
    ): Int {
        accounts.lockForMove(from)
        return events.reassignAccount(from, to)
    }

    // DB(timestamptz)가 마이크로초까지만 두므로 시각을 맞춘다
    private fun now(): Instant = Instant.now(clock).truncatedTo(ChronoUnit.MICROS)
}

// 형식 검증을 마친 이벤트 하나. propsJson은 JSON 객체를 직렬화한 문자열이다
data class EventInput(
    val id: UUID,
    val name: String,
    val occurredAt: OffsetDateTime,
    val propsJson: String,
)

data class RecordResult(
    val accepted: Int,
    val duplicates: Int,
)

// 토큰의 계정이 없거나 삭제됐다. 그 토큰으로는 아무것도 기록할 수 없다
class UnknownAccountException : RuntimeException("없거나 삭제된 계정")
