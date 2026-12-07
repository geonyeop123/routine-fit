package com.routinefit.server.support

import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Import
import org.testcontainers.postgresql.PostgreSQLContainer

// 서버 전체를 띄우는 통합 테스트의 부모. 상속하면 실제 포트·Postgres·고칠 수 있는 Clock이 붙는다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(TestClockConfig::class)
abstract class IntegrationTest {
    // 컨텍스트는 테스트 클래스끼리 공유되므로 앞 테스트가 옮긴 시각을 되돌린다
    @BeforeEach
    fun resetClock(
        @Autowired clock: MutableClock,
    ) {
        clock.set(MutableClock.START)
    }

    companion object {
        // 컨테이너를 모든 통합 테스트가 함께 쓴다. JVM이 끝나면 Testcontainers가 정리한다
        @ServiceConnection
        @JvmStatic
        val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:17").apply { start() }
    }
}
