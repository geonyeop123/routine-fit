package com.routinefit.server.sync.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

class SyncRecordMergeApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `기준 버전이 같으면 더 작은 횟수도 그대로 저장한다`() {
        val (token, accountId, id) = routineOnServer()
        client.push(token, pushJson(records = listOf(recordJson(id, count = 3, targetCount = 3))))
        val seen = recordRow(jdbc, accountId, id)!!.version

        // 같은 기기가 최신 기록을 보고 한 번 되돌렸다
        val response =
            client.push(
                token,
                pushJson(records = listOf(recordJson(id, count = 2, targetCount = 3, baseVersion = seen, clientUpdatedAt = editedAt(60)))),
            )

        assertThat(response.body)
            .isEqualTo(json("""{"version":3,"rejected":[],"records":[${pushedRecordJson(id, count = 2, targetCount = 3, version = 3)}]}"""))
        val row = recordRow(jdbc, accountId, id)!!
        assertThat(row.count).isEqualTo(2)
        assertThat(row.version).isEqualTo(3)
    }

    @Test
    fun `push 응답의 기록 버전을 기준으로 바로 되돌리면 pull 없이도 되돌린 횟수가 남는다`() {
        val (token, accountId, id) = routineOnServer()
        val checked = client.push(token, pushJson(records = listOf(recordJson(id, count = 1, targetCount = 1))))

        assertThat(checked.body).isEqualTo(json("""{"version":2,"rejected":[],"records":[${pushedRecordJson(id, version = 2)}]}"""))

        // 위젯은 push만 한다. pull 없이 응답의 버전을 기준으로 체크를 되돌렸다
        val seen = checked.body["records"][0]["version"].longValue()
        client.push(
            token,
            pushJson(records = listOf(recordJson(id, count = 0, targetCount = 1, baseVersion = seen, clientUpdatedAt = editedAt(60)))),
        )

        assertThat(recordRow(jdbc, accountId, id)!!.count).isEqualTo(0)
    }

    @Test
    fun `기준 버전이 다르면 횟수는 큰 값이다`() {
        val (token, accountId, id) = routineOnServer()
        client.push(token, pushJson(records = listOf(recordJson(id, count = 3, targetCount = 5))))

        // 다른 기기가 서버 기록을 받기 전에 오프라인으로 더 적게 체크했다. 시각은 더 늦어도 횟수는 큰 값이 남는다
        val smaller =
            client.push(token, pushJson(records = listOf(recordJson(id, count = 2, targetCount = 5, clientUpdatedAt = editedAt(60)))))

        // 응답은 합친 뒤의 서버 값이다
        assertThat(smaller.body)
            .isEqualTo(json("""{"version":2,"rejected":[],"records":[${pushedRecordJson(id, count = 3, targetCount = 5, version = 2)}]}"""))
        assertThat(recordRow(jdbc, accountId, id)!!.count).isEqualTo(3)

        // 더 많이 체크한 기기는 시각이 더 일러도 그 횟수가 남는다
        val larger =
            client.push(token, pushJson(records = listOf(recordJson(id, count = 4, targetCount = 5, clientUpdatedAt = editedAt(-60)))))

        assertThat(larger.body)
            .isEqualTo(json("""{"version":3,"rejected":[],"records":[${pushedRecordJson(id, count = 4, targetCount = 5, version = 3)}]}"""))
        val row = recordRow(jdbc, accountId, id)!!
        assertThat(row.count).isEqualTo(4)
        assertThat(row.version).isEqualTo(3)
    }

    @Test
    fun `기준 버전이 다르면 목표 횟수는 나중 수정 쪽이다`() {
        val (token, accountId, id) = routineOnServer()
        client.push(token, pushJson(records = listOf(recordJson(id, count = 1, targetCount = 3))))

        client.push(token, pushJson(records = listOf(recordJson(id, count = 1, targetCount = 5, clientUpdatedAt = editedAt(60)))))
        assertThat(recordRow(jdbc, accountId, id)!!.targetCount).isEqualTo(5)

        // 더 이른 수정의 목표 횟수는 지고, 횟수는 큰 값으로 합친다
        val response =
            client.push(token, pushJson(records = listOf(recordJson(id, count = 2, targetCount = 7, clientUpdatedAt = editedAt(30)))))

        assertThat(response.body)
            .isEqualTo(json("""{"version":4,"rejected":[],"records":[${pushedRecordJson(id, count = 2, targetCount = 5, version = 4)}]}"""))
        val row = recordRow(jdbc, accountId, id)!!
        assertThat(row.targetCount).isEqualTo(5)
        assertThat(row.count).isEqualTo(2)
        assertThat(row.clientUpdatedAt).isEqualTo(EDITED_AT.plusSeconds(60))
    }

    @Test
    fun `같은 기록 push를 두 번 보내면 두 번째는 행과 sync_version을 바꾸지 않는다`() {
        val (token, accountId, id) = routineOnServer()
        val body = pushJson(records = listOf(recordJson(id, count = 2, targetCount = 3)))
        val first = client.push(token, body)
        val stored = recordRow(jdbc, accountId, id)!!

        val second = client.push(token, body)

        val expected = json("""{"version":2,"rejected":[],"records":[${pushedRecordJson(id, count = 2, targetCount = 3, version = 2)}]}""")
        assertThat(first.body).isEqualTo(expected)
        // 바뀌지 않은 재전송도 서버 값을 준다
        assertThat(second.body).isEqualTo(expected)
        assertThat(recordRow(jdbc, accountId, id)).isEqualTo(stored)
        assertThat(syncVersion(jdbc, accountId)).isEqualTo(2)
    }

    @Test
    fun `루틴과 기록을 한 push에 보내면 기록이 저장된다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()

        val response =
            client.push(
                issued.accessToken,
                pushJson(routines = listOf(routineJson(id)), records = listOf(recordJson(id, count = 1, targetCount = 2))),
            )

        assertThat(response.body)
            .isEqualTo(json("""{"version":2,"rejected":[],"records":[${pushedRecordJson(id, targetCount = 2, version = 2)}]}"""))
        val row = recordRow(jdbc, issued.accountId, id)!!
        assertThat(row.count).isEqualTo(1)
        assertThat(row.targetCount).isEqualTo(2)
        assertThat(row.version).isEqualTo(2)
    }

    @Test
    fun `지운 루틴의 기록도 저장한다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(issued.accessToken, pushJson(routines = listOf(routineJson(id, deleted = true, deletedOn = TODAY))))

        // 지우기 전에 한 체크가 늦게 올라왔다
        val response = client.push(issued.accessToken, pushJson(records = listOf(recordJson(id, date = "2023-11-13", count = 1))))

        assertThat(response.body)
            .isEqualTo(json("""{"version":2,"rejected":[],"records":[${pushedRecordJson(id, date = "2023-11-13", version = 2)}]}"""))
        assertThat(recordRow(jdbc, issued.accountId, id, "2023-11-13")!!.count).isEqualTo(1)
    }

    private data class Owner(
        val token: String,
        val accountId: String,
        val routineId: String,
    )

    // 루틴 하나를 올린 계정. 루틴이 버전 1을 쓴다
    private fun routineOnServer(): Owner {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(issued.accessToken, pushJson(routines = listOf(routineJson(id))))
        return Owner(issued.accessToken, issued.accountId, id)
    }
}
