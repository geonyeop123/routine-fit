package com.routinefit.server.account.domain

import java.time.Instant
import java.util.UUID

data class RefreshToken(
    val id: UUID,
    val accountId: UUID,
    // 이 토큰을 만든 갱신에 쓰인 토큰. 첫 발급이면 null
    val parentId: UUID?,
    val tokenHash: String,
    val createdAt: Instant,
    val expiresAt: Instant?,
    // 이 토큰으로 처음 갱신한 시각
    val usedAt: Instant?,
    // 이 시각이 지나면 거절한다. null이면 폐기 예정이 없다
    val retireAt: Instant?,
) {
    // 만료 시각에는 이미 못 쓰고, 폐기 시각에는 아직 쓸 수 있다
    fun isUsableAt(now: Instant): Boolean = (expiresAt == null || now < expiresAt) && (retireAt == null || now <= retireAt)
}
