package org.jetbrains.realworld.user

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.setCookie
import org.jetbrains.realworld.withApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WEB_ORIGIN = "http://localhost:8081"

class SessionCookieTest {

    private suspend fun HttpClient.register(user: NewUser, browser: Boolean): HttpResponse =
        post(if (browser) "/api/session/register" else "/api/users") {
            contentType(ContentType.Application.Json)
            if (browser) header(HttpHeaders.Origin, WEB_ORIGIN)
            setBody(NewUserRequest(user))
        }

    private suspend fun HttpClient.login(user: NewUser, browser: Boolean): HttpResponse =
        post(if (browser) "/api/session" else "/api/users/login") {
            contentType(ContentType.Application.Json)
            if (browser) header(HttpHeaders.Origin, WEB_ORIGIN)
            setBody(UserLoginRequest(UserLogin(user.email, user.password)))
        }

    private fun HttpResponse.sessionCookie(): Cookie? = setCookie().singleOrNull { it.name == "realworld_session" }

    private suspend fun HttpClient.currentUser(cookie: Cookie?, browser: Boolean): HttpResponse =
        get("/api/user") {
            if (browser) header(HttpHeaders.Origin, WEB_ORIGIN)
            if (cookie != null) header(HttpHeaders.Cookie, "${cookie.name}=${cookie.value}")
        }

    @Test
    fun aBrowserLoginAnswersWithAnHttpOnlyCookieAndNoTokenInTheBody() = withApp {
        val user = newTestUser()
        assertEquals(HttpStatusCode.Created, register(user, browser = false).status)

        val response = login(user, browser = true)

        assertEquals(HttpStatusCode.OK, response.status)
        assertNull(response.body<UserResponse>().user.token)
        val cookie = assertNotNull(response.sessionCookie())
        assertTrue(cookie.httpOnly)
        assertEquals("/api", cookie.path)
        assertEquals("Strict", cookie.extensions["SameSite"])
        assertEquals(3600, cookie.maxAge)
    }

    @Test
    fun aBrowserRegistrationAnswersWithACookieAndNoTokenInTheBody() = withApp {
        val response = register(newTestUser(), browser = true)

        assertEquals(HttpStatusCode.Created, response.status)
        assertNull(response.body<UserResponse>().user.token)
        assertNotNull(response.sessionCookie())
    }

    @Test
    fun otherClientsGetTheTokenInTheBodyAndNoCookie() = withApp {
        val user = newTestUser()
        assertEquals(HttpStatusCode.Created, register(user, browser = false).status)

        val response = login(user, browser = false)

        assertNotNull(response.body<UserResponse>().user.token)
        assertNull(response.sessionCookie())
    }

    @Test
    fun theCookieAuthenticatesABrowserRequestWithoutRevealingTheToken() = withApp {
        val user = newTestUser()
        val cookie = register(user, browser = true).sessionCookie()

        val response = currentUser(cookie, browser = true)

        assertEquals(HttpStatusCode.OK, response.status)
        val current = response.body<UserResponse>().user
        assertEquals(user.email, current.email)
        assertNull(current.token)
    }

