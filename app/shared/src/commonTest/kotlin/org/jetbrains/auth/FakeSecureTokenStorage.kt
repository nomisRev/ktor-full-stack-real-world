package org.jetbrains.auth

/** In-memory [SecureTokenStorage] that records how it was used. */
class FakeSecureTokenStorage(var storedToken: String? = null) : SecureTokenStorage {
    var saveCount = 0
        private set
    var clearCount = 0
        private set

    override suspend fun readToken(): String? = storedToken

    override suspend fun saveToken(token: String) {
        saveCount++
        storedToken = token
    }

    override suspend fun clearToken() {
        clearCount++
        storedToken = null
    }
}
