package io.github.galis228.materialereader.data

import android.content.Context
import java.io.File

/** Leftovers in the cache that nothing reads again: they are removed at start, in the background. */
object Cleanup {
    fun run(ctx: Context) = runCatching {
        val now = System.currentTimeMillis()
        // the update APK (~85 MB) once that version (or a newer one) is installed
        File(ctx.cacheDir, "updates").listFiles()?.forEach { f ->
            val v = f.name.removePrefix("MaterialEReader-").removeSuffix(".apk")
            if (!Updater.isNewer(v, Updater.currentVersion) || now - f.lastModified() > 7 * 86_400_000L) f.delete()
        }
        // a backup made for sharing, and the unpacked copy of a restore, after an hour
        for (name in listOf("backup", "restore")) File(ctx.cacheDir, name).takeIf { it.exists() && now - it.lastModified() > 3_600_000L }?.deleteRecursively()
        // half-written files from an import that was cut off
        File(ctx.filesDir, "books").listFiles { f -> f.name.startsWith(".import-") && now - f.lastModified() > 3_600_000L }?.forEach { it.delete() }
        // copies of a damaged library index older than a month
        ctx.filesDir.listFiles { f -> f.name.startsWith("library.broken-") && now - f.lastModified() > 30 * 86_400_000L }?.forEach { it.delete() }
    }
}
