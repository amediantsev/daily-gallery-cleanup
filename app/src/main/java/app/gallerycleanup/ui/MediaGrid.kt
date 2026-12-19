package app.gallerycleanup.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.gallerycleanup.R
import app.gallerycleanup.core.MediaItem
import app.gallerycleanup.core.Texts
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/** Grouped by day, three columns on an upright phone. Tap marks a file, long press opens it. */
@Composable
fun MediaGrid(
    items: List<MediaItem>,
    marked: Set<String>,
    markIcon: ImageVector,
    onToggle: (String) -> Unit,
    onOpen: (MediaItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val days = remember(items) {
        items.groupBy { Instant.ofEpochSecond(it.addedSec).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    val today = remember(items) { LocalDate.now() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        days.forEach { (day, files) ->
            item(key = day.toString(), span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    Texts.dayHeader(day, today),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            items(files, key = MediaItem::uri) { file ->
                Tile(file, file.uri in marked, markIcon, { onToggle(file.uri) }, { onOpen(file) })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    item: MediaItem,
    marked: Boolean,
    markIcon: ImageVector,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    val length = Texts.duration(item.durationMs)
    val description =
        if (item.isVideo) stringResource(R.string.video, length).trim() else stringResource(R.string.photo)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                role = Role.Checkbox,
                onLongClickLabel = stringResource(R.string.open_file),
                onLongClick = onOpen,
                onClick = onToggle,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                toggleableState = ToggleableState(marked)
            },
        contentAlignment = Alignment.Center,
    ) {
        Thumbnail(item)
        if (item.isVideo) VideoLabel(length, Modifier.align(Alignment.BottomEnd))
        if (marked) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
            Icon(
                markIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.error, CircleShape)
                    .padding(8.dp)
                    .size(24.dp),
            )
        }
    }
}

@Composable
private fun VideoLabel(length: String, modifier: Modifier) {
    Row(
        modifier
            .padding(4.dp)
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        if (length.isNotEmpty()) {
            Text(length, color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private sealed interface Loaded {
    data object Waiting : Loaded
    data object Failed : Loaded
    data class Ready(val bitmap: Bitmap) : Loaded
}

@Composable
private fun Thumbnail(item: MediaItem) {
    val resolver = LocalContext.current.contentResolver
    val loaded by produceState(initialValue = cached(item.uri), item.uri) {
        if (value is Loaded.Ready) return@produceState
        value = withContext(thumbnailLoaders) {
            try {
                val bitmap = resolver.loadThumbnail(Uri.parse(item.uri), Size(THUMBNAIL_PX, THUMBNAIL_PX), null)
                thumbnails.put(item.uri, bitmap)
                Loaded.Ready(bitmap)
            } catch (e: IOException) {
                Loaded.Failed // a damaged file, or one deleted a moment ago
            } catch (e: RuntimeException) {
                Loaded.Failed
            }
        }
    }
    when (val state = loaded) {
        Loaded.Waiting -> Unit
        Loaded.Failed -> Icon(
            if (item.isVideo) Icons.Filled.PlayArrow else Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(32.dp),
        )
        is Loaded.Ready -> Image(
            state.bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private const val THUMBNAIL_PX = 360

@OptIn(ExperimentalCoroutinesApi::class)
private val thumbnailLoaders = Dispatchers.IO.limitedParallelism(4)

private val thumbnails = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

private fun cached(uri: String): Loaded = thumbnails.get(uri)?.let(Loaded::Ready) ?: Loaded.Waiting
