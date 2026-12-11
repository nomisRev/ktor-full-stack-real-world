package org.jetbrains.realworld.comment

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.authenticateWithOptional
import io.ktor.server.auth.principal
import io.ktor.server.auth.principalOrNull
import io.ktor.server.http.content.resource
import io.ktor.server.request.receive
import io.ktor.server.resources.delete
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.realworld.config.JwtAuth
import org.jetbrains.realworld.error.GenericErrorModel

fun Route.commentRoutes(commentRepository: CommentRepository, auth: JwtAuth) {
    authenticateWithOptional(auth) {
        get<CommentsResource> { resource ->
            val principal = call.principalOrNull

            val comments = commentRepository.getComments(resource.slug, principal?.userId)

            if (comments != null) call.respond(HttpStatusCode.OK, MultipleCommentsResponse(comments))
            else call.respond(HttpStatusCode.NotFound, GenericErrorModel("article not found"))
        }
    }

    authenticateWith(auth) {
        post<CommentsResource> { resource ->
            val principal = call.principal
            val request = call.receive<NewCommentRequest>()

            val comment = commentRepository.createComment(resource.slug, principal.userId, request.comment)

            if (comment != null) call.respond(HttpStatusCode.OK, SingleCommentResponse(comment))
            else call.respond(HttpStatusCode.NotFound, GenericErrorModel("article not found"))
        }

        delete<CommentsResource.ById> { byId ->
            val principal = call.principal

            val success = commentRepository.deleteComment(byId.id, principal.userId)

            if (success) call.respond(HttpStatusCode.OK)
            else call.respond(HttpStatusCode.NotFound, GenericErrorModel("comment not found or not owned by user"))
        }
    }
}