package com.routinefit.feature

import kotlin.time.Clock as SystemTimeSource

fun aliased(source: SystemTimeSource) = source.now()
