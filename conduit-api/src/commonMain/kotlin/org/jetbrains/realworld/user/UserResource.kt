package org.jetbrains.realworld.user

import io.ktor.resources.Resource
import kotlinx.serialization.Serializable
import org.jetbrains.realworld.Root

@Resource("/users")
class UsersResource(val root: Root = Root) {
    @Resource("login")
    class Login(val parent: UsersResource)

    /** Ends a cookie session: the browser cannot remove the cookie itself. */
    @Resource("logout")
    class Logout(val parent: UsersResource)
}

/**
 * Browser clients send this header, with any value, on every request to opt in to a cookie session.
 *
 * Login and registration then answer with an `HttpOnly` cookie that holds a session id instead of a token in the body, and later
 * requests are authenticated by that cookie. The backend ignores the cookie on requests without the header:
 * another site cannot add a custom header without passing the CORS check, which keeps the cookie from being
 * used in forged requests.
 */
const val SESSION_COOKIE_HEADER = "X-Session-Cookie"

@Resource("/user")
class UserResource(val root: Root = Root)

@Serializable
data class User(
    val email: String,
    val username: String,
    val bio: String? = null,
    val image: String? = null,
    val token: String? = null
)

@Serializable
data class NewUserRequest(val user: NewUser)

@Serializable
data class NewUser(val username: String, val email: String, val password: String)

@Serializable
data class UserLoginRequest(val user: UserLogin)

@Serializable
data class UserLogin(val email: String, val password: String)

@Serializable
data class UserUpdateRequest(val user: UserUpdate)

@Serializable
data class UserUpdate(
    val email: String? = null,
    val username: String? = null,
    val password: String? = null,
    val bio: String? = null,
    val image: String? = null
)

@Serializable
data class UserResponse(val user: User)
