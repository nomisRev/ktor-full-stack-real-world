package org.jetbrains.realworld.user

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.clearSession
import io.ktor.server.auth.setSession
import io.ktor.server.request.receive
import io.ktor.server.resources.delete
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import org.jetbrains.realworld.config.Auth
import org.jetbrains.realworld.config.newSession
import org.jetbrains.realworld.error.GenericErrorModel
import kotlin.time.Duration

/**
 * Sign-in for the web app, next to the token routes of the Conduit API in [userRoutes]. These start a session
 * on the server and answer with an `HttpOnly` cookie that holds its id, and with no token in the body.
 */
fun Route.sessionRoutes(userService: UserService, auth: Auth, sessionLifetime: Duration) {
    post<SessionResource> {
        val request = call.receive<UserLoginRequest>()

        when (val result = userService.loginUser(request.user)) {
            is UserService.LoginResult.Success -> {
                auth.session.setSession(newSession(result.userId, sessionLifetime))
                call.respond(HttpStatusCode.OK, UserResponse(result.user.copy(token = null)))
            }
            is UserService.LoginResult.UserNotFound,
            is UserService.LoginResult.InvalidCredentials -> call.respond(
                HttpStatusCode.UnprocessableEntity,
                GenericErrorModel("email or password is invalid")
            )
        }
    }

    post<SessionResource.Register> {
        val request = call.receive<NewUserRequest>()

        when (val result = userService.registerUser(request.user)) {
            is UserService.RegistrationResult.Success -> {
                auth.session.setSession(newSession(result.userId, sessionLifetime))
                call.respond(HttpStatusCode.Created, UserResponse(result.user.copy(token = null)))
            }
            is UserService.RegistrationResult.Conflict -> call.respond(
                HttpStatusCode.UnprocessableEntity,
                GenericErrorModel(result.message)
            )
        }
    }

    // Not authenticated on purpose: an expired session must still be able to drop its cookie.
    delete<SessionResource> {
        auth.session.clearSession()
        call.respond(HttpStatusCode.NoContent)
    }
}
