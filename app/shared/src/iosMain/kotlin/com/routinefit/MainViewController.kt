package com.routinefit

import androidx.compose.ui.window.ComposeUIViewController
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.routinefit.account.KeychainTokenStore
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.root.AppGraph
import com.routinefit.root.DATABASE_NAME
import io.ktor.client.engine.darwin.Darwin
import platform.UIKit.UIViewController

/** 프로세스에 하나뿐인 [AppGraph]. 계정 세션의 Mutex와 DB 연결은 한 그래프 안에서만 한 줄로 서므로 그래프를 둘 만들지 않는다. */
private var processGraph: AppGraph? = null

/**
 * iOS 진입점. Swift가 Info.plist의 서버 주소를 넘긴다. Darwin 엔진, 키체인 저장소, SQLite 드라이버로 [AppGraph]를 만든다.
 * 여러 번 불려도 그래프는 처음 한 번만 만들고, 그때의 [baseUrl]을 계속 쓴다.
 *
 * iOS 앱(Swift)이 이 이름으로 호출하므로 함수 이름 규칙에서 제외한다.
 */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(baseUrl: String): UIViewController {
    val graph =
        processGraph ?: AppGraph(
            baseUrl = baseUrl,
            engine = Darwin.create(),
            store = KeychainTokenStore(),
            driver = NativeSqliteDriver(RoutineFitDatabase.Schema, DATABASE_NAME),
        ).also { processGraph = it }
    return ComposeUIViewController { App(graph) }
}
