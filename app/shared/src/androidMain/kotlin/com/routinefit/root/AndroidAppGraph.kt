package com.routinefit.root

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.routinefit.account.KeystoreTokenStore
import com.routinefit.data.db.RoutineFitDatabase
import io.ktor.client.engine.okhttp.OkHttp

/** Android 진입점이 부른다. OkHttp 엔진, Keystore 저장소, SQLite 드라이버로 [AppGraph]를 만든다. 프로세스에 하나만 둔다. */
fun createAppGraph(
    context: Context,
    baseUrl: String,
): AppGraph =
    AppGraph(
        baseUrl = baseUrl,
        engine = OkHttp.create(),
        store = KeystoreTokenStore(context),
        driver = AndroidSqliteDriver(RoutineFitDatabase.Schema, context.applicationContext, DATABASE_NAME),
    )
