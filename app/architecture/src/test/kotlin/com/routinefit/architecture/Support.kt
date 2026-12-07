package com.routinefit.architecture

import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 규칙이 실패하고, 메시지에 기대한 안내와 위반 위치가 모두 들어 있는지 확인한다. */
fun assertRuleFails(
    expected: List<String>,
    absent: List<String> = emptyList(),
    rule: () -> Unit,
) {
    val error = assertFailsWith<AssertionError>("규칙이 위반을 잡지 못했습니다", rule)
    val message = error.message.orEmpty()
    expected.forEach { assertTrue(message.contains(it), "메시지에 '$it'가 없습니다:\n$message") }
    absent.forEach { assertTrue(!message.contains(it), "메시지에 '$it'가 있으면 안 됩니다:\n$message") }
}
