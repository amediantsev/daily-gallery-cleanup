package app.gallerycleanup.data

import android.content.Context
import app.gallerycleanup.core.ReviewProgress
import java.time.LocalTime
import java.time.ZonedDateTime

interface ProgressStore {
    var progress: ReviewProgress
}

/** Everything the app remembers: how far the review got and the reminder time. */
class AppPrefs(context: Context) : ProgressStore {
    private val prefs = context.applicationContext.getSharedPreferences("cleanup", Context.MODE_PRIVATE)

    override var progress: ReviewProgress
        get() {
            // Saved on first use: the first launch fixes where "new" begins, later days must not move it.
            val now = ZonedDateTime.now()
            if (!prefs.contains(FIRST_START)) progress = ReviewProgress.start(now)
            val recent = prefs.getStringSet(RECENT, emptySet()).orEmpty().associate { line ->
                line.substringAfter(' ') to line.substringBefore(' ').toLong()
            }
            // Not saved back: a clock that is behind for a moment must not lose the real progress.
            return ReviewProgress(prefs.getLong(FIRST_START, 0), prefs.getLong(REVIEWED_UP_TO, 0), recent)
                .heldTo(now)
        }
        set(value) = prefs.edit()
            .putLong(FIRST_START, value.firstStartSec)
            .putLong(REVIEWED_UP_TO, value.reviewedUpToSec)
            .putStringSet(RECENT, value.recentlyReviewed.mapTo(mutableSetOf()) { (uri, sec) -> "$sec $uri" })
            .apply()

    var reminderTime: LocalTime
        get() = LocalTime.ofSecondOfDay(prefs.getInt(REMINDER_TIME, DEFAULT_REMINDER.toSecondOfDay()).toLong())
        set(value) = prefs.edit().putInt(REMINDER_TIME, value.toSecondOfDay()).apply()

    /** Whether the app has already asked to send notifications; it asks by itself only once. */
    var notificationsAsked: Boolean
        get() = prefs.getBoolean(NOTIFICATIONS_ASKED, false)
        set(value) = prefs.edit().putBoolean(NOTIFICATIONS_ASKED, value).apply()

    private companion object {
        const val FIRST_START = "first_start_sec"
        const val REVIEWED_UP_TO = "reviewed_up_to_sec"
        const val RECENT = "recently_reviewed"
        const val REMINDER_TIME = "reminder_time"
        const val NOTIFICATIONS_ASKED = "notifications_asked"
        val DEFAULT_REMINDER: LocalTime = LocalTime.of(21, 0)
    }
}
