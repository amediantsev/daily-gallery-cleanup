package app.gallerycleanup.ui

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.gallerycleanup.BuildConfig
import app.gallerycleanup.R
import java.time.LocalTime

@Composable
fun SettingsScreen(reminderTime: LocalTime, onReminderTimeChange: (LocalTime) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var time by remember { mutableStateOf(reminderTime) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var notificationsOn by remember { mutableStateOf(true) }
    var noConfirm by remember { mutableStateOf(false) }
    // Both are changed on Android's own screens, so read them again on every return.
    LifecycleResumeEffect(Unit) {
        notificationsOn = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        noConfirm = Build.VERSION.SDK_INT >= 31 && MediaStore.canManageMedia(context)
        onPauseOrDispose {}
    }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.settings), onBack) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            if (!notificationsOn) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.notifications_off)) },
                    supportingContent = { Text(stringResource(R.string.notifications_off_hint)) },
                    leadingContent = {
                        Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error)
                    },
                    modifier = Modifier.clickable {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    },
                )
            }
            Row(stringResource(R.string.reminder_time), time.toString()) { pickingTime = true }
            if (Build.VERSION.SDK_INT >= 31) {
                val hint = if (noConfirm) R.string.no_confirm_on else R.string.no_confirm_off
                Row(stringResource(R.string.no_confirm), stringResource(hint)) {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_MANAGE_MEDIA,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                }
            }
            Row(stringResource(R.string.on_time), stringResource(R.string.on_time_hint)) {
                context.openAppSettings()
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.version)) },
                supportingContent = { Text(BuildConfig.VERSION_NAME) },
            )
        }
    }
    if (pickingTime) {
        TimeDialog(
            initial = time,
            onSave = {
                time = it
                pickingTime = false
                onReminderTimeChange(it)
            },
            onDismiss = { pickingTime = false },
        )
    }
}

@Composable
private fun Row(title: String, text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(text) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onSave: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_time)) },
        text = { TimePicker(state) },
        confirmButton = {
            TextButton(onClick = { onSave(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
