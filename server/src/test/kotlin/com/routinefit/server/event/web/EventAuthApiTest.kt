package com.routinefit.server.event.web

import com.routinefit.server.account.web.AccessTokenFactory
import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

class EventAuthApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val accessTokens: AccessTokenFactory,
) : IntegrationTest() {
    @Test
    fun `토큰이 없으면 401이고 저장하지 않는다`() {
        val id = UUID.randomUUID()

        val response = client.postEvents(null, batchJson(listOf(eventJson(id.toString()))))

        assertThat(response.status).isEqualTo(401)
        assertThat(countById(id)).isEqualTo(0)
    }

    @Test
    fun `삭제된 계정의 토큰이면 401과 invalid_token을 주고 저장하지 않는다`() {
        val issued = client.createAnonymous()
        jdbc
            .sql("update account set status = 'deleted' where id = :id")
            .param("id", UUID.fromString(issued.accountId))
            .update()

        val result = client.eventsRequest(issued.accessToken, batchJson(listOf(eventJson()))).returnResult(String::class.java)

        assertThat(result.status.value()).isEqualTo(401)
        assertThat(result.responseHeaders.getFirst(HttpHeaders.WWW_AUTHENTICATE)).contains("invalid_token")
        assertThat(result.responseBody).isNullOrEmpty()
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(0)
    }

    @Test
    fun `없는 계정 id로 서명한 토큰이면 401이고 저장하지 않는다`() {
        val missing = UUID.randomUUID()
        val token = accessTokens.issue(missing).value

        val response = client.postEvents(token, batchJson(listOf(eventJson())))

        assertThat(response.status).isEqualTo(401)
        assertThat(countEvents(jdbc, missing.toString())).isEqualTo(0)
    }

    private fun countById(id: UUID): Long =
        jdbc
            .sql("select count(*) from event where id = :id")
            .param("id", id)
            .query(Long::class.javaObjectType)
            .single()
}
