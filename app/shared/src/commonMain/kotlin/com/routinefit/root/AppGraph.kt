package com.routinefit.root

import app.cash.sqldelight.db.SqlDriver
import com.routinefit.account.AccountApi
import com.routinefit.account.AccountSession
import com.routinefit.account.TokenStore
import com.routinefit.account.createAuthenticatedClient
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.routine.RoutineRepository
import com.routinefit.routine.data.SqlDelightRoutineRepository
import com.routinefit.rule.logicalDate
import com.routinefit.today.DayRecordRepository
import com.routinefit.today.data.SqlDelightDayRecordRepository
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * 앱 객체를 조립한다. 플랫폼 진입점이 서버 주소, HTTP 엔진, 토큰 저장소, 로컬 DB 드라이버를 만들어 넘긴다.
 * 프로세스에 하나만 만든다(DB 연결과 계정 세션이 하나여야 한다).
 *
 * 두 클라이언트는 [engine]을 함께 쓴다. 엔진 수명은 이 그래프를 만든 쪽이 관리한다.
 * [accountSession]은 네트워크 호출 동안 Mutex를 잡고 있으므로 두 클라이언트 모두 요청 시간 초과를 둔다.
 */
class AppGraph(
    baseUrl: String,
    engine: HttpClientEngine,
    store: TokenStore,
    driver: SqlDriver,
) {
    private val unauthenticatedClient: HttpClient = HttpClient(engine) { requestTimeout() }

    val accountSession: AccountSession = AccountSession(AccountApi(unauthenticatedClient, baseUrl), store)

    /** 우리 서버 API 전용. 모든 요청에 액세스 토큰을 붙이므로 다른 주소에 쓰지 않는다. */
    val authenticatedClient: HttpClient =
        createAuthenticatedClient(engine, baseUrl, accountSession) { requestTimeout() }

    private val clock: Clock = Clock.System
    private val db = RoutineFitDatabase(driver)

    /** 지금의 논리 날짜. 하루는 [DAY_START_HOUR]시에 시작한다. */
    val today: () -> LocalDate = { logicalDate(clock.now(), TimeZone.currentSystemDefault(), DAY_START_HOUR) }

    val routineRepository: RoutineRepository =
        SqlDelightRoutineRepository(
            db = db,
            clock = clock,
            dispatcher = Dispatchers.Default,
            today = today,
        )

    val dayRecordRepository: DayRecordRepository =
        SqlDelightDayRecordRepository(db = db, clock = clock, dispatcher = Dispatchers.Default)
}

/** 하루가 시작되는 시각(시). 이 시각 전의 기록은 전날로 센다. */
const val DAY_START_HOUR = 4

/** 로컬 DB 파일 이름. Android·iOS 진입점이 드라이버를 만들 때 쓴다. */
const val DATABASE_NAME = "routinefit.db"

private const val REQUEST_TIMEOUT_MILLIS = 30_000L

private fun HttpClientConfig<*>.requestTimeout() {
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
    }
}
