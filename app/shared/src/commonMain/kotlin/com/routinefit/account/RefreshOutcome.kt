package com.routinefit.account

/** `/auth/refresh` 호출 결과. */
sealed interface RefreshOutcome {
    /** 새 토큰 쌍을 받았다. 아직 저장하지 않은 상태다. */
    data class Refreshed(
        val tokens: StoredTokens,
    ) : RefreshOutcome

    /** 서버가 401 `INVALID_REFRESH_TOKEN`으로 리프레시 토큰을 거절했다. 토큰을 버려도 되는 유일한 경우다. */
    data object Rejected : RefreshOutcome

    /** 그 밖의 모든 실패(네트워크 오류, 시간 초과, 5xx, 코드 없는 401 등). 저장된 토큰을 버리면 안 된다. */
    data class Failed(
        val cause: Throwable,
    ) : RefreshOutcome
}
