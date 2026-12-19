package app.gallerycleanup.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.gallerycleanup.R
import app.gallerycleanup.core.MediaItem

val gridPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp)

@Composable
fun TrashScreen(
    state: TrashState,
    onToggle: (String) -> Unit,
    onOpen: (MediaItem) -> Unit,
    onRestore: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = { BackTopBar(stringResource(R.string.trash), onBack) },
        bottomBar = {
            if (state.items.isNotEmpty()) {
                val count = state.selected.size
                val text =
                    if (count == 0) stringResource(R.string.restore) else stringResource(R.string.restore_count, count)
                BottomButton(text, enabled = count > 0, onClick = onRestore)
            }
        },
    ) { padding ->
        val inside = Modifier.padding(padding)
        when {
            state.items.isNotEmpty() ->
                MediaGrid(state.items, state.selected, Icons.Filled.Check, onToggle, onOpen, gridPadding, inside)
            state.loading -> Loading(inside)
            else -> Message(Icons.Filled.Delete, stringResource(R.string.trash_empty), null, inside)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        },
    )
}
