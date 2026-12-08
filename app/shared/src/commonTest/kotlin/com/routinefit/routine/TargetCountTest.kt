package com.routinefit.routine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TargetCountTest {
    @Test
    fun acceptsBounds() {
        assertEquals(1, TargetCount(1).value)
        assertEquals(20, TargetCount(20).value)
    }

    @Test
    fun rejectsOutOfRange() {
        assertFailsWith<IllegalArgumentException> { TargetCount(0) }
        assertFailsWith<IllegalArgumentException> { TargetCount(21) }
    }

    @Test
    fun defaultIsOne() {
        assertEquals(TargetCount(1), TargetCount.DEFAULT)
    }
}
