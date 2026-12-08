package com.routinefit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.routinefit.root.AppGraph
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
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("루틴핏")
        }
    }
}
