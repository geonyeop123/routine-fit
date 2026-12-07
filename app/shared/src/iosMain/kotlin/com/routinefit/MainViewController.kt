package com.routinefit

import androidx.compose.ui.window.ComposeUIViewController
import com.routinefit.account.KeychainTokenStore
import com.routinefit.root.AppGraph
import io.ktor.client.engine.darwin.Darwin
import platform.UIKit.UIViewController

/** 프로세스에 하나뿐인 [AppGraph]. 계정 세션의 Mutex는 한 그래프 안에서만 발급·갱신을 한 줄로 세우므로 그래프를 둘 만들지 않는다. */
private var processGraph: AppGraph? = null

/**
 * iOS 진입점. Swift가 Info.plist의 서버 주소를 넘긴다. Darwin 엔진과 키체인 저장소로 [AppGraph]를 만든다.
 * 여러 번 불려도 그래프는 처음 한 번만 만들고, 그때의 [baseUrl]을 계속 쓴다.
 *
 * iOS 앱(Swift)이 이 이름으로 호출하므로 함수 이름 규칙에서 제외한다.
 */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(baseUrl: String): UIViewController {
    val graph = processGraph ?: AppGraph(baseUrl, Darwin.create(), KeychainTokenStore()).also { processGraph = it }
    return ComposeUIViewController { App(graph) }
}
