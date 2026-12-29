package nl.joyora.launcher.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

object GameZip {
    private const val MAX_BYTES = 600L * 1024 * 1024
    private const val MAX_FILES = 8000

    /** Pakt een zip veilig uit: paden buiten [dest] en te grote archieven worden geweigerd. */
    fun extract(input: InputStream, dest: File) {
        val root = dest.canonicalPath + File.separator
        var total = 0L
        var count = 0
        val buf = ByteArray(64 * 1024)
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.replace('\\', '/')
                if (name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) continue
                val out = File(dest, name)
                if (!(out.canonicalPath + File.separator).startsWith(root)) throw IOException("Onveilig pad in zip: $name")
                if (e.isDirectory) { out.mkdirs(); continue }
                if (++count > MAX_FILES) throw IOException("Zip bevat te veel bestanden")
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw IOException("Game is groter dan 600 MB")
                        o.write(buf, 0, n)
                    }
                }
            }
        }
        if (count == 0) throw IOException("Dit is geen geldige of een lege zip")
    }

    /** Het startbestand: de ondiepste index.html, anders de enige/eerste HTML. Relatief pad. */
    fun findEntry(dir: File): String? {
        val html = dir.walkTopDown()
            .filter { it.isFile && (it.extension.equals("html", true) || it.extension.equals("htm", true)) }
            .map { it.relativeTo(dir).invariantSeparatorsPath }
            .sortedWith(compareBy<String>({ path -> path.count { it == '/' } }, { it.lowercase() }))
            .toList()
        return html.firstOrNull { it.substringAfterLast('/').lowercase().startsWith("index.") } ?: html.firstOrNull()
    }
}
