package com.routinefit.server.event.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient

class EventValidationApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `원소가 객체가 아니면 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected("\"app_active\"")
        assertOnlyInvalidRejected("[]")
    }

    @Test
    fun `id가 UUID가 아니면 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected(eventJson(id = "not-a-uuid"))
        assertOnlyInvalidRejected(eventJson().replace(Regex("\"id\":\"[^\"]+\""), "\"id\":1"))
    }

    @Test
    fun `이름이 형식에 맞지 않으면 그 이벤트만 거절한다`() {
        listOf("AppActive", "1st_open", "app-active", "", "a".repeat(65)).forEach { name ->
            assertOnlyInvalidRejected(eventJson(name = name))
        }
    }

    @Test
    fun `오프셋 없는 시각은 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected(eventJson(occurredAt = "2023-11-15T07:13:20"))
        assertOnlyInvalidRejected(eventJson(occurredAt = "2023-11-15"))
    }

    @Test
    fun `props가 객체가 아니면 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected(eventJson(props = "[1]"))
        assertOnlyInvalidRejected(eventJson(props = "\"x\""))
    }

    @Test
    fun `props가 4096바이트를 넘으면 그 이벤트만 거절한다`() {
        // {"k":""} 8바이트 + 한글 1363자 × 3바이트 = 4097바이트. 글자 수로는 4096에 한참 못 미친다
        assertOnlyInvalidRejected(eventJson(props = """{"k":"${"가".repeat(1363)}"}"""))
    }

    @Test
    fun `props가 4096바이트면 받아들인다`() {
        val issued = client.createAnonymous()

        val response =
            client.postEvents(
                issued.accessToken,
                batchJson(listOf(eventJson(), eventJson(props = """{"k":"${"a".repeat(4088)}"}"""))),
            )

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":2,"duplicates":0,"rejected":0}"""))
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(2)
    }

    // 유효한 이벤트 하나와 함께 보내 나머지는 저장되는지 본다
    private fun assertOnlyInvalidRejected(invalid: String) {
        val issued = client.createAnonymous()

        val response = client.postEvents(issued.accessToken, batchJson(listOf(eventJson(), invalid)))

        assertThat(response.status).withFailMessage("거절 대상 %s의 응답: %s", invalid, response).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":1,"duplicates":0,"rejected":1}"""))
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(1)
    }
}
