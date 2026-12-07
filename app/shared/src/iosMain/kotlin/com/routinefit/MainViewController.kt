package com.routinefit

import androidx.compose.ui.window.ComposeUIViewController
import com.routinefit.account.KeychainTokenStore
import com.routinefit.root.AppGraph
import io.ktor.client.engine.darwin.Darwin
import platform.UIKit.UIViewController

// iOS 앱(Swift)이 이 이름으로 호출하므로 함수 이름 규칙에서 제외한다

/** iOS 진입점. Swift가 Info.plist의 서버 주소를 넘긴다. Darwin 엔진과 키체인 저장소로 [AppGraph]를 만든다. */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(baseUrl: String): UIViewController {
    val graph = AppGraph(baseUrl, Darwin.create(), KeychainTokenStore())
    return ComposeUIViewController { App(graph) }
}
