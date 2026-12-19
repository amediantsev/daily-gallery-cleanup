package app.gallerycleanup.core

import java.time.ZonedDateTime

private const val DAY_SEC = 86_400L

/**
 * How far the owner has got through the gallery. A long download or recording can become visible
 * with an added-time earlier than the last finished review, so [pending] looks one day further back
 * than [reviewedUpToSec] and leaves out the files it remembers showing ([recentlyReviewed]: uri to
 * added-time).
 */
data class ReviewProgress(
    val firstStartSec: Long,
    val reviewedUpToSec: Long,
    val recentlyReviewed: Map<String, Long>,
) {
    /** Files added before this are never offered. */
    val queryFromSec: Long
        get() = maxOf(firstStartSec, reviewedUpToSec - DAY_SEC)

    /** The files still to review, newest first. */
    fun pending(items: List<MediaItem>): List<MediaItem> =
        items.filter { it.addedSec >= queryFromSec && it.uri !in recentlyReviewed }
            .sortedByDescending { it.addedSec }

    /** Progress after a review of [shown]. Times in the future (a wrong clock) count as [nowSec]. */
    fun finish(shown: List<MediaItem>, nowSec: Long): ReviewProgress {
        if (shown.isEmpty()) return this
        val newest = minOf(shown.maxOf { it.addedSec }, nowSec)
        val moved = copy(reviewedUpToSec = maxOf(reviewedUpToSec, newest))
        val remembered = recentlyReviewed + shown.associate { it.uri to it.addedSec }
        return moved.copy(recentlyReviewed = remembered.filterValues { it >= moved.queryFromSec })
    }

    /**
     * The same progress, but never ahead of [now]. A review done while the phone's clock ran ahead
     * would otherwise hide every new file until real time caught up.
     */
    fun heldTo(now: ZonedDateTime): ReviewProgress = copy(
        firstStartSec = minOf(firstStartSec, start(now).firstStartSec),
        reviewedUpToSec = minOf(reviewedUpToSec, now.toEpochSecond()),
    )

    companion object {
        /** First launch: only today's files count. */
        fun start(now: ZonedDateTime): ReviewProgress {
            val midnight = now.toLocalDate().atStartOfDay(now.zone).toEpochSecond()
            return ReviewProgress(midnight, midnight, emptyMap())
        }
    }
}
