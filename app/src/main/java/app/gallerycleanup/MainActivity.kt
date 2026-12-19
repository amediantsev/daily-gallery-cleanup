package app.gallerycleanup

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import app.gallerycleanup.data.AppPrefs
import app.gallerycleanup.media.MediaStoreSource
import app.gallerycleanup.reminder.ReminderScheduler
import app.gallerycleanup.ui.App
import app.gallerycleanup.ui.CleanupTheme
import app.gallerycleanup.ui.CleanupViewModel

class MainActivity : ComponentActivity() {
    /** Grows with each tapped reminder, so an app left open on another screen goes back to the review. */
    private var reviewRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = AppPrefs(this)
        val source = MediaStoreSource(this)
        ReminderScheduler.schedule(this)
        setContent {
            CleanupTheme {
                App(
                    viewModel = viewModel {
                        CleanupViewModel(source, prefs, nowSec = { System.currentTimeMillis() / 1000 })
                    },
                    prefs = prefs,
                    reviewRequests = reviewRequests,
                    onReminderTimeChange = {
                        prefs.reminderTime = it
                        ReminderScheduler.schedule(this)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_REVIEW) reviewRequests++
    }

    companion object {
        const val ACTION_REVIEW = "app.gallerycleanup.REVIEW"
    }
}
