package app.gallerycleanup.media

import app.gallerycleanup.core.MediaItem

/** The phone's photos and videos. Both calls throw [java.io.IOException] when the gallery cannot be read. */
interface MediaSource {
    /** Files added at or after [sec], without trashed and still-being-written ones. */
    suspend fun addedSince(sec: Long): List<MediaItem>

    /** Files in the system trash, newest first. */
    suspend fun trashed(): List<MediaItem>
}
