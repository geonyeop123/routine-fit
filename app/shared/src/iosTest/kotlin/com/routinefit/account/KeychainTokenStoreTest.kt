package com.routinefit.account

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreFoundation.CFArrayGetCount
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFArrayRef
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitAll
import platform.Security.kSecReturnAttributes
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalForeignApi::class)
class KeychainTokenStoreTest {
    // 운영 항목(com.routinefit.auth)과 다른 실행의 항목에 섞이지 않게 실행마다 고유한 서비스 이름을 쓴다
    private val service = "com.routinefit.auth.test.${Random.nextLong().toULong()}"

    @AfterTest
    fun deleteTestItems() {
        keychainDictionary(kSecClass to kSecClassGenericPassword, kSecAttrService to service).use { SecItemDelete(it) }
    }

    @Test
    fun emptyServiceReadsNull() {
        assertNull(KeychainTokenStore(service).read())
    }

    @Test
    fun writtenPairIsReadByNewInstance() {
        KeychainTokenStore(service).write(StoredTokens("A1", "R1"))

        assertEquals(StoredTokens("A1", "R1"), KeychainTokenStore(service).read())
    }

    @Test
    fun overwriteKeepsLastPairInSingleItemAccessibleAfterFirstUnlock() {
        KeychainTokenStore(service).write(StoredTokens("A1", "R1"))
        KeychainTokenStore(service).write(StoredTokens("A2", "R2"))

        assertEquals(StoredTokens("A2", "R2"), KeychainTokenStore(service).read())
        val items = itemAttributes()
        assertEquals(1, items.size, "이 서비스의 키체인 항목 수")
        assertEquals(bridged(kSecAttrAccessibleAfterFirstUnlock), items.single().accessible, "접근성 속성")
    }

    private class ItemAttributes(
        val accessible: Any?,
    )

    /** 이 서비스의 모든 항목을 속성과 함께 조회한다. */
    private fun itemAttributes(): List<ItemAttributes> =
        keychainDictionary(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to service,
            kSecReturnAttributes to kCFBooleanTrue,
            kSecMatchLimit to kSecMatchLimitAll,
        ).use { query ->
            memScoped {
                val result = alloc<CFTypeRefVar>()
                val status = SecItemCopyMatching(query, result.ptr)
                assertEquals(errSecSuccess, status, "키체인 조회 상태 코드")
                val array: CFArrayRef = checkNotNull(result.value).reinterpret()
                try {
                    (0 until CFArrayGetCount(array)).map { index ->
                        val item: CFDictionaryRef = checkNotNull(CFArrayGetValueAtIndex(array, index)).reinterpret()
                        ItemAttributes(accessible = bridged(CFDictionaryGetValue(item, kSecAttrAccessible)))
                    }
                } finally {
                    CFRelease(result.value)
                }
            }
        }

    /** CF 값을 Kotlin 객체로 옮긴다(문자열은 String). 원래 참조는 건드리지 않는다. */
    private fun bridged(ref: CPointer<*>?): Any? = ref?.let { CFBridgingRelease(CFRetain(it)) }
}
