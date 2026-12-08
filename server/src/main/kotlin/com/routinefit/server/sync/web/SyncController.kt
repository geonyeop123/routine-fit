package com.routinefit.server.sync.web

import com.routinefit.server.sync.application.SyncService
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.JsonNode
import java.util.UUID

@RestController
class SyncController(
    private val sync: SyncService,
) {
    // 행마다 거절 여부를 따로 정해야 해서 DTO로 묶지 않고 JSON 트리로 받는다
    @PostMapping("/sync/push")
    fun push(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody body: JsonNode,
    ): ResponseEntity<PushResponse> {
        val parsed = SyncPushParser.parse(body)
        val accountId = parseAccountId(jwt.subject) ?: return SyncExceptionHandler.invalidToken()
        val result = sync.push(accountId, parsed.input)
        // 형식 거절을 서비스 거절보다 앞에 둔다
        return ResponseEntity.ok(PushResponse.of(result.copy(rejected = parsed.rejected + result.rejected)))
    }

    @GetMapping("/sync/pull")
    fun pull(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) since: String?,
    ): ResponseEntity<PullResponse> {
        val cursor = parseSince(since)
        val accountId = parseAccountId(jwt.subject) ?: return SyncExceptionHandler.invalidToken()
        return ResponseEntity.ok(PullResponse.of(sync.pull(accountId, cursor)))
    }

    // 빼면 0(처음부터). 음수·숫자 아님(빈 값, 소수, Long 넘침 포함)은 이 기능의 400 본문으로 답하려고 문자열로 받아 직접 판정한다
    private fun parseSince(since: String?): Long =
        if (since == null) 0 else since.toLongOrNull()?.takeIf { it >= 0 } ?: throw InvalidSyncRequestException()

    private fun parseAccountId(subject: String?): UUID? =
        try {
            subject?.let(UUID::fromString)
        } catch (_: IllegalArgumentException) {
            null
        }
}
