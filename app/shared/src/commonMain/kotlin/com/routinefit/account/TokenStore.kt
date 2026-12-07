package com.routinefit.account

/**
 * 토큰 쌍을 기기에 보관하는 저장소. 플랫폼마다 구현이 있다.
 *
 * 저장 계약:
 * - 두 토큰은 항목 하나로 한 번에 바뀐다(키체인 항목 하나, SharedPreferences 키 하나). 한쪽만 바뀐 상태는 없다.
 * - [write]는 기기에 기록을 마친 뒤 돌아온다(Android는 `commit()`). 쓰기에 실패하면 예외를 던진다.
 * - [read]는 저장된 쌍이 없거나 풀 수 없으면 null을 돌려준다.
 *
 * 갱신·발급으로 받은 토큰은 [write]가 성공한 뒤에만 요청에 쓴다. 저장이 실패하면 받은 토큰을 버리고
 * 저장소에 남은 옛 토큰을 계속 쓴다. 지우는 함수는 두지 않는다.
 */
interface TokenStore {
    fun read(): StoredTokens?

    fun write(tokens: StoredTokens)
}
