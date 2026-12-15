package org.jetbrains.realworld

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.auth.install
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.getAs
import io.ktor.server.engine.embeddedServer
import io.ktor.server.metrics.micrometer.MicrometerMetrics
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.defaultheaders.*
import io.ktor.server.resources.*
import io.ktor.server.routing.*
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import org.jetbrains.realworld.user.sessionRoutes
import org.jetbrains.realworld.user.userRoutes
import org.jetbrains.realworld.profile.profileRoutes
import org.jetbrains.realworld.article.articleRoutes
import org.jetbrains.realworld.comment.commentRoutes
import org.jetbrains.realworld.config.Config
import org.jetbrains.realworld.config.dependencies
import org.jetbrains.realworld.config.configureCors
import org.jetbrains.realworld.config.configureValidation

fun main() {
    val config = ApplicationConfig("application.yaml").getAs<Config>()
    embeddedServer(Netty, host = config.server.host, port = config.server.port) {
        module(config)
    }.start(wait = true)
}

fun Application.module(config: Config) {
    val deps = dependencies(config)

    install(CallLogging)
    install(ContentNegotiation) { json() }
    install(DefaultHeaders) { header(HttpHeaders.Server, "RealWorld Conduit API") }
    install(Resources)
    installMetrics()
    configureValidation()
    configureCors(config.web)
    install(deps.auth.session)

    routing {
        userRoutes(deps.users, deps.auth)
        sessionRoutes(deps.users, deps.auth, config.jwt.expiration)
        profileRoutes(deps.profiles, deps.auth)
        articleRoutes(deps.articles, deps.auth)
        commentRoutes(deps.comments, deps.auth)
    }
}

private fun Application.installMetrics() {
    val prometheus = PrometheusMeterRegistry(PrometheusConfig.DEFAULT)
    install(MicrometerMetrics) {
        registry = prometheus
    }
    monitor.subscribe(ApplicationStopped) { prometheus.close() }
}
