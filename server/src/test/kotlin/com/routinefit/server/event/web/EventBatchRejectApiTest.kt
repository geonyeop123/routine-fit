package com.routinefit.server.event.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient

class EventBatchRejectApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `JSON이 깨지면 400`() {
        assertBatchRejected("""{"platform":"ios","appVersion":"1.0.0","events":[""")
    }

    @Test
    fun `본문이 객체가 아니면 400`() {
        assertBatchRejected("[${eventJson()}]")
    }

    @Test
    fun `events가 없으면 400`() {
        assertBatchRejected("""{"platform":"ios","appVersion":"1.0.0"}""")
    }

    @Test
    fun `events가 배열이 아니고 객체면 400`() {
        assertBatchRejected("""{"platform":"ios","appVersion":"1.0.0","events":${eventJson()}}""")
    }

    @Test
    fun `이벤트가 101개면 400`() {
        assertBatchRejected(batchJson(List(101) { eventJson() }))
    }

    @Test
    fun `platform이 ios·android가 아니면 400`() {
        assertBatchRejected(batchJson(listOf(eventJson()), platform = "web"))
        assertBatchRejected(batchJson(listOf(eventJson()), platform = "IOS"))
    }

    @Test
    fun `appVersion이 비었거나 32자를 넘으면 400`() {
        assertBatchRejected(batchJson(listOf(eventJson()), appVersion = ""))
        assertBatchRejected(batchJson(listOf(eventJson()), appVersion = "1".repeat(33)))
        assertBatchRejected("""{"platform":"ios","appVersion":1,"events":[${eventJson()}]}""")
    }

    @Test
    fun `appVersion에 NUL 문자가 있으면 400`() {
        // text 열이 NUL을 받지 않으므로 저장 단계의 500이 되기 전에 막는다
        assertBatchRejected(batchJson(listOf(eventJson()), appVersion = "1.0\u0000"))
    }

    @Test
    fun `본문이 1MiB를 넘으면 400`() {
        // 이벤트는 유효하고 묶음 밖의 필드로만 크기를 채워, 크기 제한 하나로 거절되는지 본다
        val padding = "x".repeat(1_048_576)
        assertBatchRejected("""{"platform":"ios","appVersion":"1.0.0","padding":"$padding","events":[${eventJson()}]}""")
    }

    @Test
    fun `이벤트가 100개면 모두 받는다`() {
        val issued = client.createAnonymous()

        val response = client.postEvents(issued.accessToken, batchJson(List(100) { eventJson() }, appVersion = "1".repeat(32)))

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":100,"duplicates":0,"rejected":0}"""))
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(100)
    }

    @Test
    fun `빈 배열은 200과 모두 0을 준다`() {
        val issued = client.createAnonymous()

        val response = client.postEvents(issued.accessToken, batchJson(emptyList()))

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":0,"duplicates":0,"rejected":0}"""))
    }

    private fun assertBatchRejected(body: String) {
        val issued = client.createAnonymous()

        val response = client.postEvents(issued.accessToken, body)

        assertThat(response.status).withFailMessage("본문 %s의 응답: %s", body.take(200), response).isEqualTo(400)
        assertThat(response.body).isEqualTo(json("""{"code":"INVALID_REQUEST"}"""))
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(0)
    }
}
