package com.routinefit.server.event.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class EventIngestApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `유효한 묶음은 200과 accepted n을 주고 토큰 계정으로 n행을 저장한다`() {
        val issued = client.createAnonymous()
        val accountId = UUID.fromString(issued.accountId)
        val active = UUID.randomUUID()
        val checked = UUID.randomUUID()

        val response =
            client.postEvents(
                issued.accessToken,
                batchJson(
                    listOf(
                        eventJson(active.toString(), "app_active", "2023-11-15T07:13:20+09:00", """{"source":"widget","count":2}"""),
                        eventJson(checked.toString(), "routine_checked", "2023-11-14T22:00:00Z", """{"nested":{"a":[1,"b"]}}"""),
                    ),
                    platform = "android",
                    appVersion = "1.2.3",
                ),
            )

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":2,"duplicates":0,"rejected":0}"""))
        assertThat(eventRows(jdbc, issued.accountId)).containsExactly(
            EventRow(
                id = checked,
                accountId = accountId,
                name = "routine_checked",
                props = json("""{"nested":{"a":[1,"b"]}}"""),
                occurredAt = Instant.parse("2023-11-14T22:00:00Z"),
                localDate = LocalDate.parse("2023-11-14"),
                receivedAt = MutableClock.START,
                platform = "android",
                appVersion = "1.2.3",
            ),
            EventRow(
                id = active,
                accountId = accountId,
                name = "app_active",
                props = json("""{"source":"widget","count":2}"""),
                occurredAt = Instant.parse("2023-11-14T22:13:20Z"),
                localDate = LocalDate.parse("2023-11-15"),
                receivedAt = MutableClock.START,
                platform = "android",
                appVersion = "1.2.3",
            ),
        )
    }

    @Test
    fun `local_date는 occurredAt의 오프셋 날짜다`() {
        val issued = client.createAnonymous()

        val response = client.postEvents(issued.accessToken, batchJson(listOf(eventJson(occurredAt = "2023-11-15T00:30:00+09:00"))))

        assertThat(response.status).isEqualTo(200)
        val row = eventRows(jdbc, issued.accountId).single()
        // UTC로는 14일이지만 기기 현지 날짜인 15일로 센다
        assertThat(row.occurredAt).isEqualTo(Instant.parse("2023-11-14T15:30:00Z"))
        assertThat(row.localDate).isEqualTo(LocalDate.parse("2023-11-15"))
    }

    @Test
    fun `props가 없으면 빈 객체로 저장한다`() {
        val issued = client.createAnonymous()

        val response =
            client.postEvents(
                issued.accessToken,
                batchJson(listOf(eventJson(props = null), eventJson(props = "null"))),
            )

        assertThat(response.body).isEqualTo(json("""{"accepted":2,"duplicates":0,"rejected":0}"""))
        assertThat(eventRows(jdbc, issued.accountId).map { it.props }).containsExactly(json("{}"), json("{}"))
    }

    @Test
    fun `5분 넘게 미래인 occurredAt은 받은 시각과 그 오프셋의 날짜로 저장한다`() {
        val issued = client.createAnonymous()
        val farFuture = UUID.randomUUID()
        val nearFuture = UUID.randomUUID()

        val response =
            client.postEvents(
                issued.accessToken,
                batchJson(
                    listOf(
                        // START + 1일. 받은 시각(START)을 +09:00으로 날짜화하면 15일이다(원래 값의 날짜는 16일)
                        eventJson(farFuture.toString(), occurredAt = "2023-11-16T07:13:20+09:00"),
                        // START + 정확히 5분. 허용치 안이라 원래 값과 원래 오프셋의 날짜(14일)를 그대로 쓴다
                        eventJson(nearFuture.toString(), occurredAt = "2023-11-14T12:18:20-10:00"),
                    ),
                ),
            )

        assertThat(response.body).isEqualTo(json("""{"accepted":2,"duplicates":0,"rejected":0}"""))
        val rows = eventRows(jdbc, issued.accountId).associateBy { it.id }
        assertThat(rows.getValue(farFuture).occurredAt).isEqualTo(MutableClock.START)
        assertThat(rows.getValue(farFuture).localDate).isEqualTo(LocalDate.parse("2023-11-15"))
        assertThat(rows.getValue(nearFuture).occurredAt).isEqualTo(Instant.parse("2023-11-14T22:18:20Z"))
        assertThat(rows.getValue(nearFuture).localDate).isEqualTo(LocalDate.parse("2023-11-14"))
    }
}
