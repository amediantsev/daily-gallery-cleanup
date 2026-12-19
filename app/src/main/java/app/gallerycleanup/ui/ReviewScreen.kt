package app.gallerycleanup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gallerycleanup.R
import app.gallerycleanup.core.MediaItem
import app.gallerycleanup.core.Texts

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    state: ReviewState,
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onFinish: () -> Unit,
    onTrash: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = if (state.items.isEmpty()) {
                        stringResource(R.string.review_title_empty)
                    } else {
                        stringResource(R.string.review_title, Texts.files(state.items.size))
                    }
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                actions = {
                    IconButton(onClick = onTrash) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.trash))
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, stringResource(R.string.settings))
                    }
                },
            )
        },
        bottomBar = {
            if (state.items.isNotEmpty()) {
                val bytes = state.items.filter { it.uri in state.marked }.sumOf(MediaItem::sizeBytes)
                BottomButton(
                    Texts.finishButton(state.marked.size, state.items.size, bytes),
                    enabled = true,
                    onClick = onFinish,
                )
            }
        },
    ) { padding ->
        when {
            state.items.isNotEmpty() -> Column(Modifier.padding(padding)) {
                TextButton(onClick = onToggleAll, modifier = Modifier.align(Alignment.End)) {
                    val allMarked = state.marked.size == state.items.size
                    Text(stringResource(if (allMarked) R.string.clear_all else R.string.mark_all))
                }
                MediaGrid(state.items, state.marked, Icons.Filled.Delete, onToggle, onOpen, gridPadding)
            }
            state.loading -> Loading(Modifier.padding(padding))
            else -> {
                val done = state.lastDone?.let { Texts.done(it.count, it.bytes) }.orEmpty()
                Message(
                    icon = Icons.Filled.Check,
                    title = stringResource(R.string.clean),
                    text = done.ifEmpty { stringResource(R.string.nothing_new) },
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@Composable
fun BottomButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
        ) {
            Text(text, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** A screen with nothing to list. */
@Composable
fun Message(icon: ImageVector, title: String, text: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (text != null) Text(text, textAlign = TextAlign.Center)
    }
}
