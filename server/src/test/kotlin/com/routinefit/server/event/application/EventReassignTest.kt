package com.routinefit.server.event.application

import com.routinefit.server.event.RetentionFixture
import com.routinefit.server.event.cohortDate
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import java.util.UUID

class EventReassignTest(
    @Autowired private val service: EventService,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    private val fixture = RetentionFixture(jdbc)

    @BeforeEach
    fun clearEvents() {
        jdbc.sql("truncate event").update()
    }

    @Test
    fun `다시 설치한 계정의 이벤트를 옮기면 원래 코호트가 유지되고 새 코호트가 생기지 않는다`() {
        val c = fixture.today().minusDays(40)
        val a1 = UUID.randomUUID()
        val a2 = UUID.randomUUID()
        fixture.insertEvent(a1, "first_open", c)
        fixture.insertEvent(a2, "first_open", c.plusDays(5))
        fixture.insertEvent(a2, "app_active", c.plusDays(7))

        val moved = service.reassignAccount(a2, a1)

        assertThat(moved).isEqualTo(2)
        val rows = fixture.retention()
        assertThat(rows).hasSize(1)
        val row = rows.single()
        assertThat(row.cohortDate()).isEqualTo(c)
        assertThat(row["users"]).isEqualTo(1L)
        assertThat(row["d7_users"]).isEqualTo(1L)
    }
}
