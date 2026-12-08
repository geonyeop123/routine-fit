package com.routinefit.routine

sealed interface Schedule {
    val label: String

    data class Weekdays(
        val days: Set<Weekday>,
    ) : Schedule {
        init {
            require(days.isNotEmpty()) { "요일이 하나 이상 있어야 한다" }
        }

        override val label: String
            get() =
                SchedulePreset.entries.firstOrNull { it.days == days }?.label
                    ?: Weekday.entries.filter { it in days }.joinToString("·") { it.label }
    }
}

enum class SchedulePreset(
    val label: String,
    val days: Set<Weekday>,
) {
    EVERY_DAY("매일", Weekday.entries.toSet()),
    WEEKDAYS("평일", setOf(Weekday.MON, Weekday.TUE, Weekday.WED, Weekday.THU, Weekday.FRI)),
    WEEKEND("주말", setOf(Weekday.SAT, Weekday.SUN)),
}
