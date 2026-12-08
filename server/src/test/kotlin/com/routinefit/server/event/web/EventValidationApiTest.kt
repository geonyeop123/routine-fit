package com.routinefit.server.event.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Instant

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
        listOf("AppActive", "1st_open", "app-active", "", "a".repeat(65), "app\u0000active").forEach { name ->
            assertOnlyInvalidRejected(eventJson(name = name))
        }
    }

    @Test
    fun `오프셋 없는 시각은 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected(eventJson(occurredAt = "2023-11-15T07:13:20"))
        assertOnlyInvalidRejected(eventJson(occurredAt = "2023-11-15"))
    }

    @Test
    fun `2000년보다 이른 시각은 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected(eventJson(occurredAt = "1999-12-31T23:59:59.999999Z"))
        // DB 범위를 넘는 값도 묶음 전체를 500으로 만들지 않고 그 이벤트만 거절한다
        assertOnlyInvalidRejected(eventJson(occurredAt = "-999999999-01-01T00:00:00Z"))
    }

    @Test
    fun `2000년 첫 순간부터 받고 아주 먼 미래는 받은 시각으로 바꿔 받는다`() {
        val issued = client.createAnonymous()

        val response =
            client.postEvents(
                issued.accessToken,
                batchJson(
                    listOf(
                        eventJson(occurredAt = "2000-01-01T00:00:00Z"),
                        eventJson(occurredAt = "+999999999-12-31T23:59:59Z"),
                    ),
                ),
            )

        assertThat(response.body).isEqualTo(json("""{"accepted":2,"duplicates":0,"rejected":0}"""))
        assertThat(eventRows(jdbc, issued.accountId).map { it.occurredAt })
            .containsExactly(Instant.parse("2000-01-01T00:00:00Z"), MutableClock.START)
    }

    @Test
    fun `props 값에 NUL 문자가 있으면 그 이벤트만 거절한다`() {
        // JSON 이스케이프 \u0000은 jsonb가 받지 않는다. 배열 안 문자열도 본다
        assertOnlyInvalidRejected(eventJson(props = """{"k":"a\u0000b"}"""))
        assertOnlyInvalidRejected(eventJson(props = """{"k":{"list":[1,"\u0000"]}}"""))
    }

    @Test
    fun `props 키에 NUL 문자가 있으면 그 이벤트만 거절한다`() {
        assertOnlyInvalidRejected(eventJson(props = """{"a\u0000":"v"}"""))
        assertOnlyInvalidRejected(eventJson(props = """{"k":{"b\u0000":1}}"""))
    }

    @Test
    fun `props 문자열에 NUL처럼 보이는 글자만 있으면 받아들인다`() {
        val issued = client.createAnonymous()

        // 역슬래시와 u0000 글자일 뿐 NUL 문자가 아니다
        val response = client.postEvents(issued.accessToken, batchJson(listOf(eventJson(props = """{"k":"\\u0000"}"""))))

        assertThat(response.body).isEqualTo(json("""{"accepted":1,"duplicates":0,"rejected":0}"""))
        assertThat(eventRows(jdbc, issued.accountId).single().props).isEqualTo(json("""{"k":"\\u0000"}"""))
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

    @Test
    fun `props와 appVersion에 짝 없는 서로게이트가 있어도 500이 아니다`() {
        // DB 드라이버가 UTF-8로 바꿀 때 짝 없는 서로게이트를 ?로 바꾸므로 저장 오류가 나지 않는다
        // 테스트 본문에는 JSON 이스케이프 글자로 넣는다. 실제 서로게이트 문자를 넣으면 클라이언트가 보내기 전에 ?로 바꾼다
        assertStoredOnce(batchJson(listOf(eventJson(props = """{"k":"\ud800"}""")))) { row ->
            assertThat(row.props).isEqualTo(json("""{"k":"?"}"""))
        }
        assertStoredOnce("""{"platform":"ios","appVersion":"1.\ud800","events":[${eventJson()}]}""") { row ->
            assertThat(row.appVersion).isEqualTo("1.?")
        }
    }

    @Test
    fun `props의 큰 지수 숫자가 500을 만들지 않는다`() {
        // double로 넘쳐 무한대가 되고, Jackson이 JSON 문자열 "Infinity"로 적으므로 jsonb가 받는다
        assertStoredOnce(batchJson(listOf(eventJson(props = """{"k":1e999999}""")))) { row ->
            assertThat(row.props).isEqualTo(json("""{"k":"Infinity"}"""))
        }
        assertStoredOnce(batchJson(listOf(eventJson(props = """{"k":-1e999999}""")))) { row ->
            assertThat(row.props).isEqualTo(json("""{"k":"-Infinity"}"""))
        }
    }

    @Test
    @ExtendWith(OutputCaptureExtension::class)
    fun `거절 로그는 묶음마다 한 줄로 수와 앞 3개만 남기고 이름은 64자까지만 남긴다`(output: CapturedOutput) {
        val issued = client.createAnonymous()
        // 대문자로 시작하는 이름은 형식에 맞지 않아 거절된다
        val invalid = listOf(eventJson(name = "B".repeat(200))) + (1..4).map { eventJson(name = "Bad$it") }

        val response = client.postEvents(issued.accessToken, batchJson(listOf(eventJson()) + invalid))

        assertThat(response.body).isEqualTo(json("""{"accepted":1,"duplicates":0,"rejected":5}"""))
        val lines = output.out.lines().filter { "거절했다" in it }
        assertThat(lines).hasSize(1)
        assertThat(lines.single()).contains("이벤트 5개를 거절했다. 앞 3개:", "name=\"Bad1\"", "name=\"Bad2\"")
        assertThat(lines.single()).doesNotContain("Bad3", "Bad4")
        // JSON 표기(따옴표 포함) 앞 64자 뒤에 …를 붙인다
        assertThat(lines.single()).contains("name=\"${"B".repeat(63)}…")
        assertThat(output.out).doesNotContain("B".repeat(64))
    }

    // 이벤트 하나짜리 묶음을 새 계정으로 보내 그대로 저장되는지 보고, 저장된 행을 넘겨 확인하게 한다
    private fun assertStoredOnce(
        body: String,
        check: (EventRow) -> Unit,
    ) {
        val issued = client.createAnonymous()

        val response = client.postEvents(issued.accessToken, body)

        assertThat(response.status).withFailMessage("본문 %s의 응답: %s", body, response).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":1,"duplicates":0,"rejected":0}"""))
        check(eventRows(jdbc, issued.accountId).single())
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
