package com.routinefit.account

import kotlinx.serialization.Serializable

/** 기기에 함께 보관하는 액세스 토큰과 리프레시 토큰 한 쌍. */
@Serializable
data class StoredTokens(
    val accessToken: String,
    val refreshToken: String,
)
