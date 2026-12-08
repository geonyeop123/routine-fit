package com.routinefit.routine

import kotlin.jvm.JvmInline
import kotlin.time.Instant

@JvmInline
value class RoutineId(
    val value: String,
)

data class Routine(
    val id: RoutineId,
    val name: String,
    val schedule: Schedule,
    val targetCount: TargetCount,
    val createdAt: Instant,
    val updatedAt: Instant,
)
