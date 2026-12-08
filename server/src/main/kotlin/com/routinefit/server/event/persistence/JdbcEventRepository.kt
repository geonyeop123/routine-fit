package com.routinefit.server.event.persistence

import com.routinefit.server.event.domain.Event
import com.routinefit.server.event.domain.EventRepository
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcEventRepository(
    private val jdbc: JdbcClient,
) : EventRepository {
    // 동시에 온 같은 id도 한쪽만 들어간다. 다른 쪽은 먼저 넣은 트랜잭션이 끝나길 기다렸다가 0행을 받는다
    override fun insertIfAbsent(event: Event): Boolean =
        jdbc
            .sql(
                """
                insert into event (id, account_id, name, props, occurred_at, local_date, received_at, platform, app_version)
                values (:id, :accountId, :name, cast(:props as jsonb), :occurredAt, :localDate, :receivedAt, :platform, :appVersion)
                on conflict (id) do nothing
                """.trimIndent(),
            ).param("id", event.id)
            .param("accountId", event.accountId)
            .param("name", event.name)
            .param("props", event.propsJson)
            .param("occurredAt", event.occurredAt.toColumn())
            .param("localDate", event.localDate)
            .param("receivedAt", event.receivedAt.toColumn())
            .param("platform", event.platform.name.lowercase())
            .param("appVersion", event.appVersion)
            .update() == 1

    // 잠금은 호출자 몫이다. 이 메서드는 계정 행을 잠그지 않는다
    override fun reassignAccount(
        from: UUID,
        to: UUID,
    ): Int =
        jdbc
            .sql("update event set account_id = :to where account_id = :from")
            .param("from", from)
            .param("to", to)
            .update()
}
