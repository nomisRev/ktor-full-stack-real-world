package org.jetbrains.realworld.config

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.SimpleAuthenticationScheme
import io.ktor.server.auth.UnauthorizedHandler
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.MultiUnauthorizedHandler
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

/** Who makes the request: an [AuthenticatedUser], or [Anonymous] on routes that anyone may call. */
sealed interface Visitor {
    val userIdOrNull: Long?
}

/** A signed-in user. The subtype says how the request was authenticated. */
sealed interface AuthenticatedUser : Visitor {
    val userId: Long
    val user: User
    override val userIdOrNull: Long get() = userId
}

/** Authenticated by the token in the `Authorization` header. */
data class UserJWT(override val userId: Long, override val user: User) : AuthenticatedUser

/** Authenticated by the session cookie of the web app. [user] carries no token: a script must not get one. */
data class UserSession(override val userId: Long, override val user: User) : AuthenticatedUser

data object Anonymous : Visitor {
    override val userIdOrNull: Long? get() = null
}

/** Typed JWT scheme of the API, for the clients that send an `Authorization: Token …` header. */
typealias JwtAuth = SimpleAuthenticationScheme<UserJWT>

fun jwtAuth(config: JwtConfig, users: UserService): JwtAuth =
    jwt<UserJWT>("jwt") {
        realm = config.realm
        authSchemes("Token")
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

/** The answer when neither the session nor the token authenticates the request. */
internal val unauthorized = MultiUnauthorizedHandler {
    call.respond(HttpStatusCode.Unauthorized, GenericErrorModel("Token is missing, or invalid"))
}

/** Rejects the token with [message]; the call is answered here, so `onUnauthorized` is skipped. */
private suspend fun ApplicationCall.unauthorized(message: String): UserJWT? {
    respond(HttpStatusCode.Unauthorized, GenericErrorModel(message))
    return null
}
