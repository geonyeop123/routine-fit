package com.routinefit.server.event.domain

interface EventRepository {
    // 같은 id가 이미 있으면 아무것도 하지 않는다. 새로 넣었으면 true
    fun insertIfAbsent(event: Event): Boolean
}
