package com.github.ljarka.radarek.feature.ideas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.IdeaItem
import com.github.ljarka.radarek.core.data.IdeaRepository
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.model.Idea
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class IdeasUiState(val ideas: List<IdeaItem> = emptyList(), val hasServer: Boolean = true)

@HiltViewModel
class IdeasViewModel @Inject constructor(private val ideas: IdeaRepository, settings: SettingsRepository) :
    ViewModel() {
    val uiState: StateFlow<IdeasUiState> = combine(ideas.ideas, settings.settings) { ideas, settings ->
        IdeasUiState(ideas, hasServer = settings.serverUrl.isNotBlank())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IdeasUiState())

    init {
        viewModelScope.launch { ideas.sync() }
    }

    fun add(text: String) {
        viewModelScope.launch {
            ideas.add(text)
            ideas.sync()
        }
    }

    fun remove(idea: Idea) {
        viewModelScope.launch {
            ideas.remove(idea)
            ideas.sync()
        }
    }
}
