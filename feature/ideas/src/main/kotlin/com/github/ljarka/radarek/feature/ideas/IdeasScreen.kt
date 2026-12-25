package com.github.ljarka.radarek.feature.ideas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.IdeaItem
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.Tag
import com.github.ljarka.radarek.core.ui.component.TagTone
import com.github.ljarka.radarek.core.ui.theme.Dimens

@Composable
fun IdeasScreen(onBack: () -> Unit, viewModel: IdeasViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    IdeasContent(state, onBack, viewModel::add, viewModel::remove)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdeasContent(
    state: IdeasUiState,
    onBack: () -> Unit,
    onAdd: (String) -> Unit,
    onRemove: (Idea) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ideas_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ideas_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(Dimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
        ) {
            item { NewIdea(onAdd) }
            if (!state.hasServer) {
                item {
                    Text(
                        stringResource(R.string.ideas_no_server),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.ideas, key = { it.idea.id }) { IdeaCard(it, onRemove) }
        }
    }
}

@Composable
private fun NewIdea(onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    SectionCard(stringResource(R.string.ideas_new)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(Idea.MAX_LENGTH) },
            placeholder = { Text(stringResource(R.string.ideas_placeholder)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                onAdd(text)
                text = ""
            },
            enabled = text.isNotBlank(),
        ) { Text(stringResource(R.string.ideas_add)) }
    }
}

@Composable
private fun IdeaCard(item: IdeaItem, onRemove: (Idea) -> Unit) {
    val idea = item.idea
    SectionCard(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(idea.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = {
                onRemove(idea)
            }) { Icon(Icons.Filled.Delete, stringResource(R.string.ideas_remove)) }
        }
        idea.reply?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Tag(
                stringResource(idea.status.label()),
                if (idea.status ==
                    IdeaStatus.DONE
                ) {
                    TagTone.GOOD
                } else {
                    TagTone.NEUTRAL
                },
            )
            if (!item.synced) Tag(stringResource(R.string.ideas_waiting), TagTone.WARNING)
        }
    }
}

private fun IdeaStatus.label(): Int = when (this) {
    IdeaStatus.NEW -> R.string.ideas_status_new
    IdeaStatus.PLANNED -> R.string.ideas_status_planned
    IdeaStatus.DONE -> R.string.ideas_status_done
    IdeaStatus.REJECTED -> R.string.ideas_status_rejected
}
