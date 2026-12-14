package org.jetbrains.auth

/**
 * Persists the auth token. Each platform has its own implementation, which the platform entry point
 * creates and hands to [org.jetbrains.AppGraph].
 */
interface SecureTokenStorage {
    suspend fun readToken(): String?
    suspend fun saveToken(token: String)
    suspend fun clearToken()
}

/**
 * Keeps the token in memory only, so it is gone when the app restarts.
 *
 * For previews and tests, and for a platform without a secure store.
 */
class InMemoryTokenStorage(private var token: String? = null) : SecureTokenStorage {
    override suspend fun readToken(): String? = token

    override suspend fun saveToken(token: String) {
        this.token = token
    }

    override suspend fun clearToken() {
        token = null
    }
}
