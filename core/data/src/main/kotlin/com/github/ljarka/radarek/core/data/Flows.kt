package com.github.ljarka.radarek.core.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T, R> Flow<T>.flatMapLatestDistinct(transform: suspend (T) -> Flow<R>): Flow<R> =
    distinctUntilChanged().flatMapLatest(transform)
