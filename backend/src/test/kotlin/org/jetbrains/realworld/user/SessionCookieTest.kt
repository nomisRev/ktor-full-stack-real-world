package org.jetbrains.realworld.user

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.client.request.post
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
        post("/api/users") {
            contentType(ContentType.Application.Json)
            if (browser) header(SESSION_COOKIE_HEADER, "1")
            setBody(NewUserRequest(user))
        }

    private suspend fun HttpClient.login(user: NewUser, browser: Boolean): HttpResponse =
        post("/api/users/login") {
            contentType(ContentType.Application.Json)
            if (browser) header(SESSION_COOKIE_HEADER, "1")
            setBody(UserLoginRequest(UserLogin(user.email, user.password)))
        }

    private fun HttpResponse.sessionCookie(): Cookie? = setCookie().singleOrNull { it.name == "realworld_session" }

    private suspend fun HttpClient.currentUser(cookie: Cookie?, browser: Boolean): HttpResponse =
        get("/api/user") {
            if (browser) header(SESSION_COOKIE_HEADER, "1")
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
    fun theCookieIsIgnoredWithoutTheSessionHeader() = withApp {
        // What a forged cross-site request looks like: the browser attaches the cookie, but not the header.
        val cookie = register(newTestUser(), browser = true).sessionCookie()

        val response = currentUser(cookie, browser = false)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun aBrowserRequestWithoutACookieIsUnauthorized() = withApp {
        assertEquals(HttpStatusCode.Unauthorized, currentUser(cookie = null, browser = true).status)
    }

    @Test
    fun logoutExpiresTheCookie() = withApp {
        val response = post("/api/users/logout") { header(SESSION_COOKIE_HEADER, "1") }

        assertEquals(HttpStatusCode.NoContent, response.status)
        val cookie = assertNotNull(response.sessionCookie())
        assertEquals("", cookie.value)
        assertEquals(0, cookie.maxAge)
        assertTrue(cookie.httpOnly)
    }

    @Test
    fun theWebOriginPassesThePreflightWithCredentials() = withApp {
        val response = options("/api/users/login") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type, x-session-cookie")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(WEB_ORIGIN, response.headers[HttpHeaders.AccessControlAllowOrigin])
        assertEquals("true", response.headers[HttpHeaders.AccessControlAllowCredentials])
    }

    @Test
    fun anotherOriginFailsThePreflight() = withApp {
        val response = options("/api/users/login") {
            header(HttpHeaders.Origin, "https://evil.example")
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type, x-session-cookie")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertNull(response.headers[HttpHeaders.AccessControlAllowOrigin])
    }

    @Test
    fun aRequestFromAnotherOriginIsRejected() = withApp {
        val cookie = register(newTestUser(), browser = true).sessionCookie()

        val response = get("/api/user") {
            header(HttpHeaders.Origin, "https://evil.example")
            header(SESSION_COOKIE_HEADER, "1")
            header(HttpHeaders.Cookie, "${cookie!!.name}=${cookie.value}")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }
}
