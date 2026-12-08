package com.routinefit.server.account.persistence

import com.routinefit.server.account.domain.Account
import com.routinefit.server.account.domain.AccountRepository
import com.routinefit.server.account.domain.AccountStatus
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcAccountRepository(
    private val jdbc: JdbcClient,
) : AccountRepository {
    override fun insert(account: Account) {
        jdbc
            .sql("insert into account (id, status, created_at) values (:id, :status, :createdAt)")
            .param("id", account.id)
            .param("status", account.status.toColumn())
            .param("createdAt", account.createdAt.toColumn())
            .update()
    }

    override fun findById(id: UUID): Account? = select("select id, status, created_at from account where id = :id", id)

    override fun lockById(id: UUID): Account? = select("select id, status, created_at from account where id = :id for update", id)

    override fun lockForShareById(id: UUID): Account? = select("select id, status, created_at from account where id = :id for share", id)

    private fun select(
        sql: String,
        id: UUID,
    ): Account? =
        jdbc
            .sql(sql)
            .param("id", id)
            .query(ROW_MAPPER)
            .optional()
            .orElse(null)

    private fun AccountStatus.toColumn(): String = name.lowercase()

    private companion object {
        val ROW_MAPPER =
            RowMapper { rs, _ ->
                Account(
                    id = rs.getObject("id", UUID::class.java),
                    status = AccountStatus.valueOf(rs.getString("status").uppercase()),
                    createdAt = rs.getInstant("created_at")!!,
                )
            }
    }
}
