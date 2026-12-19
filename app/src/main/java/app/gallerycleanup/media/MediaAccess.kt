package app.gallerycleanup.media

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** [PARTIAL] is Android 14's "selected photos": the app would silently miss every other file. */
enum class MediaAccess { FULL, PARTIAL, NONE }

val mediaPermissions: Array<String> = when {
    Build.VERSION.SDK_INT >= 34 ->
        arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
    else -> arrayOf(READ_EXTERNAL_STORAGE)
}

fun mediaAccess(context: Context): MediaAccess {
    fun granted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    val full = if (Build.VERSION.SDK_INT >= 33) {
        granted(READ_MEDIA_IMAGES) && granted(READ_MEDIA_VIDEO)
    } else {
        granted(READ_EXTERNAL_STORAGE)
    }
    return when {
        full -> MediaAccess.FULL
        mediaPermissions.any(::granted) -> MediaAccess.PARTIAL
        else -> MediaAccess.NONE
    }
}
