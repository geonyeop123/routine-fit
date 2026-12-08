package com.routinefit.server.account.domain

import java.time.Instant
import java.util.UUID

interface RefreshTokenRepository {
    fun insert(token: RefreshToken)

    fun findByHash(tokenHash: String): RefreshToken?

    fun markUsed(
        id: UUID,
        at: Instant,
    )

    // token의 부모와 형제 중 retire_at이 빈 것에만 retireAt을 적는다. 이미 적힌 값은 그대로 둔다
    fun retireParentAndSiblings(
        token: RefreshToken,
        retireAt: Instant,
    )

    // parentId의 자식 중 used_at·retire_at이 모두 빈 것을 seq 최신 keep개만 남기고 지운다
    fun deleteExcessUnusedChildren(
        parentId: UUID,
        keep: Int,
    )

    // 계정의 토큰 중 retire_at < now인 행을 지운다
    fun deleteRetiredBefore(
        accountId: UUID,
        now: Instant,
    )
}
