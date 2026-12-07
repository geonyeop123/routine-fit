package com.routinefit.architecture

import kotlin.test.Test

class RealtimeRulesRatchetTest {
    @Test
    fun `운영 소스의 Realtime 함수가 기대 목록과 같다`() = realtimeRulesMatchFile(productionScope(), realtimeRulesFile())

    @Test
    fun `목록에서 빠진 Realtime 함수를 잡고 새 내용 전체를 보여준다`() =
        assertRuleFails(
            expected =
                listOf(
                    "앱 규칙 목록이 바뀌었습니다. 실시간 이유가 맞는지 확인하고 파일을 아래 내용으로 바꾸세요",
                    "com.routinefit.rule.Streak.current | WIDGET | streakDays",
                    "com.routinefit.rule.top | NOTIFICATION | nextReminder",
                ),
        ) { realtimeRulesMatchFile(fixtureScope("ratchet"), fixtureFile("ratchet/expected-missing.txt")) }

    @Test
    fun `목록이 일치하면 주석과 빈 줄을 무시하고 통과한다`() = realtimeRulesMatchFile(fixtureScope("ratchet"), fixtureFile("ratchet/expected-complete.txt"))
}
