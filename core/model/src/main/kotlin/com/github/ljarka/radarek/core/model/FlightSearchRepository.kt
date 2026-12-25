package com.github.ljarka.radarek.core.model

import kotlinx.coroutines.flow.Flow

data class SearchOutcome(val offers: List<FlightOffer>, val runs: List<SourceRun>)

/**
 * Where prices come from, as the UI sees it: the phone itself or the self-hosted server.
 * Implemented in `:core:data`; screens never know which one answers.
 */
interface FlightSearchRepository {
    /** Searches all enabled sources and records every price in the history. */
    suspend fun search(query: SearchQuery): SearchOutcome

    fun sources(): Flow<List<SourceInfo>>
}

enum class DataMode { ON_DEVICE, SELF_HOSTED }
