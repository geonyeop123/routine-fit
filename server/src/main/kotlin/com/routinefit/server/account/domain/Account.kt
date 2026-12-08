package com.routinefit.server.account.domain

import java.time.Instant
import java.util.UUID

enum class AccountStatus { ANONYMOUS, LINKED, DELETED }

data class Account(
    val id: UUID,
    val status: AccountStatus,
    val createdAt: Instant,
)
