package org.jetbrains.realworld.config

import io.ktor.server.application.Application
import kotlinx.serialization.Serializable
import org.jetbrains.realworld.article.ArticleRepository
import org.jetbrains.realworld.comment.CommentRepository
import org.jetbrains.realworld.profile.ProfileRepository
import org.jetbrains.realworld.user.Argon2Hasher
import org.jetbrains.realworld.user.UserService

class Dependencies(
    val auth: Auth,
    val users: UserService,
    val profiles: ProfileRepository,
    val comments: CommentRepository,
    val articles: ArticleRepository,
)

@Serializable
data class ServerConfig(
    val host: String,
    val port: Int,
)

/**
 * @param allowedOrigins the origins of the web app, such as `https://app.example.com`, that may call the API from a browser.
 * @param secureCookie whether the session cookie is sent over HTTPS only. Turn it off only for local development.
 */
@Serializable
data class WebConfig(
    val allowedOrigins: List<String>,
    val secureCookie: Boolean,
)

@Serializable
data class Config(
    val server: ServerConfig,
    val web: WebConfig,
    val jwt: JwtConfig,
    val database: DatabaseConfig,
)

fun Application.dependencies(config: Config): Dependencies {
    val database = setupDatabase(config.database)
    val userService = UserService(config.jwt, database, Argon2Hasher())
    val profileRepository = ProfileRepository(database)
    val articleRepository = ArticleRepository(database)
    val commentRepository = CommentRepository(database)
    val auth = Auth(jwtAuth(config.jwt, userService), sessionAuth(config.web, config.jwt.expiration, userService))
    return Dependencies(auth, userService, profileRepository, commentRepository, articleRepository)
}
