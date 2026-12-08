package com.routinefit.routine.data

import com.routinefit.routine.Schedule
import com.routinefit.routine.Weekday

internal object ScheduleCodec {
    private const val WEEKDAYS = "weekdays"

    fun type(schedule: Schedule): String =
        when (schedule) {
            is Schedule.Weekdays -> WEEKDAYS
        }

    fun days(schedule: Schedule): String =
        when (schedule) {
            is Schedule.Weekdays -> {
                schedule.days
                    .map { it.isoNumber }
                    .sorted()
                    .joinToString(",")
            }
        }

    fun decode(
        type: String,
        days: String,
    ): Schedule =
        when (type) {
            WEEKDAYS -> Schedule.Weekdays(days.split(",").map { Weekday.fromIso(it.toInt()) }.toSet())
            else -> throw IllegalArgumentException("알 수 없는 주기 종류: $type")
        }
}
