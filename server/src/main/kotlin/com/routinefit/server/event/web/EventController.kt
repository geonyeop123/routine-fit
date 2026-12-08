package com.routinefit.server.event.web

import com.routinefit.server.event.application.EventService
import com.routinefit.server.event.application.UnknownAccountException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.JsonNode
import java.util.UUID

@RestController
class EventController(
    private val events: EventService,
) {
    // 이벤트마다 거절 여부를 따로 정해야 해서 DTO로 묶지 않고 JSON 트리로 받는다
    @PostMapping("/events")
    fun record(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody body: JsonNode,
    ): ResponseEntity<EventBatchResponse> {
        val batch = EventBatchParser.parse(body)
        val accountId = parseAccountId(jwt.subject) ?: return invalidToken()
        // 서명은 맞아도 계정이 없거나 삭제됐으면 GET /accounts/me와 같은 401을 준다
        val result =
            try {
                events.record(accountId, batch.platform, batch.appVersion, batch.events)
            } catch (_: UnknownAccountException) {
                return invalidToken()
            }
        return ResponseEntity.ok(EventBatchResponse(result.accepted, result.duplicates, batch.rejected))
    }

    private fun invalidToken(): ResponseEntity<EventBatchResponse> =
        ResponseEntity
            .status(HttpStatus.UNAUTHORIZED)
            .header(HttpHeaders.WWW_AUTHENTICATE, """Bearer error="invalid_token"""")
            .build()

    private fun parseAccountId(subject: String?): UUID? =
        try {
            subject?.let(UUID::fromString)
        } catch (_: IllegalArgumentException) {
            null
        }
}
