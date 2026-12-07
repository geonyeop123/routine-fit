package com.routinefit.rule

@Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "streak")
fun okNamed() = 1

@Realtime(RealtimeReason.NOTIFICATION, "nextReminder")
fun okPositional() = 1

fun missingAnnotation() = 1

@Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "")
fun blankConfirmedBy() = 1

@Realtime(RealtimeReason.CHECK_FEEDBACK, "")
fun blankPositional() = 1

private fun privateIsIgnored() = 1

internal fun internalIsIgnored() = 1

class Holder {
    fun memberMissing() = 1

    @Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "x")
    fun memberOk() = 1

    private fun memberPrivate() = 1
}

internal class HiddenHolder {
    fun hiddenMember() = 1
}
