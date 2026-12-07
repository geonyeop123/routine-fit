package com.routinefit

import androidx.compose.ui.window.ComposeUIViewController

// iOS 앱(Swift)이 이 이름으로 호출하므로 함수 이름 규칙에서 제외한다
@Suppress("ktlint:standard:function-naming")
fun MainViewController() = ComposeUIViewController { App() }
