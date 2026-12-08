package com.routinefit

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.routinefit.root.AppGraph
import com.routinefit.routine.ui.RoutineListModel
import com.routinefit.routine.ui.RoutineListScreen
import com.routinefit.today.ui.TodayModel
import com.routinefit.today.ui.TodayScreen
import kotlinx.coroutines.CancellationException

private enum class Tab(
    val label: String,
) {
    TODAY("오늘"),
    ROUTINES("루틴"),
}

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
        val routineModel = remember(graph) { RoutineListModel(graph.routineRepository, scope) }
        val todayModel =
            remember(graph) { TodayModel(graph.routineRepository, graph.dayRecordRepository, graph.today, scope) }
        // 탭은 이름(String)으로 저장한다. enum은 Android에서만 그대로 저장된다
        var tabName by rememberSaveable { mutableStateOf(Tab.TODAY.name) }
        val tab = Tab.valueOf(tabName)
        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { entry ->
                        NavigationBarItem(
                            selected = tab == entry,
                            onClick = { tabName = entry.name },
                            icon = {},
                            label = { Text(entry.label) },
                        )
                    }
                }
            },
        ) { padding ->
            val content = Modifier.padding(padding).consumeWindowInsets(padding)
            when (tab) {
                Tab.TODAY -> TodayScreen(todayModel, content)
                Tab.ROUTINES -> RoutineListScreen(routineModel, content)
            }
        }
    }
}
