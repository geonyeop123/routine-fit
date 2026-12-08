package com.routinefit.routine.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineRepository
import com.routinefit.routine.TargetCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class RoutineListUiState(
    val routines: List<Routine> = emptyList(),
    val loaded: Boolean = false,
)

class RoutineListModel(
    private val repository: RoutineRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(RoutineListUiState())
    val state: StateFlow<RoutineListUiState> = _state

    var editor: RoutineEditorState? by mutableStateOf(null)
        private set

    var confirmingDelete: Boolean by mutableStateOf(false)
        private set

    init {
        scope.launch {
            repository.observe().collect { _state.value = RoutineListUiState(it, loaded = true) }
        }
    }

    fun openNew() {
        editor = RoutineEditorState.new()
        confirmingDelete = false
    }

    fun open(routine: Routine) {
        editor = RoutineEditorState.edit(routine)
        confirmingDelete = false
    }

    fun dismiss() {
        editor = null
        confirmingDelete = false
    }

    fun save() {
        val current = editor ?: return
        val input = current.result() ?: return
        val id = current.editingId
        dismiss()
        scope.launch {
            if (id == null) {
                repository.create(input.name, input.schedule, TargetCount.DEFAULT)
            } else {
                repository.update(id, input.name, input.schedule, TargetCount.DEFAULT)
            }
        }
    }

    fun requestDelete() {
        if (editor?.editingId != null) confirmingDelete = true
    }

    fun cancelDelete() {
        confirmingDelete = false
    }

    fun confirmDelete() {
        val id = editor?.editingId ?: return
        dismiss()
        scope.launch { repository.delete(id) }
    }
}
