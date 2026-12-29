package nl.joyora.launcher.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import nl.joyora.launcher.core.GameZip
import nl.joyora.launcher.core.MetaParser
import java.io.File
import java.io.IOException

object Importer {
    private fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.let { name -> return name }
        }
        return uri.lastPathSegment ?: "game"
    }

    /**
     * Kopieert een HTML-bestand of ZIP naar de eigen opslag. Blokkerend.
     * Geeft een Game terug die nog aan de bibliotheek moet worden toegevoegd.
     */
    fun import(context: Context, uri: Uri): Game {
        val name = displayName(context, uri)
        val id = Library.newId()
        val content = Library.contentDir(id).apply { mkdirs() }
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Kan het bestand niet openen")
            input.buffered().use { stream ->
                stream.mark(4)
                val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
                stream.reset()
                if (isZip) {
                    GameZip.extract(stream, content)
                } else {
                    val lower = name.lowercase()
                    if (!lower.endsWith(".html") && !lower.endsWith(".htm"))
                        throw IOException("Kies een .html-bestand of een .zip met een webgame")
                    File(content, "index.html").outputStream().use { stream.copyTo(it) }
                }
            }
            if (content.walkTopDown().any { it.name.endsWith(".br") && !File(it.path.removeSuffix(".br")).exists() })
                throw IOException("Deze game gebruikt Brotli-compressie (.br). Exporteer met gzip of zonder compressie.")
            val entry = GameZip.findEntry(content) ?: throw IOException("Geen HTML-startbestand gevonden in de zip")
            val entryFile = File(content, entry)
            val html = entryFile.inputStream().use { i ->
                val buf = ByteArray(minOf(entryFile.length(), 1_500_000L).toInt())
                var off = 0
                while (off < buf.size) {
                    val n = i.read(buf, off, buf.size - off)
                    if (n < 0) break
                    off += n
                }
                String(buf, 0, off)
            }
            val base = "https://x.joyora.invalid/$entry"
            val meta = MetaParser.parse(html, base)
            val fileTitle = name.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
            val game = Game(id, meta.title.ifBlank { fileTitle.ifBlank { "Mijn game" } }, true, entry,
                meta.description, "Geüpload")
            game.hasCover = copyFirst(content, meta.images, Library.cover(game))
            game.hasIcon = copyFirst(content, meta.icons, Library.icon(game))
            return game
        } catch (e: Throwable) {
            Library.dir(id).deleteRecursively()
            throw e
        }
    }

    private fun copyFirst(content: File, urls: List<String>, dest: File): Boolean {
        val root = content.canonicalPath + File.separator
        for (url in urls) {
            val path = Uri.parse(url).takeIf { it.host == "x.joyora.invalid" }?.path ?: continue
            val file = File(content, path.trimStart('/'))
            if (file.isFile && file.length() < 8_000_000 && file.canonicalPath.startsWith(root)) {
                file.copyTo(dest, overwrite = true)
                return true
            }
        }
        return false
    }
}
