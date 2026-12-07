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

class OverrideHolder {
    override fun toString() = "x"

    override fun equals(other: Any?) = other === this

    override fun hashCode() = 1
}

object Singleton {
    fun objectMissing() = 1

    @Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "x")
    fun objectOk() = 1
}

class WithCompanionFns {
    companion object {
        fun companionMissing() = 1
    }

    class Nested {
        fun nestedMissing() = 1
    }

    protected fun protectedIgnored() = 1
}

@com.routinefit.rule.Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "")
fun qualifiedBlank() = 1

@com.routinefit.rule.Realtime(reason = RealtimeReason.WIDGET, confirmedBy = "x")
fun qualifiedOk() = 1
