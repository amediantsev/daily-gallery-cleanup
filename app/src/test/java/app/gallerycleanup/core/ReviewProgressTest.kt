package app.gallerycleanup.core

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewProgressTest {
    private val kyiv = ZoneId.of("Europe/Kyiv")
    private val start = ReviewProgress.start(ZonedDateTime.of(2026, 12, 19, 14, 0, 0, 0, kyiv))
    private val s = ZonedDateTime.of(2026, 12, 19, 0, 0, 0, 0, kyiv).toEpochSecond()
    private val now = s + 50_000
    private val day = 86_400L

    private fun item(addedSec: Long, uri: String = "uri:$addedSec") =
        MediaItem(uri, addedSec, sizeBytes = 1, isVideo = false, durationMs = null)

    @Test
    fun firstReviewOffersTodayOnly() {
        val midnight = item(s)
        val later = item(s + 5)
        assertEquals(listOf(later, midnight), start.pending(listOf(item(s - 1), midnight, later)))
    }

    @Test
    fun finishedFilesAreNotOfferedAgain() {
        val shown = listOf(item(s + 10), item(s + 20))
        assertEquals(emptyList<MediaItem>(), start.finish(shown, now).pending(shown))
    }

    @Test
    fun fileArrivingDuringReviewIsOfferedNext() {
        val a = item(s + 10)
        val c = item(s + 30)
        assertEquals(listOf(c), start.finish(listOf(a), now).pending(listOf(a, c)))
    }

    @Test
    fun twoFilesInTheSameSecond() {
        val a = item(s + 10, "a")
        val b = item(s + 10, "b")
        assertEquals(listOf(b), start.finish(listOf(a), now).pending(listOf(a, b)))
    }

    @Test
    fun lateFileWithEarlierTimeIsOffered() {
        val late = item(s + 10)
        val progress = start.finish(listOf(item(s + 1000)), now)
        assertEquals(listOf(late), progress.pending(listOf(late)))
    }

    @Test
    fun lookBackIsOneDayAndNeverBeforeFirstStart() {
        val sameDay = start.finish(listOf(item(s + 1000)), now)
        assertEquals(s, sameDay.queryFromSec)
        val later = sameDay.finish(listOf(item(s + 3 * day)), s + 3 * day + 100)
        assertEquals(s + 2 * day, later.queryFromSec)
    }

    @Test
    fun forgetsFilesOutsideTheWindow() {
        val old = item(s + 1000)
        val recent = item(s + 3 * day)
        val progress = start.finish(listOf(old), now).finish(listOf(recent), s + 3 * day + 100)
        assertEquals(mapOf(recent.uri to recent.addedSec), progress.recentlyReviewed)
        assertEquals(emptyList<MediaItem>(), progress.pending(listOf(old, recent)))
    }

    @Test
    fun skippedDaysCarryOver() {
        val days = listOf(item(s + 10), item(s + day + 10), item(s + 2 * day + 10))
        assertEquals(days.reversed(), start.pending(days))
    }

    @Test
    fun futureTimestampDoesNotHideLaterFiles() {
        val future = item(now + 1_000_000)
        val next = item(now + 60)
        val progress = start.finish(listOf(future), now)
        assertEquals(now, progress.reviewedUpToSec)
        assertEquals(listOf(next), progress.pending(listOf(future, next)))
    }

    @Test
    fun finishingNothingChangesNothing() {
        assertEquals(start, start.finish(emptyList(), now))
    }

    @Test
    fun reviewDoneWithAClockAheadDoesNotHideLaterFiles() {
        val aheadSec = s + 10 * day
        val progress = ReviewProgress(aheadSec, aheadSec + 500, emptyMap())
        val noon = ZonedDateTime.of(2026, 12, 19, 12, 0, 0, 0, kyiv)
        val today = item(noon.toEpochSecond() - 60)
        assertEquals(listOf(today), progress.heldTo(noon).pending(listOf(today)))
    }

    @Test
    fun correctClockLeavesProgressAlone() {
        val progress = start.finish(listOf(item(s + 10)), now)
        assertEquals(progress, progress.heldTo(ZonedDateTime.of(2026, 12, 25, 9, 0, 0, 0, kyiv)))
    }
}
