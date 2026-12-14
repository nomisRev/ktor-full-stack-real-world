package org.jetbrains

import androidx.lifecycle.ViewModel
import io.ktor.client.HttpClient
import org.jetbrains.auth.AuthRepository
import org.jetbrains.auth.SecureTokenStorage

/**
 * Holds the app-wide dependencies shared by all view models.
 *
 * It is a [ViewModel] so it lives in the same `ViewModelStore` as the view models that use it:
 * the [client] survives recomposition and is closed only when the store is cleared,
 * after which none of the view models that captured it remain in use.
 */
class AppDependencies(
    secureTokenStorage: SecureTokenStorage,
    createClient: (AuthRepository) -> HttpClient,
) : ViewModel() {
    val authRepository: AuthRepository = AuthRepository(secureTokenStorage)
    val client: HttpClient = createClient(authRepository)

    override fun onCleared() {
        client.close()
    }
}
