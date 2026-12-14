package org.jetbrains.auth

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleWhenUnlockedThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

private const val KEYCHAIN_SERVICE = "org.jetbrains.realworld.auth"
private const val TOKEN_ACCOUNT = "auth-token"

/** Stores the token in the iOS Keychain. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeychainSecureTokenStorage(
    private val service: String = KEYCHAIN_SERVICE,
) : SecureTokenStorage {
    override suspend fun readToken(): String? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = keychainQuery(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to service,
            kSecAttrAccount to TOKEN_ACCOUNT,
            kSecReturnData to kCFBooleanTrue,
            kSecMatchLimit to kSecMatchLimitOne,
        ) { query -> SecItemCopyMatching(query, result.ptr) }
        // Any failure reads as "no token": the app then starts signed out instead of failing at launch.
        if (status != errSecSuccess) return@memScoped null
        val data = CFBridgingRelease(result.value) as? NSData ?: return@memScoped null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    override suspend fun saveToken(token: String) {
        deleteExistingToken()
        val tokenData = checkNotNull(NSString.create(string = token).dataUsingEncoding(NSUTF8StringEncoding))
        val status = keychainQuery(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to service,
            kSecAttrAccount to TOKEN_ACCOUNT,
            kSecAttrAccessible to kSecAttrAccessibleWhenUnlockedThisDeviceOnly,
            kSecValueData to tokenData,
        ) { attributes -> SecItemAdd(attributes, null) }
        check(status == errSecSuccess) { "Unable to save token in Keychain (status=$status)" }
    }

    override suspend fun clearToken() {
        deleteExistingToken()
    }

    private fun deleteExistingToken() {
        val status = keychainQuery(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to service,
            kSecAttrAccount to TOKEN_ACCOUNT,
        ) { query -> SecItemDelete(query) }
        check(status == errSecSuccess || status == errSecItemNotFound) {
            "Unable to delete token from Keychain (status=$status)"
        }
    }
}

/**
 * Builds a `CFDictionary` for a Keychain call. A Kotlin map cannot be cast to `CFDictionaryRef`:
 * Core Foundation constants are added as they are, and Kotlin values (`String`, `NSData`) are
 * bridged and released again after [block].
 */
@OptIn(ExperimentalForeignApi::class)
private inline fun <T> keychainQuery(
    vararg entries: Pair<CFStringRef?, Any?>,
    block: (CFDictionaryRef?) -> T,
): T {
    val dictionary = CFDictionaryCreateMutable(
        null,
        entries.size.convert(),
        kCFTypeDictionaryKeyCallBacks.ptr,
        kCFTypeDictionaryValueCallBacks.ptr,
    )
    val bridged = mutableListOf<CFTypeRef?>()
    try {
        for ((key, value) in entries) {
            val reference: CFTypeRef? = if (value is CPointer<*>) value else CFBridgingRetain(value).also(bridged::add)
            CFDictionaryAddValue(dictionary, key, reference)
        }
        return block(dictionary)
    } finally {
        bridged.forEach(::CFRelease)
        CFRelease(dictionary)
    }
}
