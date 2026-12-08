package com.circlesearch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Opens ONLY the cropped image in Google Lens.
 *
 * Tries, in order:
 * 1. The Lens activity inside the Google app.
 * 2. The standalone Google Lens app.
 * 3. Fallback (by design): the system share sheet, where the user can
 *    pick Lens or any other app.
 *
 * The image is shared through FileProvider, so Lens gets read access to
 * this one cache file only.
 */
object LensLauncher {

    fun openLensOrShare(activity: Activity, imageFile: File) {
        val uri: Uri = FileProvider.getUriForFile(
            activity,
            activity.packageName + ".fileprovider",
            imageFile
        )

        if (tryLens(
                activity, uri,
                "com.google.android.googlequicksearchbox",
                "com.google.android.apps.search.lens.LensActivity"
            )
        ) return

        if (tryLens(activity, uri, "com.google.ar.lens", null)) return

        share(activity, uri)
    }

    private fun tryLens(activity: Activity, uri: Uri, pkg: String, cls: String?): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (cls != null) setClassName(pkg, cls) else setPackage(pkg)
        }
        return try {
            activity.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun share(activity: Activity, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(Intent.createChooser(intent, "Search image with..."))
    }
}
