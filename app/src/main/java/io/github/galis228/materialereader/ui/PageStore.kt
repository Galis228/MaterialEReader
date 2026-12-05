package io.github.galis228.materialereader.ui

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Pages of a book laid out once are kept on disk, so a big book opens at once the next time — also after the app
 * was closed. The key holds everything the layout depends on: the book, the page size, the font and its settings.
 */
object PageStore {
    private const val VERSION = 1
    private const val KEEP = 24

    private fun dir(ctx: Context) = File(ctx.cacheDir, "pages").apply { mkdirs() }
    private fun file(ctx: Context, key: String) = File(dir(ctx), Integer.toHexString(key.hashCode()) + "-" + key.length + ".pg")

    fun load(ctx: Context, key: String): List<Page>? = runCatching {
        val f = file(ctx, key)
        if (!f.exists()) return null
        DataInputStream(f.inputStream().buffered()).use { inp ->
            if (inp.readInt() != VERSION || inp.readUTF() != key) return null
            val n = inp.readInt()
            List(n) {
                val k = inp.readInt()
                Page(List(k) { Slice(inp.readInt(), inp.readInt(), inp.readInt()) })
            }.also { f.setLastModified(System.currentTimeMillis()) }
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() && it.all { p -> p.slices.isNotEmpty() } }

    fun save(ctx: Context, key: String, pages: List<Page>) {
        runCatching {
            val f = file(ctx, key)
            val tmp = File(f.path + ".tmp")
            DataOutputStream(tmp.outputStream().buffered()).use { out ->
                out.writeInt(VERSION); out.writeUTF(key); out.writeInt(pages.size)
                for (p in pages) {
                    out.writeInt(p.slices.size)
                    for (s in p.slices) { out.writeInt(s.block); out.writeInt(s.start); out.writeInt(s.end) }
                }
            }
            tmp.renameTo(f)
            // only the most recent layouts are kept
            dir(ctx).listFiles { x -> x.name.endsWith(".pg") }?.sortedByDescending { it.lastModified() }?.drop(KEEP)?.forEach { it.delete() }
        }
    }

    /** After a book is removed or changed: its saved layouts go. */
    fun forget(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }
}
