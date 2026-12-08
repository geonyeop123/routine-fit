package com.routinefit.server.account.application

import com.routinefit.server.account.domain.Account
import com.routinefit.server.account.domain.AccountRepository
import com.routinefit.server.account.domain.AccountStatus
import com.routinefit.server.account.domain.RefreshToken
import com.routinefit.server.account.domain.RefreshTokenPolicy
import com.routinefit.server.account.domain.RefreshTokenRepository
import com.routinefit.server.account.domain.RefreshTokenSecret
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class AccountService(
    private val accounts: AccountRepository,
    private val refreshTokens: RefreshTokenRepository,
    private val clock: Clock,
) {
    @Transactional
    fun createAnonymous(): IssuedRefreshToken {
        val now = now()
        val account = Account(UUID.randomUUID(), AccountStatus.ANONYMOUS, now)
        accounts.insert(account)
        return issue(account, parentId = null, now = now)
    }

    // 리프레시 토큰을 회전한다. 쓴 토큰의 자식을 새로 내주고, 부모·형제는 이 토큰이 처음 쓰인 뒤 60초까지만 받아 준다
    @Transactional
    fun refresh(rawToken: String): IssuedRefreshToken {
        val tokenHash = RefreshTokenSecret.hash(rawToken)
        val found = refreshTokens.findByHash(tokenHash) ?: throw InvalidRefreshTokenException()
        // 한 계정의 갱신은 여기서 한 줄로 선다. 잠그기 전에 읽은 토큰은 다른 갱신이 바꿨을 수 있어 다시 읽는다
        val account = accounts.lockById(found.accountId) ?: throw InvalidRefreshTokenException()
        val token = refreshTokens.findByHash(tokenHash) ?: throw InvalidRefreshTokenException()
        // 잠금을 기다리는 사이 유예가 끝났을 수 있으므로 시각은 잠금을 얻은 뒤에 한 번 읽어 끝까지 쓴다
        val now = now()
        if (account.status == AccountStatus.DELETED || !token.isUsableAt(now)) throw InvalidRefreshTokenException()

        // 자식이 처음 쓰인 것이 앞선 응답을 받았다는 증거다. 그때부터 부모와 형제에 유예를 준다
        if (token.usedAt == null) {
            refreshTokens.markUsed(token.id, now)
            refreshTokens.retireParentAndSiblings(token, now.plus(RefreshTokenPolicy.GRACE))
        }
        val issued = issue(account, parentId = token.id, now = now)
        refreshTokens.deleteExcessUnusedChildren(token.id, RefreshTokenPolicy.MAX_UNUSED_CHILDREN)
        refreshTokens.deleteRetiredBefore(account.id, now)
        return issued
    }

    /**
     * 부른 쪽 트랜잭션이 끝날 때까지 계정 행을 공유 잠금하고, 계정이 있고 삭제되지 않았으면 true를 준다.
     * 삭제·합치기는 이 행을 [lockForMove]로 잠그므로 진행 중인 수집이 끝날 때까지 기다린다.
     *
     * 잠금은 그 뒤의 저장과 같은 트랜잭션에 있어야 뜻이 있다. 혼자 커밋하면 저장 전에 풀리므로 부른 쪽 트랜잭션을 요구한다(없으면 IllegalTransactionStateException).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun lockIfActive(accountId: UUID): Boolean = accounts.lockForShareById(accountId)?.let { it.status != AccountStatus.DELETED } ?: false

    /**
     * 계정 삭제·합치기가 이벤트를 옮기기 전에 그 계정 행을 부른 쪽 트랜잭션이 끝날 때까지 FOR UPDATE로 잠근다.
     * 진행 중인 수집(공유 잠금)이 끝날 때까지 기다리고, 그 뒤 온 수집은 이 트랜잭션이 끝난 뒤의 상태를 본다.
     * 같은 트랜잭션이 이미 잠갔으면 그대로 지나간다. 계정 행이 없으면 잠글 것이 없어 아무것도 하지 않는다.
     *
     * 옮기기와 상태 변경이 같은 트랜잭션에 있어야 하므로 부른 쪽 트랜잭션을 요구한다(없으면 IllegalTransactionStateException).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun lockForMove(accountId: UUID) {
        accounts.lockById(accountId)
    }

    /**
     * 동기화(push·pull)를 계정마다 한 줄로 세우려고 계정 행을 부른 쪽 트랜잭션이 끝날 때까지 FOR UPDATE로 잠그고 현재 sync_version을 준다.
     * 계정이 없거나 삭제됐으면 null이다. 잠금은 그 뒤의 저장과 같은 트랜잭션에 있어야 하므로 부른 쪽 트랜잭션을 요구한다(없으면 IllegalTransactionStateException).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun lockForSync(accountId: UUID): Long? =
        accounts.lockForSyncById(accountId)?.takeIf { it.status != AccountStatus.DELETED }?.syncVersion

    // lockForSync로 잠근 트랜잭션 안에서 sync_version을 새 값으로 올린다
    @Transactional(propagation = Propagation.MANDATORY)
    fun advanceSyncVersion(
        accountId: UUID,
        version: Long,
    ) {
        accounts.updateSyncVersion(accountId, version)
    }

    /**
     * 잠그지 않고 현재 sync_version을 준다. 계정이 없거나 삭제됐으면 null이다.
     * pull이 부른 쪽 트랜잭션(같은 스냅샷)에서 읽으려고 쓰므로 그 트랜잭션에 합류한다.
     */
    @Transactional
    fun syncVersionIfActive(accountId: UUID): Long? =
        accounts.findSyncById(accountId)?.takeIf { it.status != AccountStatus.DELETED }?.syncVersion

    @Transactional(readOnly = true)
    fun getAccount(accountId: UUID): AccountView? = accounts.findById(accountId)?.let { AccountView(it.id, it.status) }

    private fun issue(
        account: Account,
        parentId: UUID?,
        now: Instant,
    ): IssuedRefreshToken {
        val raw = RefreshTokenSecret.generate()
        val expiresAt = RefreshTokenPolicy.expiresAt(account.status, now)
        refreshTokens.insert(
            RefreshToken(
                id = UUID.randomUUID(),
                accountId = account.id,
                parentId = parentId,
                tokenHash = RefreshTokenSecret.hash(raw),
                createdAt = now,
                expiresAt = expiresAt,
                usedAt = null,
                retireAt = null,
            ),
        )
        return IssuedRefreshToken(account.id, raw, expiresAt)
    }

    // DB(timestamptz)가 마이크로초까지만 두므로 비교·응답 시각을 맞춘다
    private fun now(): Instant = Instant.now(clock).truncatedTo(ChronoUnit.MICROS)
}
