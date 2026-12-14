package org.jetbrains.realworld.config

import io.ktor.server.application.Application
import kotlinx.serialization.Serializable
import org.jetbrains.realworld.article.ArticleRepository
import org.jetbrains.realworld.comment.CommentRepository
import org.jetbrains.realworld.profile.ProfileRepository
import org.jetbrains.realworld.user.Argon2Hasher
import org.jetbrains.realworld.user.UserService

class Dependencies(
    val auth: JwtAuth,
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

@Serializable
data class Config(
    val server: ServerConfig,
    val jwt: JwtConfig,
    val database: DatabaseConfig,
)

fun Application.dependencies(config: Config): Dependencies {
    val database = setupDatabase(config.database)
    val userService = UserService(config.jwt, database, Argon2Hasher())
    val profileRepository = ProfileRepository(database)
    val articleRepository = ArticleRepository(database)
    val commentRepository = CommentRepository(database)
    return Dependencies(jwtAuth(config.jwt, userService), userService, profileRepository, commentRepository, articleRepository)
}
