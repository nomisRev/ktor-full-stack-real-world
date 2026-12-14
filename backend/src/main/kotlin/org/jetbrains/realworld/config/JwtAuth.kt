package org.jetbrains.realworld.config

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.http.auth.HttpAuthHeader
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.SimpleAuthenticationScheme
import io.ktor.server.auth.UnauthorizedHandler
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.parseAuthorizationHeader
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.ApplicationRequest
import io.ktor.server.response.respond
import kotlinx.serialization.Serializable
import org.jetbrains.realworld.error.GenericErrorModel
import org.jetbrains.realworld.user.User
import org.jetbrains.realworld.user.UserService
import java.util.*
import kotlin.time.Duration

@Serializable
data class JwtConfig(
    val secret: String,
    val issuer: String,
    val audience: String,
    val realm: String,
    val expiration: Duration,
)

data class UserJWT(val userId: Long, val user: User)

/** Typed authentication scheme of the API: routes inside `authenticateWith(auth)` read a [UserJWT] from `call.principal`. */
typealias JwtAuth = SimpleAuthenticationScheme<UserJWT>

fun jwtAuth(config: JwtConfig, users: UserService): JwtAuth =
    jwt<UserJWT>("jwt") {
        realm = config.realm
        authSchemes("Token")
        // The Authorization header, or for a browser client the session cookie.
        authHeader { call ->
            call.request.parseAuthorizationHeaderOrNull()
                ?: call.sessionCookieToken?.let { HttpAuthHeader.Single("Token", it) }
        }
        verifier(
            JWT
                .require(Algorithm.HMAC256(config.secret))
                .withIssuer(config.issuer)
                .withAudience(config.audience)
                .build()
        )
        validate { credential ->
            val expired = credential.expiresAt?.before(Date()) == true
            val userId = credential.getClaim("user_id", Long::class)
            when {
                userId == null -> unauthorized("Invalid token")
                expired -> unauthorized("Token has expired")
                else -> when (val user = users.getUserOrNull(userId)) {
                    null -> unauthorized("User doesn't exist")
                    else -> UserJWT(userId, user)
                }
            }
        }
        onUnauthorized = UnauthorizedHandler {
            call.respond(HttpStatusCode.Unauthorized, GenericErrorModel("Token is missing, or invalid"))
        }
    }

private fun ApplicationRequest.parseAuthorizationHeaderOrNull(): HttpAuthHeader? =
    try {
        parseAuthorizationHeader()
    } catch (_: BadRequestException) {
        null
    }

/** Rejects the token with [message]; the call is answered here, so `onUnauthorized` is skipped. */
private suspend fun ApplicationCall.unauthorized(message: String): UserJWT? {
    respond(HttpStatusCode.Unauthorized, GenericErrorModel(message))
    return null
}
