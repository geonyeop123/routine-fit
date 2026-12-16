package com.routinefit.today.ui

import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.RoutineRepository
import com.routinefit.routine.Schedule
import com.routinefit.routine.TargetCount
import com.routinefit.rule.isCleared
import com.routinefit.rule.isScheduledOn
import com.routinefit.rule.visibleCount
import com.routinefit.today.DayRecord
import com.routinefit.today.DayRecordRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

data class TodayItem(
    val routineId: RoutineId,
    val name: String,
    val target: Int,
    val count: Int,
    val cleared: Boolean,
) {
    val canUndo: Boolean get() = count > 0
}

data class TodayUiState(
    val date: LocalDate? = null,
    val items: List<TodayItem> = emptyList(),
    val loaded: Boolean = false,
)

/**
 * 오늘 화면 상태. 날짜는 1분마다 다시 읽어 바뀌면 목록을 새로 건다.
 * 체크·되돌리기는 이벤트를 보내지 않는다. 이벤트 전송은 #11에서 여기에 붙인다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayModel(
    private val routines: RoutineRepository,
    private val records: DayRecordRepository,
    private val today: () -> LocalDate,
    private val scope: CoroutineScope,
) {
    private val date = MutableStateFlow(today())
    private val _state = MutableStateFlow(TodayUiState())
    val state: StateFlow<TodayUiState> = _state

    init {
        scope.launch {
            while (true) {
                delay(DATE_REFRESH_MILLIS)
                date.value = today()
            }
        }
        scope.launch {
            date
                .flatMapLatest { day ->
                    combine(routines.observe(), records.observe(day)) { list, dayRecords ->
                        TodayUiState(day, items(list, dayRecords, day), loaded = true)
                    }
                }.collect { _state.value = it }
        }
    }

    fun check(item: TodayItem) {
        val day = _state.value.date ?: return
        scope.launch { records.check(item.routineId, day, TargetCount(item.target)) }
    }

    fun undo(item: TodayItem) {
        val day = _state.value.date ?: return
        scope.launch { records.undo(item.routineId, day, TargetCount(item.target)) }
    }

    private fun items(
        list: List<Routine>,
        dayRecords: List<DayRecord>,
        day: LocalDate,
    ): List<TodayItem> {
        val doneById = dayRecords.associate { it.routineId to it.doneCount }
        return list
            .filter { routine ->
                when (val schedule = routine.schedule) {
                    is Schedule.Weekdays -> isScheduledOn(schedule.days.mapTo(mutableSetOf()) { it.isoNumber }, day)
                }
            }.map { routine ->
                val target = routine.targetCount.value
                val done = doneById[routine.id] ?: 0
                TodayItem(routine.id, routine.name, target, visibleCount(done, target), isCleared(done, target))
            }
    }
}

private const val DATE_REFRESH_MILLIS = 60_000L
