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
import io.ktor.server.request.httpMethod
import io.ktor.server.routing.Route
import io.ktor.server.sessions.SessionStorageMemory
import io.ktor.server.sessions.maxAge
import kotlinx.serialization.Serializable
import org.jetbrains.realworld.user.UserService
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** What the server keeps for a signed-in browser. The cookie holds only the id of this session. */
@Serializable
data class StoredSession(val userId: Long, val expiresAt: Instant)

/** Typed session scheme of the web app: the browser holds a session id in an `HttpOnly` cookie. */
typealias SessionAuth = SessionAuthenticationScheme<StoredSession, UserSession>

/** The two ways to authenticate: a session cookie for the browser, a JWT for every other client. */
class Auth(val jwt: JwtAuth, val session: SessionAuth)

/**
 * Whether the request comes from the web app. A browser sets the `Origin` header itself on every request to
 * another origin and on every request that changes something; a page cannot set or change it.
 */
private fun ApplicationCall.isFromWebApp(web: WebConfig): Boolean =
    request.headers[HttpHeaders.Origin] in web.allowedOrigins

private val readOnlyMethods = setOf(HttpMethod.Get, HttpMethod.Head, HttpMethod.Options)

/**
 * Sessions live in memory: they end when the server restarts, and a second server instance would not know them.
 */
fun sessionAuth(web: WebConfig, lifetime: Duration, users: UserService): SessionAuth =
    session<StoredSession, UserSession>("realworld_session") {
        transport = SessionTransportType.CookieId(SessionStorageMemory()) {
            cookie.path = "/api"
            cookie.httpOnly = true
            cookie.secure = web.secureCookie
            cookie.maxAge = lifetime
            cookie.extensions["SameSite"] = "Strict"
        }
        validate { session ->
            when {
                // A request that changes something must come from the web app, so that another site cannot
                // use the cookie in a forged request. Reads have no effect, and CORS keeps other sites
                // from seeing the answer.
                call.request.httpMethod !in readOnlyMethods && !call.isFromWebApp(web) -> null
                session.expiresAt <= Clock.System.now() -> null
                else -> users.getUserOrNull(session.userId)?.let { UserSession(session.userId, it.copy(token = null)) }
            }
        }
    }

fun newSession(userId: Long, lifetime: Duration): StoredSession = StoredSession(userId, Clock.System.now() + lifetime)

/** Routes for a signed-in user: `call.principal` is a [UserSession] or a [UserJWT]. */
fun Route.authenticated(auth: Auth, build: context(PrincipalContext<AuthenticatedUser>) Route.() -> Unit) {
    authenticateWithAnyOf<AuthenticatedUser>(auth.session, auth.jwt, onUnauthorized = unauthorized, build = build)
}

/** Routes that anyone may call: `call.principal` is [Anonymous] when the request carries no credentials. */
fun Route.optionallyAuthenticated(auth: Auth, build: context(PrincipalContext<Visitor>) Route.() -> Unit) {
    authenticateWithAnyOf<Visitor>(
        auth.session,
        auth.jwt.orAnonymous<Visitor, _, _> { Anonymous },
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
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
    }
}

private fun Url.hostWithPort(): String = if (specifiedPort == 0) host else "$host:$specifiedPort"
