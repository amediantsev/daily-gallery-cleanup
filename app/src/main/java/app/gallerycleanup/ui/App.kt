package app.gallerycleanup.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gallerycleanup.R
import app.gallerycleanup.core.MediaItem
import app.gallerycleanup.data.AppPrefs
import app.gallerycleanup.media.MediaAccess
import app.gallerycleanup.media.mediaAccess
import app.gallerycleanup.media.mediaPermissions
import app.gallerycleanup.reminder.ReminderNotification
import java.time.LocalTime

private enum class Screen { REVIEW, TRASH, SETTINGS }

@Composable
fun App(
    viewModel: CleanupViewModel,
    prefs: AppPrefs,
    reviewRequests: Int,
    onReminderTimeChange: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(mediaAccess(context)) }
    LifecycleResumeEffect(viewModel) {
        access = mediaAccess(context)
        if (access == MediaAccess.FULL) {
            viewModel.refresh()
            viewModel.refreshTrash()
        }
        ReminderNotification.dismiss(context)
        onPauseOrDispose {}
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (access == MediaAccess.FULL) {
            AskForNotifications(prefs)
            SystemRequests(viewModel)
            Screens(viewModel, prefs, reviewRequests, onReminderTimeChange)
        } else {
            AccessGate(access) {
                access = mediaAccess(context)
                viewModel.refresh()
                viewModel.refreshTrash()
            }
        }
    }
}

@Composable
private fun Screens(
    viewModel: CleanupViewModel,
    prefs: AppPrefs,
    reviewRequests: Int,
    onReminderTimeChange: (LocalTime) -> Unit,
) {
    var screen by rememberSaveable { mutableStateOf(Screen.REVIEW) }
    var opened by remember { mutableStateOf<MediaItem?>(null) }
    val review by viewModel.review.collectAsStateWithLifecycle()
    val trash by viewModel.trash.collectAsStateWithLifecycle()

    LaunchedEffect(reviewRequests) {
        if (reviewRequests > 0) {
            screen = Screen.REVIEW
            opened = null
        }
    }
    BackHandler(enabled = screen != Screen.REVIEW) { screen = Screen.REVIEW }

    when (screen) {
        Screen.REVIEW -> ReviewScreen(
            state = review,
            onToggle = viewModel::toggle,
            onToggleAll = viewModel::toggleAll,
            onOpen = { opened = it },
            onFinish = viewModel::finishReview,
            onTrash = { screen = Screen.TRASH },
            onSettings = { screen = Screen.SETTINGS },
        )
        Screen.TRASH -> TrashScreen(
            state = trash,
            onToggle = viewModel::toggleTrash,
            onOpen = { opened = it },
            onRestore = viewModel::restoreSelected,
            onBack = { screen = Screen.REVIEW },
        )
        Screen.SETTINGS -> SettingsScreen(
            reminderTime = prefs.reminderTime,
            onReminderTimeChange = onReminderTimeChange,
            onBack = { screen = Screen.REVIEW },
        )
    }
    // Drawn over the grid, so the grid keeps its scroll position.
    opened?.let { item -> ViewerScreen(item, onClose = { opened = null }) }
}

/** Passes each batch to Android, which moves the files after the owner confirms. */
@Composable
private fun SystemRequests(viewModel: CleanupViewModel) {
    val context = LocalContext.current
    val request by viewModel.request.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        viewModel.onRequestResult(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(request) {
        val current = request ?: return@LaunchedEffect
        if (!viewModel.claim(current)) return@LaunchedEffect
        try {
            val uris = current.uris.map(Uri::parse)
            val ask = MediaStore.createTrashRequest(context.contentResolver, uris, current.toTrash)
            launcher.launch(IntentSenderRequest.Builder(ask.intentSender).build())
        } catch (e: RuntimeException) {
            Toast.makeText(context, R.string.request_failed, Toast.LENGTH_LONG).show()
            viewModel.onRequestResult(false)
        }
    }
}

@Composable
private fun AskForNotifications(prefs: AppPrefs) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val granted = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.notificationsAsked) {
            prefs.notificationsAsked = true
            launcher.launch(permission)
        }
    }
}

@Composable
private fun AccessGate(access: MediaAccess, onAnswer: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivityResultRegistryOwner.current as? Activity
    // Android stops showing its question after a refusal or two; then only its settings help.
    var mustUseSettings by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        mustUseSettings = activity?.shouldShowRequestPermissionRationale(mediaPermissions.first()) != true
        onAnswer()
    }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.access_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        val reason = if (access == MediaAccess.PARTIAL) R.string.access_partial else R.string.access_none
        Text(stringResource(reason), textAlign = TextAlign.Center)
        Button(onClick = { if (mustUseSettings) context.openAppSettings() else launcher.launch(mediaPermissions) }) {
            Text(stringResource(if (mustUseSettings) R.string.open_settings else R.string.give_access))
        }
    }
}

fun Context.openAppSettings() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
)
