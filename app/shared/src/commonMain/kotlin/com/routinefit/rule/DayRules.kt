package com.routinefit.rule

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Instant

/** 하루가 시작하는 시각 전이면 전날로 본다. 시간대의 현지 시각 기준이라 서머타임에도 어긋나지 않는다. */
@Realtime(RealtimeReason.CHECK_FEEDBACK, confirmedBy = "dayRecords.date")
fun logicalDate(
    now: Instant,
    timeZone: TimeZone,
    dayStartHour: Int,
): LocalDate {
    val local = now.toLocalDateTime(timeZone)
    return if (local.hour < dayStartHour) local.date.minus(DatePeriod(days = 1)) else local.date
}

/** 요일(ISO 1=월 ~ 7=일) 집합에 그 날짜의 요일이 들어 있으면 그날 하는 루틴이다. */
@Realtime(RealtimeReason.CHECK_FEEDBACK, confirmedBy = "dayRecords.routineId")
fun isScheduledOn(
    isoWeekdays: Set<Int>,
    date: LocalDate,
): Boolean = date.dayOfWeek.isoDayNumber in isoWeekdays

/** 목표를 넘은 횟수는 화면에 목표까지만 보인다. */
@Realtime(RealtimeReason.CHECK_FEEDBACK, confirmedBy = "dayRecords.doneCount")
fun visibleCount(
    done: Int,
    target: Int,
): Int = min(done, target)

/** 체크하면 보이는 횟수에서 하나 늘고 목표를 넘지 않는다. */
@Realtime(RealtimeReason.CHECK_FEEDBACK, confirmedBy = "dayRecords.doneCount")
fun countAfterCheck(
    done: Int,
    target: Int,
): Int = min(visibleCount(done, target) + 1, target)

/** 되돌리면 보이는 횟수에서 하나 줄고 0 아래로 내려가지 않는다. */
@Realtime(RealtimeReason.CHECK_FEEDBACK, confirmedBy = "dayRecords.doneCount")
fun countAfterUndo(
    done: Int,
    target: Int,
): Int = max(visibleCount(done, target) - 1, 0)

/** 횟수가 목표 이상이면 완료다. */
@Realtime(RealtimeReason.CHECK_FEEDBACK, confirmedBy = "dayRecords.targetCount")
fun isCleared(
    done: Int,
    target: Int,
): Boolean = done >= target
