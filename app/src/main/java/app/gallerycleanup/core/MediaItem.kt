package app.gallerycleanup.core

/** A photo or video in the gallery. [uri] identifies it; [addedSec] is when it appeared there. */
data class MediaItem(
    val uri: String,
    val addedSec: Long,
    val sizeBytes: Long,
    val isVideo: Boolean,
    val durationMs: Long?,
)
