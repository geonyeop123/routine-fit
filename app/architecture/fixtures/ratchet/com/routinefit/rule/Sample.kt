package com.routinefit.rule

class Streak {
    @Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "streakDays")
    fun current() = 1
}

@Realtime(RealtimeReason.NOTIFICATION, "nextReminder")
fun top() = 1

@com.routinefit.rule.Realtime(RealtimeReason.CHECK_FEEDBACK, "checkState")
fun qualified() = 1
