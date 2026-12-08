package com.routinefit.server.account.domain

import java.util.UUID

interface AccountRepository {
    fun insert(account: Account)

    fun findById(id: UUID): Account?

    // 트랜잭션이 끝날 때까지 계정 행을 잠근다. 한 계정의 토큰 갱신이 여기서 한 줄로 선다
    fun lockById(id: UUID): Account?
}
