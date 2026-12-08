package com.routinefit.account

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 기기에 함께 보관하는 액세스 토큰과 리프레시 토큰 한 쌍. */
@Serializable
data class StoredTokens(
    val accessToken: String,
    val refreshToken: String,
) {
    /** 로그에 찍혀도 토큰 원문이 새지 않게 가린다. */
    override fun toString(): String = "StoredTokens(accessToken=***, refreshToken=***)"
}

/**
 * 플랫폼 저장소가 [StoredTokens]를 JSON으로 읽고 쓸 때 쓰는 설정. 뒤 버전이 필드를 늘려 저장한 값을 읽어도
 * 모르는 키 때문에 풀기에 실패해 "저장된 계정 없음 → 새 익명 계정"으로 넘어가지 않게 모르는 키를 무시한다.
 */
internal val StoredTokensJson: Json = Json { ignoreUnknownKeys = true }