    @Test
    fun theCookieDoesNotAuthenticateAChangeFromOutsideTheWebApp() = withApp {
        // A forged request: the cookie is attached, but the request does not come from the web app.
        val cookie = assertNotNull(register(newTestUser(), browser = true).sessionCookie())

        val response = put("/api/user") {
            contentType(ContentType.Application.Json)
            header(HttpHeaders.Cookie, "${cookie.name}=${cookie.value}")
            setBody(UserUpdateRequest(UserUpdate(bio = "forged")))
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun theCookieAuthenticatesAReadWithoutAnOriginHeader() = withApp {
        // A browser sends no Origin header on a GET to its own origin.
        val cookie = register(newTestUser(), browser = true).sessionCookie()

        assertEquals(HttpStatusCode.OK, currentUser(cookie, browser = false).status)
    }

    @Test
    fun aBrowserRequestWithoutACookieIsUnauthorized() = withApp {
        assertEquals(HttpStatusCode.Unauthorized, currentUser(cookie = null, browser = true).status)
    }

    @Test
    fun theConduitLoginAnswersABrowserWithATokenAndNoCookie() = withApp {
        // The Conduit routes behave the same for every caller; only /api/session starts a session.
        val user = newTestUser()
        assertEquals(HttpStatusCode.Created, register(user, browser = false).status)

        val response = post("/api/users/login") {
            contentType(ContentType.Application.Json)
            header(HttpHeaders.Origin, WEB_ORIGIN)
            setBody(UserLoginRequest(UserLogin(user.email, user.password)))
        }

        assertNotNull(response.body<UserResponse>().user.token)
        assertNull(response.sessionCookie())
    }

    @Test
    fun aWrongPasswordStartsNoSession() = withApp {
        val user = newTestUser()
        assertEquals(HttpStatusCode.Created, register(user, browser = false).status)

        val response = login(user.copy(password = "wrong-password"), browser = true)

        assertEquals(HttpStatusCode.UnprocessableEntity, response.status)
        assertNull(response.sessionCookie())
    }

    @Test
    fun theCookieHoldsASessionIdAndNotTheToken() = withApp {
        val user = newTestUser()
        val token = assertNotNull(register(user, browser = false).body<UserResponse>().user.token)

        val cookie = assertNotNull(login(user, browser = true).sessionCookie())

        assertTrue(cookie.value.isNotBlank())
        assertTrue(token !in cookie.value)
        assertTrue('.' !in cookie.value, "a JWT has dots, a session id has none")
    }

    @Test
    fun logoutEndsTheSessionOnTheServer() = withApp {
        val cookie = assertNotNull(register(newTestUser(), browser = true).sessionCookie())
        assertEquals(HttpStatusCode.OK, currentUser(cookie, browser = true).status)

        val response = delete("/api/session") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.Cookie, "${cookie.name}=${cookie.value}")
        }

        assertEquals(HttpStatusCode.NoContent, response.status)
        val cleared = assertNotNull(response.sessionCookie())
        assertEquals("", cleared.value)
        assertEquals(0, cleared.maxAge)
        // A copy of the old cookie is worthless after logout.
        assertEquals(HttpStatusCode.Unauthorized, currentUser(cookie, browser = true).status)
    }

    @Test
    fun logoutWithoutASessionSucceeds() = withApp {
        val response = delete("/api/session") { header(HttpHeaders.Origin, WEB_ORIGIN) }

        assertEquals(HttpStatusCode.NoContent, response.status)
    }

    @Test
    fun eachLoginGetsItsOwnSession() = withApp {
        val user = newTestUser()
        val first = assertNotNull(register(user, browser = true).sessionCookie())
        val second = assertNotNull(login(user, browser = true).sessionCookie())

        assertTrue(first.value != second.value)
    }

    @Test
    fun anUnknownSessionIdIsUnauthorized() = withApp {
        val response = get("/api/user") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.Cookie, "realworld_session=0123456789abcdef0123456789abcdef")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun publicRoutesAnswerABrowserWithoutASession() = withApp {
        val response = get("/api/articles") { header(HttpHeaders.Origin, WEB_ORIGIN) }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun publicRoutesAnswerABrowserWhoseSessionIsGone() = withApp {
        // After a server restart the browser still sends the id of a session that no longer exists.
        val response = get("/api/articles") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.Cookie, "realworld_session=0123456789abcdef0123456789abcdef")
        }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun theSessionAuthenticatesOtherRoutes() = withApp {
        val cookie = assertNotNull(register(newTestUser(), browser = true).sessionCookie())

        val response = get("/api/articles/feed") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.Cookie, "${cookie.name}=${cookie.value}")
        }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun theWebOriginPassesThePreflightWithCredentials() = withApp {
        val response = options("/api/session") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(WEB_ORIGIN, response.headers[HttpHeaders.AccessControlAllowOrigin])
        assertEquals("true", response.headers[HttpHeaders.AccessControlAllowCredentials])
    }

    @Test
    fun anotherOriginFailsThePreflight() = withApp {
        val response = options("/api/session") {
            header(HttpHeaders.Origin, "https://evil.example")
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertNull(response.headers[HttpHeaders.AccessControlAllowOrigin])
    }

    @Test
    fun aRequestFromAnotherOriginIsRejected() = withApp {
        val cookie = register(newTestUser(), browser = true).sessionCookie()

        val response = get("/api/user") {
            header(HttpHeaders.Origin, "https://evil.example")
            header(HttpHeaders.Cookie, "${cookie!!.name}=${cookie.value}")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }
}
