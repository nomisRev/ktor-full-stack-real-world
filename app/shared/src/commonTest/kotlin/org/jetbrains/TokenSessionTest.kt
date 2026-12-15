package org.jetbrains

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.test.runTest
import org.jetbrains.auth.InMemoryTokenStorage
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TokenSessionTest {
    @Test
    fun aTokenClientSignsOutWithoutCallingTheBackend() = runTest {
        val engine = MockEngine { respondOk() }
        val storage = InMemoryTokenStorage("token")
        val graph = AppGraph(storage, engine = engine)

        graph.signOut()

        assertTrue(engine.requestHistory.isEmpty())
        assertNull(storage.readToken())
    }
}
