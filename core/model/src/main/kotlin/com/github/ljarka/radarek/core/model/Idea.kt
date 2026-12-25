package com.github.ljarka.radarek.core.model

import java.time.Instant
import kotlinx.serialization.Serializable

enum class IdeaStatus { NEW, PLANNED, DONE, REJECTED }

/** An idea for the app, written in the app. The text belongs to the phone; [status] and [reply] come from the server. */
@Serializable
data class Idea(
    val id: String,
    val text: String,
    val status: IdeaStatus = IdeaStatus.NEW,
    val reply: String? = null,
    @Serializable(InstantSerializer::class) val createdAt: Instant,
    /** Kept until the server knows, so a removed idea does not come back. */
    val deleted: Boolean = false,
) {
    companion object {
        /** The server refuses longer texts. */
        const val MAX_LENGTH = 4_000
    }
}
