package org.jetbrains.auth

import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.test.runTest
import org.jetbrains.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TokenAuthRepositoryTest {
    @Test
    fun startsWithoutToken() {
        val repository = TokenAuthRepository(FakeSecureTokenStorage(storedToken = "persisted"))

        assertNull(repository.currentToken)
        assertNull(repository.token.value)
        assertFalse(repository.isAuthenticated.value)
    }

    @Test
    fun restoreSessionReadsTokenFromStorageAndSignsIn() = runTest {
        val repository = TokenAuthRepository(FakeSecureTokenStorage(storedToken = "persisted"))

        repository.restoreSession(testHttpClient { respondOk() })

        assertEquals("persisted", repository.currentToken)
        assertEquals("persisted", repository.token.value)
        assertTrue(repository.isAuthenticated.value)
    }

    @Test
    fun restoreSessionWithEmptyStorageStaysSignedOut() = runTest {
        val repository = TokenAuthRepository(FakeSecureTokenStorage())

        repository.restoreSession(testHttpClient { error("No token to check") })

        assertNull(repository.currentToken)
        assertFalse(repository.isAuthenticated.value)
    }

    @Test
    fun saveTokenPersistsAndExposesToken() = runTest {
        val storage = FakeSecureTokenStorage()
        val repository = TokenAuthRepository(storage)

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
        val repository = TokenAuthRepository(storage)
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
        TokenAuthRepository(storage).saveToken("new-token")

        val restarted = TokenAuthRepository(storage)
        restarted.restoreSession(testHttpClient { respondOk() })

        assertEquals("new-token", restarted.currentToken)
    }
}
