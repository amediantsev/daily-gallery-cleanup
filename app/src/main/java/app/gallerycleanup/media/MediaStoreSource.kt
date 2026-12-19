package app.gallerycleanup.media

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import app.gallerycleanup.core.MediaItem
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreSource(context: Context) : MediaSource {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun addedSince(sec: Long): List<MediaItem> =
        query("$IS_MEDIA AND ${FileColumns.DATE_ADDED} >= ?", arrayOf(sec.toString()), MediaStore.MATCH_EXCLUDE)

    override suspend fun trashed(): List<MediaItem> =
        query(IS_MEDIA, emptyArray(), MediaStore.MATCH_ONLY)

    private suspend fun query(selection: String, args: Array<String>, trashed: Int): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val query = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${FileColumns.DATE_ADDED} DESC")
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, trashed)
            }
            val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
            val found = try {
                resolver.query(files, COLUMNS, query, null)
            } catch (e: RuntimeException) {
                throw IOException("Cannot read the gallery", e)
            }
            // Null while Android restarts its media service. An empty list would look like a clean gallery.
            if (found == null) throw IOException("Cannot read the gallery")
            val items = mutableListOf<MediaItem>()
            found.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    // Ids repeat between the phone's storage and an SD card, so the address needs the volume.
                    val volume = cursor.getString(1)
                    val isVideo = cursor.getInt(2) == FileColumns.MEDIA_TYPE_VIDEO
                    val uri = if (isVideo) {
                        MediaStore.Video.Media.getContentUri(volume, id)
                    } else {
                        MediaStore.Images.Media.getContentUri(volume, id)
                    }
                    items += MediaItem(
                        uri = uri.toString(),
                        addedSec = cursor.getLong(3),
                        sizeBytes = cursor.getLong(4),
                        isVideo = isVideo,
                        durationMs = if (cursor.isNull(5)) null else cursor.getLong(5),
                    )
                }
            }
            items
        }

    private companion object {
        val COLUMNS = arrayOf(
            FileColumns._ID,
            FileColumns.VOLUME_NAME,
            FileColumns.MEDIA_TYPE,
            FileColumns.DATE_ADDED,
            FileColumns.SIZE,
            FileColumns.DURATION,
        )
        const val IS_MEDIA = "${FileColumns.MEDIA_TYPE} IN " +
            "(${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
    }
}
