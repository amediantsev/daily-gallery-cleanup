package app.gallerycleanup.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import app.gallerycleanup.R
import app.gallerycleanup.core.MediaItem
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One file on the whole screen; videos play with the usual controls. */
@Composable
fun ViewerScreen(item: MediaItem, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var failed by remember(item.uri) { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            when {
                failed -> Text(stringResource(R.string.cannot_open))
                item.isVideo -> Video(item.uri, onFailed = { failed = true })
                else -> Photo(item.uri, onFailed = { failed = true })
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        }
    }
}

@Composable
private fun Photo(uri: String, onFailed: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = decode(resolver, Uri.parse(uri))
        if (bitmap == null) onFailed()
    }
    val ready = bitmap
    if (ready == null) {
        CircularProgressIndicator()
    } else {
        Image(ready.asImageBitmap(), stringResource(R.string.photo), Modifier.fillMaxSize())
    }
}

private const val MAX_SIDE_PX = 2048

private suspend fun decode(resolver: ContentResolver, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_SIDE_PX) decoder.setTargetSampleSize((longest + MAX_SIDE_PX - 1) / MAX_SIDE_PX)
        }
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        null
    }
}

@Composable
private fun Video(uri: String, onFailed: () -> Unit) {
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                val controls = MediaController(context)
                controls.setAnchorView(this)
                setMediaController(controls)
                setOnPreparedListener { start() }
                setOnErrorListener { _, _, _ ->
                    onFailed()
                    true
                }
                setVideoURI(Uri.parse(uri))
            }
        },
        onRelease = {
            it.setMediaController(null)
            it.stopPlayback()
        },
    )
}
