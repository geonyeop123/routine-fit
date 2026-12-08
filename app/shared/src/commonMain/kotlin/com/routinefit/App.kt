package com.routinefit

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.routinefit.root.AppGraph
import com.routinefit.routine.ui.RoutineListModel
import com.routinefit.routine.ui.RoutineListScreen
import kotlinx.coroutines.CancellationException

@Composable
fun App(graph: AppGraph) {
    LaunchedEffect(Unit) {
        try {
            graph.accountSession.ensureAccount()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 실패하면 다음 실행 때 다시 한다. 화면은 막지 않는다
        }
    }
    MaterialTheme {
        val scope = rememberCoroutineScope()
        val model = remember(graph) { RoutineListModel(graph.routineRepository, scope) }
        RoutineListScreen(model)
    }
}
