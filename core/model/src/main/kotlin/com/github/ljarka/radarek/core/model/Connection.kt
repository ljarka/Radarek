package com.github.ljarka.radarek.core.model

/** Where the way from the phone to the prices breaks. No flights is not among them: that is a real answer. */
enum class ConnectionProblem {
    NO_INTERNET,

    /** The internet works, but nothing answers at the server's address. */
    SERVER_SILENT,
    SERVER_REFUSES_KEY,

    /** The server answered with an error of its own. */
    SERVER_FAILED,

    /** Everything up to the airlines works, but no source gave prices. */
    SOURCES_SILENT,
}

/** [detail] is a sentence for the user about this very failure; [throughServer] says whose way it is. */
data class BrokenConnection(
    val problem: ConnectionProblem,
    val detail: String? = null,
    val throughServer: Boolean = true,
)
