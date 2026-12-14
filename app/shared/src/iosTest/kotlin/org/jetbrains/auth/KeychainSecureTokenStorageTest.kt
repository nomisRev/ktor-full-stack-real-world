package org.jetbrains.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeychainSecureTokenStorageTest {
    // A service of its own, so the tests never touch the token of an installed app.
    private val storage = KeychainSecureTokenStorage(service = "org.jetbrains.realworld.auth.test")

    @AfterTest
    fun clear() = runTest { storage.clearToken() }

    @Test
    fun readsNullWhenNothingIsStored() = runTest {
        storage.clearToken()

        assertNull(storage.readToken())
    }

    @Test
    fun readsBackTheSavedToken() = runTest {
        storage.saveToken("header.payload.signature")

        assertEquals("header.payload.signature", storage.readToken())
    }

    @Test
    fun savingAgainReplacesTheToken() = runTest {
        storage.saveToken("first")
        storage.saveToken("second")

        assertEquals("second", storage.readToken())
    }

    @Test
    fun clearRemovesTheToken() = runTest {
        storage.saveToken("token")
        storage.clearToken()

        assertNull(storage.readToken())
    }

    @Test
    fun clearingTwiceIsNotAnError() = runTest {
        storage.clearToken()
        storage.clearToken()
    }

    @Test
    fun aNewInstanceReadsTheTokenOfAnEarlierOne() = runTest {
        storage.saveToken("persisted")

        assertEquals("persisted", KeychainSecureTokenStorage(service = "org.jetbrains.realworld.auth.test").readToken())
    }
}
