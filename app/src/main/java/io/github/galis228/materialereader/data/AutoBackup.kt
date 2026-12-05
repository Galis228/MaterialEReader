package io.github.galis228.materialereader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A copy of the library made by itself: into a folder the person picked, every day or every week,
 * keeping the last few copies. Runs when the app starts, if the time has come.
 */
object AutoBackup {
    private const val PREFIX = "material-ereader-auto-"
    private fun p(ctx: Context) = ctx.getSharedPreferences("auto_backup", 0)

    var Context.backupFolder: String
        get() = p(this).getString("folder", "").orEmpty()
        set(v) { p(this).edit().putString("folder", v).apply() }
    /** Days between copies; 0 = off. */
    var Context.backupEvery: Int
        get() = p(this).getInt("every", 0)
        set(v) { p(this).edit().putInt("every", v).apply() }
    val Context.lastBackup: Long get() = p(this).getLong("last", 0L)
    var Context.backupKeep: Int
        get() = p(this).getInt("keep", 5)
        set(v) { p(this).edit().putInt("keep", v.coerceIn(1, 30)).apply() }

    fun setFolder(ctx: Context, tree: Uri) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        ctx.backupFolder = tree.toString()
        if (ctx.backupEvery == 0) ctx.backupEvery = 7
    }

    fun due(ctx: Context): Boolean =
        ctx.backupEvery > 0 && ctx.backupFolder.isNotEmpty() && System.currentTimeMillis() - ctx.lastBackup >= ctx.backupEvery * 86_400_000L - 3_600_000L

    /** Makes a copy now. Returns the number of books in it. */
    suspend fun run(ctx: Context): Int = withContext(Dispatchers.IO) {
        val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(ctx.backupFolder)) ?: error("Папка недоступна")
        val name = PREFIX + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm")) + ".zip"
        val file = tree.createFile("application/zip", name) ?: error("Не удалось создать файл в папке")
        val n = Backup.export(ctx, file.uri)
        p(ctx).edit().putLong("last", System.currentTimeMillis()).apply()
        // only the newest copies stay
        tree.listFiles().filter { it.name?.startsWith(PREFIX) == true }.sortedByDescending { it.name }.drop(ctx.backupKeep).forEach { it.delete() }
        n
    }

    /** At start: a copy if one is due. Never fails loudly — a missing folder just waits for the next time. */
    suspend fun runIfDue(ctx: Context) { if (due(ctx)) runCatching { run(ctx) } }
}
