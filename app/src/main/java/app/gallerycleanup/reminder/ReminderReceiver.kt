package app.gallerycleanup.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.gallerycleanup.R
import app.gallerycleanup.core.Texts
import app.gallerycleanup.data.AppPrefs
import app.gallerycleanup.media.MediaAccess
import app.gallerycleanup.media.MediaStoreSource
import app.gallerycleanup.media.mediaAccess
import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Shows the daily reminder, and sets the alarm again whenever Android may have dropped or shifted it. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.schedule(context)
        if (intent.action != ACTION_REMIND) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                remind(context)
            } catch (e: IOException) {
                // The gallery cannot be read right now. The files carry over to the next reminder.
                Log.w("Reminder", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun remind(context: Context) {
        if (mediaAccess(context) != MediaAccess.FULL) {
            val text = context.getString(R.string.no_access_text)
            ReminderNotification.show(context, context.getString(R.string.no_access_title), text)
            return
        }
        val progress = AppPrefs(context).progress
        val items = progress.pending(MediaStoreSource(context).addedSince(progress.queryFromSec))
        if (items.isEmpty()) return
        val text = Texts.reminder(items, ZonedDateTime.now())
        ReminderNotification.show(context, context.getString(R.string.reminder_title), text)
    }

    companion object {
        const val ACTION_REMIND = "app.gallerycleanup.REMIND"
    }
}
