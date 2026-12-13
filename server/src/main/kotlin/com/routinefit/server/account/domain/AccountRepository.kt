package com.routinefit.server.account.domain

import java.util.UUID

interface AccountRepository {
    fun insert(account: Account)

    fun findById(id: UUID): Account?

    // 트랜잭션이 끝날 때까지 계정 행을 잠근다. 한 계정의 토큰 갱신이 여기서 한 줄로 선다
    fun lockById(id: UUID): Account?

    // 트랜잭션이 끝날 때까지 계정 행을 공유 잠금한다. 공유 잠금끼리는 서로 막지 않고 FOR UPDATE만 기다리게 한다
    fun lockForShareById(id: UUID): Account?

    // 동기화 직렬화용. 계정 행을 FOR UPDATE로 잠그고 상태와 sync_version을 읽는다
    fun lockForSyncById(id: UUID): SyncAccount?

    // 잠그지 않고 상태와 sync_version을 읽는다
    fun findSyncById(id: UUID): SyncAccount?

    fun updateSyncVersion(
        id: UUID,
        version: Long,
    )
}

data class SyncAccount(
    val status: AccountStatus,
    val syncVersion: Long,
)
