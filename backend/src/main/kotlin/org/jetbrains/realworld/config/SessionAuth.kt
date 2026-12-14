package org.jetbrains.realworld.config

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.auth.PrincipalContext
import io.ktor.server.auth.SessionAuthenticationScheme
import io.ktor.server.auth.SessionTransportType
import io.ktor.server.auth.authenticateWithAnyOf
import io.ktor.server.auth.orAnonymous
import io.ktor.server.auth.session
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.routing.Route
import io.ktor.server.sessions.SessionStorageMemory
import io.ktor.server.sessions.maxAge
import kotlinx.serialization.Serializable
import org.jetbrains.realworld.user.SESSION_COOKIE_HEADER
import org.jetbrains.realworld.user.UserService
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** What the server keeps for a signed-in browser. The cookie holds only the id of this session. */
@Serializable
data class UserSession(val userId: Long, val expiresAt: Instant)

/** Typed session scheme of the web app: the browser holds a session id in an `HttpOnly` cookie. */
typealias SessionAuth = SessionAuthenticationScheme<UserSession, UserJWT>

/** The two ways to authenticate: a session cookie for the browser, a JWT for every other client. */
class Auth(val jwt: JwtAuth, val session: SessionAuth)

/** Whether the client asked for a cookie session, see [SESSION_COOKIE_HEADER]. */
val ApplicationCall.wantsSessionCookie: Boolean
    get() = request.headers[SESSION_COOKIE_HEADER] != null

/**
 * Sessions live in memory: they end when the server restarts, and a second server instance would not know them.
 */
fun sessionAuth(web: WebConfig, lifetime: Duration, users: UserService): SessionAuth =
    session<UserSession, UserJWT>("realworld_session") {
        transport = SessionTransportType.CookieId(SessionStorageMemory()) {
            cookie.path = "/api"
            cookie.httpOnly = true
            cookie.secure = web.secureCookie
            cookie.maxAge = lifetime
            cookie.extensions["SameSite"] = "Strict"
        }
        validate { session ->
            when {
                // Another site can make the browser send the cookie, but it cannot add this header
                // without passing the CORS check. So the cookie alone never authenticates.
                !call.wantsSessionCookie -> null
                session.expiresAt <= Clock.System.now() -> null
                else -> users.getUserOrNull(session.userId)?.let { UserJWT(session.userId, it.copy(token = null)) }
            }
        }
    }

fun newSession(userId: Long, lifetime: Duration): UserSession = UserSession(userId, Clock.System.now() + lifetime)

/** Routes for a signed-in user: `call.principal` is the [UserJWT] of the session or of the token. */
fun Route.authenticated(auth: Auth, build: context(PrincipalContext<UserJWT>) Route.() -> Unit) {
    authenticateWithAnyOf<UserJWT>(auth.session, auth.jwt, onUnauthorized = unauthorized, build = build)
}

/** Routes that anyone may call: `call.principal` is [Anonymous] when the request carries no credentials. */
fun Route.optionallyAuthenticated(auth: Auth, build: context(PrincipalContext<Viewer>) Route.() -> Unit) {
    authenticateWithAnyOf<Viewer>(
        auth.session,
        auth.jwt.orAnonymous<Viewer, _, _> { Anonymous },
        onUnauthorized = unauthorized,
        build = build,
    )
}

/** Lets the web app, and only the web app, call the API from a browser and send the session cookie. */
fun Application.configureCors(web: WebConfig) {
    install(CORS) {
        web.allowedOrigins.forEach { origin ->
            val url = Url(origin)
            allowHost(url.hostWithPort(), schemes = listOf(url.protocol.name))
        }
        allowCredentials = true
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        allowHeader(SESSION_COOKIE_HEADER)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
    }
}

private fun Url.hostWithPort(): String = if (specifiedPort == 0) host else "$host:$specifiedPort"
