package com.routinefit.root

import android.content.Context
import com.routinefit.account.KeystoreTokenStore
import io.ktor.client.engine.okhttp.OkHttp

/** Android 진입점이 부른다. OkHttp 엔진과 Keystore 저장소로 [AppGraph]를 만든다. 프로세스에 하나만 둔다. */
fun createAppGraph(
    context: Context,
    baseUrl: String,
): AppGraph = AppGraph(baseUrl, OkHttp.create(), KeystoreTokenStore(context))
