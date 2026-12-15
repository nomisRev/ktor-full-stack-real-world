package org.jetbrains.auth

import com.github.javakeyring.BackendNotSupportedException
import com.github.javakeyring.Keyring
import com.github.javakeyring.PasswordAccessException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val KEYRING_SERVICE = "org.jetbrains.realworld.auth"
private const val KEYRING_ACCOUNT = "auth_token"

/**
 * Stores the token in the credential store of the operating system: Keychain on macOS, Credential Manager
 * on Windows, and the Secret Service or KWallet on Linux.
 *
 * The store keeps the token encrypted for the logged-in user. It does not protect the token from other
 * programs that run as the same user.
 */
class DesktopSecureTokenStorage private constructor(
    private val keyring: Keyring,
    private val service: String,
) : SecureTokenStorage, AutoCloseable {

    override suspend fun readToken(): String? = withContext(Dispatchers.IO) {
        try {
            keyring.getPassword(service, KEYRING_ACCOUNT)
        } catch (_: PasswordAccessException) {
            // The stores report a missing entry and an unreadable one the same way.
            null
        }
    }

    override suspend fun saveToken(token: String) = withContext(Dispatchers.IO) {
        keyring.setPassword(service, KEYRING_ACCOUNT, token)
    }

    override suspend fun clearToken() = withContext(Dispatchers.IO) {
        try {
            keyring.deletePassword(service, KEYRING_ACCOUNT)
        } catch (_: PasswordAccessException) {
            // Nothing was stored.
        }
    }

    override fun close() {
        keyring.close()
    }

    companion object {
        /**
         * Returns `null` when this system has no credential store, for example Linux without a keyring
         * service. There is no fallback to a file: the caller then keeps the token in memory only.
         */
        fun createOrNull(service: String = KEYRING_SERVICE): DesktopSecureTokenStorage? =
            try {
                DesktopSecureTokenStorage(Keyring.create(), service)
            } catch (_: BackendNotSupportedException) {
                null
            }
    }
}
