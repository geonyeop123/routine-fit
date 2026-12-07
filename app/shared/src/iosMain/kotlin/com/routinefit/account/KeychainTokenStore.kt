package com.routinefit.account

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.serialization.json.Json
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

/**
 * 토큰 쌍을 키체인 항목 하나(일반 암호, 계정 `tokens`)에 JSON으로 둔다.
 * 접근성은 `kSecAttrAccessibleAfterFirstUnlock`(위젯·백그라운드에서도 읽게), iCloud 동기화는 켜지 않는다.
 * 키체인 항목은 앱을 지워도 남으므로 재설치해도 같은 익명 계정을 쓴다.
 *
 * [read]는 항목이 없거나(`errSecItemNotFound`) 값이 JSON으로 풀리지 않을 때만 null이다.
 * 그 밖의 상태 코드(예: 첫 잠금 해제 전 `errSecInteractionNotAllowed`)는 예외로 올린다.
 *
 * @param service 키체인 서비스 이름. 테스트가 운영 항목과 섞이지 않게 바꿀 수 있다.
 */
@OptIn(ExperimentalForeignApi::class)
class KeychainTokenStore(
    private val service: String = DEFAULT_SERVICE,
) : TokenStore {
    override fun read(): StoredTokens? {
        val data =
            keychainDictionary(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to service,
                kSecAttrAccount to ACCOUNT,
                kSecReturnData to kCFBooleanTrue,
                kSecMatchLimit to kSecMatchLimitOne,
            ).use { query ->
                memScoped {
                    val result = alloc<CFTypeRefVar>()
                    when (val status = SecItemCopyMatching(query, result.ptr)) {
                        errSecSuccess -> CFBridgingRelease(result.value) as? NSData
                        errSecItemNotFound -> return null
                        else -> throw KeychainException("읽기", status)
                    }
                }
            } ?: return null
        return try {
            Json.decodeFromString(StoredTokens.serializer(), data.toByteArray().decodeToString())
        } catch (e: IllegalArgumentException) {
            // SerializationException도 IllegalArgumentException이다
            null
        }
    }

    override fun write(tokens: StoredTokens) {
        val value = Json.encodeToString(StoredTokens.serializer(), tokens).encodeToByteArray().toNSData()
        val identity =
            arrayOf<Pair<CFStringRef?, Any?>>(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to service,
                kSecAttrAccount to ACCOUNT,
            )
        val attributes =
            arrayOf<Pair<CFStringRef?, Any?>>(
                kSecValueData to value,
                kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlock,
            )
        val updated =
            keychainDictionary(*identity).use { query ->
                keychainDictionary(*attributes).use { update -> SecItemUpdate(query, update) }
            }
        when (updated) {
            errSecSuccess -> return
            errSecItemNotFound -> Unit
            else -> throw KeychainException("갱신", updated)
        }
        val added = keychainDictionary(*identity, *attributes).use { item -> SecItemAdd(item, null) }
        if (added != errSecSuccess) throw KeychainException("추가", added)
    }

    companion object {
        const val DEFAULT_SERVICE = "com.routinefit.auth"
        internal const val ACCOUNT = "tokens"
    }
}

class KeychainException(
    operation: String,
    val status: Int,
) : IllegalStateException("키체인 $operation 실패: OSStatus $status")

/**
 * 키체인 질의용 CF 사전을 만든다. 값이 CF 포인터면 그대로, Kotlin 객체(String, NSData 등)면 브리지해 넣는다.
 * 사전이 값을 retain하므로 브리지하며 잡은 참조는 바로 놓는다. 돌려받은 사전은 [use]로 해제한다.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun keychainDictionary(vararg entries: Pair<CFStringRef?, Any?>): CFMutableDictionaryRef? {
    val dictionary =
        CFDictionaryCreateMutable(null, entries.size.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    for ((key, value) in entries) {
        if (value is CPointer<*>) {
            CFDictionaryAddValue(dictionary, key, value)
        } else {
            val retained = CFBridgingRetain(value)
            CFDictionaryAddValue(dictionary, key, retained)
            CFRelease(retained)
        }
    }
    return dictionary
}

@OptIn(ExperimentalForeignApi::class)
internal inline fun <T> CFMutableDictionaryRef?.use(block: (CFMutableDictionaryRef?) -> T): T =
    try {
        block(this)
    } finally {
        CFRelease(this)
    }

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
