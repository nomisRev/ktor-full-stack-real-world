package org.jetbrains.realworld.config

import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.cors.routing.CORS
import org.jetbrains.realworld.user.SESSION_COOKIE_HEADER
import org.jetbrains.realworld.user.User
import kotlin.time.Duration

private const val SESSION_COOKIE = "realworld_session"
private const val COOKIE_PATH = "/api"

/** Whether the client asked for a cookie session, see [SESSION_COOKIE_HEADER]. */
val ApplicationCall.wantsSessionCookie: Boolean
    get() = request.headers[SESSION_COOKIE_HEADER] != null

/** The token from the session cookie. The cookie only counts on requests that carry [SESSION_COOKIE_HEADER]. */
val ApplicationCall.sessionCookieToken: String?
    get() = if (wantsSessionCookie) request.cookies[SESSION_COOKIE] else null

/**
 * Prepares [user] for the response body. A browser client gets the token in an `HttpOnly` cookie that
 * scripts cannot read, and never in the body; every other client gets it in the body.
 */
fun ApplicationCall.sessionUser(user: User, web: WebConfig, lifetime: Duration): User {
    if (!wantsSessionCookie) return user
    user.token?.let { token -> response.cookies.append(sessionCookie(token, web, lifetime.inWholeSeconds)) }
    return user.copy(token = null)
}

/** Hides the token from a browser client, which already holds it in the session cookie. */
fun ApplicationCall.withoutTokenForBrowser(user: User): User =
    if (wantsSessionCookie) user.copy(token = null) else user

fun ApplicationCall.clearSessionCookie(web: WebConfig) {
    response.cookies.append(sessionCookie(value = "", web, maxAgeSeconds = 0))
}

private fun sessionCookie(value: String, web: WebConfig, maxAgeSeconds: Long) = Cookie(
    name = SESSION_COOKIE,
    value = value,
    maxAge = maxAgeSeconds.toInt(),
    path = COOKIE_PATH,
    secure = web.secureCookie,
    httpOnly = true,
    extensions = mapOf("SameSite" to "Strict"),
)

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
