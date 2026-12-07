package com.routinefit.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64

/**
 * Android Keystore의 AES-GCM 키로 토큰 쌍을 암호화해 SharedPreferences 키 하나에 둔다.
 * 저장 값은 `IV(12바이트) + 암호문`을 base64로 인코딩한 것이다. 이 파일은 자동 백업에서 빠진다(매니페스트 백업 규칙).
 *
 * [read]가 null을 돌려주는 경우는 값이 없을 때와 풀 수 없을 때(키 없음, 인증 태그 불일치, 형식 오류)뿐이다.
 * Keystore를 열지 못하는 등 그 밖의 실패는 예외로 올린다.
 */
class KeystoreTokenStore(
    context: Context,
) : TokenStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): StoredTokens? {
        val encoded = prefs.getString(PREF_KEY, null) ?: return null
        val key = keyStore().getKey(KEY_ALIAS, null) as? SecretKey ?: return null
        val bytes = decodeBase64(encoded) ?: return null
        if (bytes.size <= IV_LENGTH) return null
        val plain =
            try {
                Cipher.getInstance(TRANSFORMATION).run {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, bytes, 0, IV_LENGTH))
                    doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH)
                }
            } catch (e: AEADBadTagException) {
                return null
            }
        return decodeTokens(plain.decodeToString())
    }

    @Synchronized
    override fun write(tokens: StoredTokens) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingOrNewKey())
        val iv = cipher.iv
        check(iv.size == IV_LENGTH) { "GCM IV 길이가 ${iv.size}바이트다" }
        val encrypted = cipher.doFinal(Json.encodeToString(StoredTokens.serializer(), tokens).encodeToByteArray())
        val saved = prefs.edit().putString(PREF_KEY, Base64.encode(iv + encrypted)).commit()
        check(saved) { "토큰을 저장하지 못했다" }
    }

    private fun existingOrNewKey(): SecretKey {
        (keyStore().getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val spec =
            KeyGenParameterSpec
                .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun decodeBase64(encoded: String): ByteArray? =
        try {
            Base64.decode(encoded)
        } catch (e: IllegalArgumentException) {
            null
        }

    // SerializationException도 IllegalArgumentException이다
    private fun decodeTokens(json: String): StoredTokens? =
        try {
            Json.decodeFromString(StoredTokens.serializer(), json)
        } catch (e: IllegalArgumentException) {
            null
        }

    private companion object {
        const val PREFS_NAME = "routinefit_auth"
        const val PREF_KEY = "tokens"
        const val KEY_ALIAS = "routinefit_tokens"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val IV_LENGTH = 12
        const val TAG_LENGTH_BITS = 128
    }
}
