package com.routinefit.feature

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.*

fun elapsed(a: LocalDate, b: LocalDate) = a.daysUntil(b)
