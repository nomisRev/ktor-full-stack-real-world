package org.jetbrains

import org.jetbrains.realworld.article.Article
import org.jetbrains.realworld.article.ArticleWithoutBody
import org.jetbrains.realworld.profile.Profile
import org.jetbrains.realworld.user.User
import kotlin.time.Instant

val testInstant: Instant = Instant.parse("2026-01-01T00:00:00Z")

val testProfile = Profile(username = "jake", bio = "I work at statefarm")

fun testUser(token: String? = "jwt.token.here") = User(
    email = "jake@jake.jake",
    username = "jake",
    token = token,
)

fun testArticle(slug: String = "how-to-train-your-dragon") = Article(
    slug = slug,
    title = "How to train your dragon",
    description = "Ever wonder how?",
    body = "It takes a Jacobian",
    tagList = listOf("dragons", "training"),
    createdAt = testInstant,
    updatedAt = testInstant,
    author = testProfile,
)

fun testArticleWithoutBody(slug: String = "how-to-train-your-dragon") = ArticleWithoutBody(
    slug = slug,
    title = "How to train your dragon",
    description = "Ever wonder how?",
    tagList = listOf("dragons", "training"),
    createdAt = testInstant,
    updatedAt = testInstant,
    favorited = false,
    favoritesCount = 0,
    author = testProfile,
)
