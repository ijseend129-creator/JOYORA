package nl.joyora.launcher.data

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import nl.joyora.launcher.core.MetaParser
import nl.joyora.launcher.core.PageMeta
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.concurrent.Executors

object Tasks {
    private val pool = Executors.newFixedThreadPool(3)
    val main = Handler(Looper.getMainLooper())

    fun <T> run(work: () -> T, done: (Result<T>) -> Unit) {
        pool.execute {
            val result = try {
                Result.success(work())
            } catch (e: Throwable) {
                Result.failure(e)
            }
            main.post { done(result) }
        }
    }
}

/** Resultaat van het ophalen van een webgame, nog niet opgeslagen. */
class Fetched(
    val url: String,
    val meta: PageMeta,
    val cover: ByteArray?,
    val icon: ByteArray?,
)

object Fetcher {
    private const val UA = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/130.0 Mobile Safari/537.36 JOYORA/1.0"

    private class Response(val url: String, val type: String, val bytes: ByteArray)

    private fun get(url: String, limit: Int, truncate: Boolean): Response {
        var current = url
        repeat(8) {
            val c = URL(current).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 12_000
                c.readTimeout = 15_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", UA)
                c.setRequestProperty("Accept-Language", "nl,en;q=0.8")
                val code = c.responseCode
                if (code in 300..399) {
                    val next = c.getHeaderField("Location") ?: throw IOException("Ongeldige doorverwijzing")
                    current = MetaParser.resolve(current, next) ?: throw IOException("Ongeldige doorverwijzing")
                    if (!current.startsWith("http")) throw IOException("Ongeldige doorverwijzing")
                } else {
                    if (code !in 200..299) throw IOException("De website antwoordde met code $code")
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    val started = System.currentTimeMillis()
                    c.inputStream.use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            if (out.size() > limit) {
                                if (truncate) break else throw IOException("Bestand te groot")
                            }
                            if (System.currentTimeMillis() - started > 30_000) throw IOException("Ophalen duurt te lang")
                        }
                    }
                    return Response(current, c.contentType.orEmpty(), out.toByteArray())
                }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Te veel doorverwijzingen")
    }

    private fun text(r: Response): String {
        val pattern = Regex("""charset\s*=\s*["']?([\w-]+)""", RegexOption.IGNORE_CASE)
        val name = pattern.find(r.type)?.groupValues?.get(1)
            ?: pattern.find(String(r.bytes, 0, minOf(r.bytes.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1)
        val charset = try { Charset.forName(name ?: "UTF-8") } catch (e: Exception) { Charsets.UTF_8 }
        return String(r.bytes, charset)
    }

    fun image(url: String): ByteArray? = try {
        val bytes = get(url, 8 * 1024 * 1024, false).bytes
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth > 0 && o.outHeight > 0) bytes else null
    } catch (e: Exception) { null }

    /** Blokkerend; alleen op een achtergrondthread aanroepen. */
    fun fetch(url: String): Fetched {
        val page = get(url, 1_500_000, true)
        var meta = MetaParser.parse(text(page), page.url)
        var manifestIcons = emptyList<String>()
        meta.manifest?.let { m ->
            try {
                val response = get(m, 300_000, false)
                val json = JSONObject(text(response))
                val name = json.optString("name").ifBlank { json.optString("short_name") }
                if (meta.title.isBlank()) meta = meta.copy(title = name)
                if (meta.description.isBlank()) meta = meta.copy(description = json.optString("description"))
                json.optJSONArray("icons")?.let { arr ->
                    manifestIcons = (0 until arr.length()).map { arr.getJSONObject(it) }
                        .sortedByDescending { it.optString("sizes").substringBefore('x').toIntOrNull() ?: 0 }
                        .mapNotNull { MetaParser.resolve(response.url, it.optString("src")) }
                }
            } catch (e: Exception) { /* manifest is optioneel */ }
        }
        val cover = meta.images.take(3).firstNotNullOfOrNull { image(it) }
        val icon = (manifestIcons.take(2) + meta.icons.take(5)).firstNotNullOfOrNull { image(it) }
        return Fetched(page.url, meta, cover, icon)
    }
}
