package com.routinefit.routine.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.Weekday

@Composable
fun RoutineListScreen(
    model: RoutineListModel,
    modifier: Modifier = Modifier,
) {
    val state by model.state.collectAsState()
    Column(modifier = modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = model::openNew) { Text("루틴 추가") }
        if (state.loaded && state.routines.isEmpty()) {
            Text("아직 루틴이 없어요")
        }
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(state.routines, key = { it.id.value }) { routine ->
                val secondary = MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    text =
                        buildAnnotatedString {
                            append(routine.name)
                            withStyle(SpanStyle(color = secondary)) { append(" · ${routineRowDetail(routine)}") }
                        },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().clickable { model.open(routine) }.padding(vertical = 12.dp),
                )
            }
        }
    }
    model.editor?.let { editor ->
        RoutineEditSheet(
            state = editor,
            onSave = model::save,
            onDismiss = model::dismiss,
            onDelete = model::requestDelete,
        )
    }
    if (model.confirmingDelete) {
        DeleteConfirmDialog(onConfirm = model::confirmDelete, onCancel = model::cancelDelete)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditSheet(
    state: RoutineEditorState,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (state.editingId == null) "새 루틴" else "루틴 고치기", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = state.name,
                onValueChange = { state.name = it },
                label = { Text("이름") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
            SchedulePicker(
                days = state.days,
                onToggle = state::toggle,
                onPreset = state::apply,
                isSelected = state::isSelected,
            )
            TargetCountStepper(
                value = state.targetCount.value,
                canDecrement = state.canDecrement,
                canIncrement = state.canIncrement,
                onDecrement = state::decrement,
                onIncrement = state::increment,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onSave, enabled = state.canSave) { Text("저장") }
                if (state.editingId != null) {
                    TextButton(onClick = onDelete) { Text("삭제") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchedulePicker(
    days: Set<Weekday>,
    onToggle: (Weekday) -> Unit,
    onPreset: (SchedulePreset) -> Unit,
    isSelected: (SchedulePreset) -> Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SchedulePreset.entries.forEach { preset ->
                FilterChip(
                    selected = isSelected(preset),
                    onClick = { onPreset(preset) },
                    label = { Text(preset.label) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Weekday.entries.forEach { day ->
                FilterChip(
                    selected = day in days,
                    onClick = { onToggle(day) },
                    label = { Text(day.label) },
                    modifier = Modifier.semantics { contentDescription = day.fullLabel },
                )
            }
        }
        if (days.isEmpty()) {
            Text("요일을 하나 이상 골라 주세요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun TargetCountStepper(
    value: Int,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("하루 목표")
        OutlinedButton(
            onClick = onDecrement,
            enabled = canDecrement,
            modifier = Modifier.semantics { contentDescription = "목표 횟수 줄이기" },
        ) { Text("−") }
        Text("${value}회")
        OutlinedButton(
            onClick = onIncrement,
            enabled = canIncrement,
            modifier = Modifier.semantics { contentDescription = "목표 횟수 늘리기" },
        ) { Text("+") }
    }
}

@Composable
private fun DeleteConfirmDialog(
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("루틴을 지울까요?") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("지우기") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("취소") } },
    )
}
