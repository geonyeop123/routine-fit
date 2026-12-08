package com.routinefit.app

import android.app.Application
import com.routinefit.root.AppGraph
import com.routinefit.root.createAppGraph

/** 프로세스에 [AppGraph] 하나를 둔다. 화면이 다시 만들어져도(회전 등) 엔진과 세션을 새로 만들지 않는다. */
class RoutineFitApplication : Application() {
    val graph: AppGraph by lazy { createAppGraph(this, BuildConfig.API_BASE_URL) }
}
