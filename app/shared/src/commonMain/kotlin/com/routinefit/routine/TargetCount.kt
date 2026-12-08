package com.routinefit.routine

import kotlin.jvm.JvmInline

/** 하루에 채워야 하는 루틴 목표 횟수. */
@JvmInline
value class TargetCount(
    val value: Int,
) {
    init {
        require(value in RANGE) { "목표 횟수는 ${RANGE.first}~${RANGE.last}여야 한다: $value" }
    }

    companion object {
        val RANGE = 1..20
        val DEFAULT = TargetCount(1)
    }
}
