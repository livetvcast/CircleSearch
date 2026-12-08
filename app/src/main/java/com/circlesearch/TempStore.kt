package com.circlesearch

import android.content.Context
import java.io.File

/**
 * Temporary screenshot storage.
 *
 * Privacy rules enforced here:
 * - Files live ONLY in the app's private cache folder (cacheDir/captures),
 *   never in the gallery or shared storage.
 * - cleanup() deletes everything in that folder; it is called on every
 *   app start and before every new capture.
 * - Individual files are deleted right after use.
 */
object TempStore {

    private const val DIR_NAME = "captures"

    fun dir(context: Context): File {
        val dir = File(context.cacheDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun newFile(context: Context, prefix: String): File {
        return File(dir(context), prefix + "-" + System.currentTimeMillis() + ".png")
    }

    fun cleanup(context: Context) {
        try {
            dir(context).listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {
            // Best effort only; nothing here is critical.
        }
    }

    fun delete(file: File?) {
        try {
            file?.delete()
        } catch (_: Exception) {
        }
    }
}
