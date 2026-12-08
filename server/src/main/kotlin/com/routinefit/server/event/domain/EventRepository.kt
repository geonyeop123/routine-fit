package com.routinefit.server.event.domain

import java.util.UUID

interface EventRepository {
    // 같은 id가 이미 있으면 아무것도 하지 않는다. 새로 넣었으면 true
    fun insertIfAbsent(event: Event): Boolean

    // from 계정의 이벤트를 모두 to 계정으로 옮기고 옮긴 행 수를 돌려준다
    fun reassignAccount(
        from: UUID,
        to: UUID,
    ): Int
}
