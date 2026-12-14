package org.jetbrains.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AuthRepositoryTest {
    @Test
    fun startsWithoutToken() {
        val repository = AuthRepository(FakeSecureTokenStorage(storedToken = "persisted"))

        assertNull(repository.currentToken)
        assertNull(repository.token.value)
    }

    @Test
    fun loadPersistedTokenReadsFromStorage() = runTest {
        val repository = AuthRepository(FakeSecureTokenStorage(storedToken = "persisted"))

        repository.loadPersistedToken()

        assertEquals("persisted", repository.currentToken)
        assertEquals("persisted", repository.token.value)
    }

    @Test
    fun loadPersistedTokenWithEmptyStorageKeepsNoToken() = runTest {
        val repository = AuthRepository(FakeSecureTokenStorage())

        repository.loadPersistedToken()

        assertNull(repository.currentToken)
    }

    @Test
    fun saveTokenPersistsAndExposesToken() = runTest {
        val storage = FakeSecureTokenStorage()
        val repository = AuthRepository(storage)

        repository.saveToken("new-token")

        assertEquals("new-token", storage.storedToken)
        assertEquals(1, storage.saveCount)
        assertEquals("new-token", repository.currentToken)
        assertEquals("new-token", repository.token.value)
    }

    @Test
    fun clearTokenRemovesPersistedAndInMemoryToken() = runTest {
        val storage = FakeSecureTokenStorage()
        val repository = AuthRepository(storage)
        repository.saveToken("new-token")

        repository.clearToken()

        assertNull(storage.storedToken)
        assertEquals(1, storage.clearCount)
        assertNull(repository.currentToken)
        assertNull(repository.token.value)
    }

    @Test
    fun savedTokenSurvivesANewRepository() = runTest {
        val storage = FakeSecureTokenStorage()
        AuthRepository(storage).saveToken("new-token")

        val restarted = AuthRepository(storage)
        restarted.loadPersistedToken()

        assertEquals("new-token", restarted.currentToken)
    }
}
