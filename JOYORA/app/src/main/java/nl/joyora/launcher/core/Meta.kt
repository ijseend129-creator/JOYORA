package nl.joyora.launcher.core

import java.net.URI

/** Metadata van een webpagina. Alle URL's zijn absoluut. */
data class PageMeta(
    val title: String,
    val description: String,
    val siteName: String,
    val images: List<String>,
    val icons: List<String>,
    val manifest: String?,
)

object MetaParser {
    private val TAG = Regex("""<(meta|link|base)\b((?:[^>"']|"[^"]*"|'[^']*')*)>""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""([a-zA-Z_:][-\w:.]*)\s*(?:=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+)))?""")
    private val TITLE = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    // Inhoud van scripts, stijlen en commentaar mag niet als echte tag tellen.
    private val NOISE = Regex("""<!--.*?-->|<script\b.*?</script>|<style\b.*?</style>|<svg\b.*?</svg>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun parse(html: String, pageUrl: String): PageMeta {
        val clean = NOISE.replace(html.take(1_500_000), " ")
        val meta = HashMap<String, String>()
        val icons = ArrayList<Pair<Int, String>>()
        var manifest: String? = null
        var imageSrc: String? = null
        var base = pageUrl
        for (m in TAG.findAll(clean)) {
            val attrs = HashMap<String, String>()
            for (a in ATTR.findAll(m.groupValues[2])) {
                val g = a.groups
                attrs[a.groupValues[1].lowercase()] = decode(g[2]?.value ?: g[3]?.value ?: g[4]?.value ?: "")
            }
            when (m.groupValues[1].lowercase()) {
                "base" -> attrs["href"]?.let { h -> resolve(pageUrl, h)?.let { base = it } }
                "meta" -> {
                    val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])?.lowercase() ?: continue
                    val value = attrs["content"]?.trim().orEmpty()
                    if (value.isNotEmpty() && key !in meta) meta[key] = value
                }
                "link" -> {
                    val rel = attrs["rel"]?.lowercase().orEmpty()
                    val href = attrs["href"].orEmpty()
                    if (href.isBlank()) continue
                    val parts = rel.split(Regex("\\s+"))
                    when {
                        parts.any { it.startsWith("apple-touch-icon") } -> icons.add(size(attrs["sizes"], 180) to href)
                        "icon" in parts -> icons.add(size(attrs["sizes"], 32) to href)
                        "manifest" in parts -> manifest = href
                        "image_src" in parts -> imageSrc = href
                    }
                }
            }
        }
        fun first(vararg keys: String) = keys.firstNotNullOfOrNull { meta[it] }.orEmpty()
        val title = first("og:title", "twitter:title").ifBlank {
            TITLE.find(clean)?.groupValues?.get(1)?.let { decode(it) }.orEmpty()
        }
        val images = listOfNotNull(
            meta["og:image:secure_url"], meta["og:image"], meta["og:image:url"],
            meta["twitter:image"], meta["twitter:image:src"], meta["image"], imageSrc,
        ).mapNotNull { resolve(base, it) }.distinct()
        // Grootste iconen eerst; favicon.ico als laatste redmiddel.
        val iconUrls = (icons.sortedByDescending { it.first }.map { it.second } + "/favicon.ico")
            .mapNotNull { resolve(base, it) }.distinct()
        return PageMeta(
            title = squash(title).take(120),
            description = squash(first("og:description", "twitter:description", "description")).take(600),
            siteName = squash(first("og:site_name", "application-name")).take(60),
            images = images,
            icons = iconUrls,
            manifest = manifest?.let { resolve(base, it) },
        )
    }

    private fun size(sizes: String?, fallback: Int): Int =
        sizes?.lowercase()?.substringBefore('x')?.trim()?.toIntOrNull() ?: fallback

    private fun squash(s: String) = s.replace(Regex("\\s+"), " ").trim()

    fun resolve(base: String, ref: String): String? = try {
        val r = ref.trim().replace(" ", "%20").replace("|", "%7C")
        if (r.isEmpty() || r.startsWith("data:")) null
        else {
            var b = URI(base.replace(" ", "%20"))
            if (b.rawPath.isNullOrEmpty()) b = URI("$base/")
            b.resolve(URI(r)).toString()
        }
    } catch (e: Exception) { null }

    fun decode(s: String): String = Regex("&(#[xX]?[0-9a-fA-F]+|[a-zA-Z]+);").replace(s) { m ->
        val e = m.groupValues[1]
        val code = when {
            e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)
            e.startsWith("#") -> e.drop(1).toIntOrNull()
            else -> NAMED[e]
        }
        if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
    }

    private val NAMED = mapOf(
        "amp" to 38, "lt" to 60, "gt" to 62, "quot" to 34, "apos" to 39, "nbsp" to 32,
        "ndash" to 0x2013, "mdash" to 0x2014, "hellip" to 0x2026, "rsquo" to 0x2019, "lsquo" to 0x2018,
        "eacute" to 0xE9, "egrave" to 0xE8, "euml" to 0xEB, "iuml" to 0xEF, "copy" to 0xA9, "trade" to 0x2122,
    )

    /** Maakt van gebruikersinvoer een http(s)-URL, of null als het geen webadres is. */
    fun normalizeUrl(input: String): String? {
        var s = input.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        if (!s.contains("://")) s = "https://$s"
        return try {
            val u = URI(s)
            val scheme = u.scheme?.lowercase()
            val authority = u.rawAuthority
            if ((scheme == "http" || scheme == "https") && authority != null &&
                (authority.contains('.') || authority.startsWith("localhost"))) s else null
        } catch (e: Exception) { null }
    }
}
