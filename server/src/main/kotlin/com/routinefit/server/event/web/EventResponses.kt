package com.routinefit.server.event.web

// POST /events의 응답. 앱은 2xx를 받으면 보낸 묶음을 큐에서 지운다
data class EventBatchResponse(
    // 새로 저장한 수
    val accepted: Int,
    // 이미 있던 id라 건너뛴 수(재전송, 한 묶음 안의 같은 id)
    val duplicates: Int,
    // 형식이 틀려 버린 수
    val rejected: Int,
)

data class EventErrorResponse(
    val code: String,
)
