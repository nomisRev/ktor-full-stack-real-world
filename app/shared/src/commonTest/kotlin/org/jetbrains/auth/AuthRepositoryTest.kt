package org.jetbrains.auth

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthRepositoryTest {
    @Test
    fun startsWithoutToken() {
        val repository = AuthRepository(FakeSecureTokenStorage(storedToken = "persisted"))

        assertNull(repository.currentToken)
        assertNull(repository.token.value)
        assertFalse(repository.isAuthenticated.value)
    }

    @Test
    fun restoreSessionReadsTokenFromStorageAndSignsIn() = runTest {
        val repository = AuthRepository(FakeSecureTokenStorage(storedToken = "persisted"))

        repository.restoreSession { HttpStatusCode.OK }

        assertEquals("persisted", repository.currentToken)
        assertEquals("persisted", repository.token.value)
        assertTrue(repository.isAuthenticated.value)
    }

    @Test
    fun restoreSessionWithEmptyStorageStaysSignedOut() = runTest {
        val repository = AuthRepository(FakeSecureTokenStorage())

        repository.restoreSession { error("No token to check") }

        assertNull(repository.currentToken)
        assertFalse(repository.isAuthenticated.value)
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
        assertTrue(repository.isAuthenticated.value)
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
        assertFalse(repository.isAuthenticated.value)
    }

    @Test
    fun savedTokenSurvivesANewRepository() = runTest {
        val storage = FakeSecureTokenStorage()
        AuthRepository(storage).saveToken("new-token")

        val restarted = AuthRepository(storage)
        restarted.restoreSession { HttpStatusCode.OK }

        assertEquals("new-token", restarted.currentToken)
    }
}
