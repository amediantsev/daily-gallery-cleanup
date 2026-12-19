package app.gallerycleanup.core

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderClockTest {
    private fun next(now: String, time: String) =
        nextReminder(LocalDateTime.parse(now).atZone(ZoneId.of("Europe/Kyiv")), LocalTime.parse(time))
            .toLocalDateTime().toString()

    @Test
    fun laterToday() = assertEquals("2026-12-19T21:00", next("2026-12-19T20:00", "21:00"))

    @Test
    fun exactlyNowMeansTomorrow() = assertEquals("2026-12-20T21:00", next("2026-12-19T21:00", "21:00"))

    @Test
    fun alreadyPassedMeansTomorrow() = assertEquals("2026-12-20T21:00", next("2026-12-19T22:00", "21:00"))

    @Test
    fun crossesTheYear() = assertEquals("2027-01-01T21:00", next("2026-12-31T22:00", "21:00"))

    @Test
    fun timeSkippedByClockChangeMovesForward() =
        assertEquals("2027-03-28T04:30", next("2027-03-27T22:00", "03:30"))
}
