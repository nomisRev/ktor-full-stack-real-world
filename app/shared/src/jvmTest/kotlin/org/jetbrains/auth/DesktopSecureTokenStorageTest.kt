package org.jetbrains.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Talks to the real credential store, under a service name of its own. */
class DesktopSecureTokenStorageTest {
    private val osName = System.getProperty("os.name").lowercase()

    // macOS and Windows always have a credential store. A Linux machine may not, for example in CI.
    private val storeExpected = "mac" in osName || "windows" in osName

    private val storage = DesktopSecureTokenStorage.createOrNull("org.jetbrains.realworld.auth.test")

    @AfterTest
    fun cleanUp() = runTest {
        storage?.clearToken()
        storage?.close()
    }

    private fun withStorage(block: suspend (DesktopSecureTokenStorage) -> Unit) = runTest {
        if (storeExpected) assertNotNull(storage, "No credential store on $osName")
        if (storage != null) block(storage)
    }

    @Test
    fun readsNothingWhenNoTokenWasSaved() = withStorage { storage ->
        assertNull(storage.readToken())
    }

    @Test
    fun readsTheSavedToken() = withStorage { storage ->
        storage.saveToken("first-token")
        assertEquals("first-token", storage.readToken())
    }

    @Test
    fun savingAgainReplacesTheToken() = withStorage { storage ->
        storage.saveToken("first-token")
        storage.saveToken("second-token")
        assertEquals("second-token", storage.readToken())
    }

    @Test
    fun readsNothingAfterTheTokenWasCleared() = withStorage { storage ->
        storage.saveToken("first-token")
        storage.clearToken()
        assertNull(storage.readToken())
    }

    @Test
    fun clearingWithoutATokenDoesNothing() = withStorage { storage ->
        storage.clearToken()
        assertNull(storage.readToken())
    }

    @Test
    fun aTokenSavedByOneInstanceIsReadByAnother() = withStorage { storage ->
        storage.saveToken("first-token")
        val other = assertNotNull(DesktopSecureTokenStorage.createOrNull("org.jetbrains.realworld.auth.test"))
        other.use { assertEquals("first-token", it.readToken()) }
    }

    @Test
    fun storesATokenOfRealisticLength() = withStorage { storage ->
        // Windows limits a credential to 2560 bytes; a JWT from the backend is a few hundred.
        val token = "a".repeat(1024)
        storage.saveToken(token)
        assertEquals(token, storage.readToken())
    }
}
