package com.routinefit.server.account.persistence

import com.routinefit.server.account.domain.RefreshToken
import com.routinefit.server.account.domain.RefreshTokenRepository
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.Types
import java.time.Instant
import java.util.UUID

@Repository
class JdbcRefreshTokenRepository(
    private val jdbc: JdbcClient,
) : RefreshTokenRepository {
    override fun insert(token: RefreshToken) {
        jdbc
            .sql(
                """
                insert into refresh_token (id, account_id, parent_id, token_hash, created_at, expires_at, used_at, retire_at)
                values (:id, :accountId, :parentId, :tokenHash, :createdAt, :expiresAt, :usedAt, :retireAt)
                """.trimIndent(),
            ).param("id", token.id)
            .param("accountId", token.accountId)
            .param("parentId", token.parentId, Types.OTHER)
            .param("tokenHash", token.tokenHash)
            .param("createdAt", token.createdAt.toColumn())
            .param("expiresAt", token.expiresAt?.toColumn(), Types.TIMESTAMP_WITH_TIMEZONE)
            .param("usedAt", token.usedAt?.toColumn(), Types.TIMESTAMP_WITH_TIMEZONE)
            .param("retireAt", token.retireAt?.toColumn(), Types.TIMESTAMP_WITH_TIMEZONE)
            .update()
    }

    override fun findByHash(tokenHash: String): RefreshToken? =
        jdbc
            .sql(
                """
                select id, account_id, parent_id, token_hash, created_at, expires_at, used_at, retire_at
                from refresh_token where token_hash = :tokenHash
                """.trimIndent(),
            ).param("tokenHash", tokenHash)
            .query(ROW_MAPPER)
            .optional()
            .orElse(null)

    override fun markUsed(
        id: UUID,
        at: Instant,
    ) {
        jdbc
            .sql("update refresh_token set used_at = :at where id = :id and used_at is null")
            .param("id", id)
            .param("at", at.toColumn())
            .update()
    }

    override fun retireParentAndSiblings(
        token: RefreshToken,
        retireAt: Instant,
    ) {
        // 첫 발급 토큰은 부모도 형제도 없다
        val parentId = token.parentId ?: return
        jdbc
            .sql(
                """
                update refresh_token set retire_at = :retireAt
                where account_id = :accountId
                  and retire_at is null
                  and (id = :parentId or (parent_id = :parentId and id <> :id))
                """.trimIndent(),
            ).param("retireAt", retireAt.toColumn())
            .param("accountId", token.accountId)
            .param("parentId", parentId)
            .param("id", token.id)
            .update()
    }

    override fun deleteExcessUnusedChildren(
        parentId: UUID,
        keep: Int,
    ) {
        jdbc
            .sql(
                """
                delete from refresh_token where id in (
                  select id from refresh_token
                  where parent_id = :parentId and used_at is null and retire_at is null
                  order by seq desc
                  offset :keep
                )
                """.trimIndent(),
            ).param("parentId", parentId)
            .param("keep", keep)
            .update()
    }

    override fun deleteRetiredBefore(
        accountId: UUID,
        now: Instant,
    ) {
        jdbc
            .sql("delete from refresh_token where account_id = :accountId and retire_at < :now")
            .param("accountId", accountId)
            .param("now", now.toColumn())
            .update()
    }

    private companion object {
        val ROW_MAPPER =
            RowMapper { rs, _ ->
                RefreshToken(
                    id = rs.getObject("id", UUID::class.java),
                    accountId = rs.getObject("account_id", UUID::class.java),
                    parentId = rs.getObject("parent_id", UUID::class.java),
                    tokenHash = rs.getString("token_hash"),
                    createdAt = rs.getInstant("created_at")!!,
                    expiresAt = rs.getInstant("expires_at"),
                    usedAt = rs.getInstant("used_at"),
                    retireAt = rs.getInstant("retire_at"),
                )
            }
    }
}
