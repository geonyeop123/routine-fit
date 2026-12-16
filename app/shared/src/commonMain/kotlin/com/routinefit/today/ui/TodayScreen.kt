package com.routinefit.today.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.routinefit.routine.Weekday
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

@Composable
fun TodayScreen(
    model: TodayModel,
    modifier: Modifier = Modifier,
) {
    val state by model.state.collectAsState()
    Column(modifier = modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.date?.let { Text(dateTitle(it), style = MaterialTheme.typography.headlineSmall) }
        if (state.loaded && state.items.isEmpty()) {
            Text("오늘 할 루틴이 없어요")
        }
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(state.items, key = { it.routineId.value }) { item ->
                TodayRow(item, onCheck = { model.check(item) }, onUndo = { model.undo(item) })
            }
        }
    }
}

@Composable
private fun TodayRow(
    item: TodayItem,
    onCheck: () -> Unit,
    onUndo: () -> Unit,
) {
    if (item.target == 1) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = item.cleared,
                        role = Role.Checkbox,
                        onValueChange = { if (item.cleared) onUndo() else onCheck() },
                    ).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = item.cleared, onCheckedChange = null)
            Text(item.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Text("${item.count}/${item.target}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.cleared) {
                Text("완료")
            } else {
                Button(onClick = onCheck, modifier = Modifier.semantics { contentDescription = "${item.name} 1회 더" }) { Text("+1") }
            }
            if (item.canUndo) {
                OutlinedButton(onClick = onUndo, modifier = Modifier.semantics { contentDescription = "${item.name} 1회 되돌리기" }) {
                    Text("되돌리기")
                }
            }
        }
    }
}

private fun dateTitle(date: LocalDate): String =
    "${date.month.number}월 ${date.day}일 ${Weekday.fromIso(date.dayOfWeek.isoDayNumber).fullLabel}"
