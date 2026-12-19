package app.gallerycleanup.core

import java.time.LocalTime
import java.time.ZonedDateTime

/** The next moment after [now] when the clock shows [time]. */
fun nextReminder(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}
