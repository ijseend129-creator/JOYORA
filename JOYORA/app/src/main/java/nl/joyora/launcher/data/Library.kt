package nl.joyora.launcher.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class Game(
    val id: String,
    var title: String,
    val local: Boolean,
    /** Web: volledige URL. Lokaal: pad van het startbestand binnen de gamemap. */
    var source: String,
    var description: String = "",
    var site: String = "",
    var hasIcon: Boolean = false,
    var hasCover: Boolean = false,
    var favorite: Boolean = false,
    var orientation: String = "auto",
    val addedAt: Long = System.currentTimeMillis(),
    var lastPlayed: Long = 0,
    var playSeconds: Long = 0,
    var playCount: Int = 0,
)

class Folder(val id: String, var name: String, val games: MutableList<String> = mutableListOf())

/** Alle gegevens van de bibliotheek. Alleen vanaf de hoofdthread gebruiken. */
object Library {
    val games = mutableListOf<Game>()
    val folders = mutableListOf<Folder>()
    var playerName = "Speler"
    private lateinit var app: Context
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        app = context.applicationContext
        loaded = true
        val file = File(app.filesDir, "library.json")
        if (file.exists() || File(app.filesDir, "library.json.bak").exists()) load(file)
        else addStarters()
    }

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)
    fun dir(id: String) = File(app.filesDir, "games/$id")
    fun contentDir(id: String) = File(dir(id), "content")
    fun icon(g: Game) = File(dir(g.id), "icon.img")
    fun cover(g: Game) = File(dir(g.id), "cover.img")
    fun game(id: String?) = games.firstOrNull { it.id == id }
    fun folder(id: String?) = folders.firstOrNull { it.id == id }
    fun recent() = games.sortedByDescending { maxOf(it.lastPlayed, it.addedAt) }

    fun add(g: Game, folderId: String? = null) {
        games.add(g)
        folder(folderId)?.games?.add(g.id)
        save()
    }

    fun delete(g: Game) {
        games.remove(g)
        folders.forEach { it.games.remove(g.id) }
        dir(g.id).deleteRecursively()
        save()
    }

    fun addFolder(name: String): Folder = Folder(newId(), name).also { folders.add(it); save() }
    fun deleteFolder(f: Folder) { folders.remove(f); save() }

    fun addStarters() {
        val starters = listOf(
            Triple("starter-sterren", "Sterrenvanger", "sterrenvanger.html") to
                "Vang de vallende sterren en ontwijk de meteoren. Sleep met je vinger of gebruik de pijltjes.",
            Triple("starter-slang", "Neonslang", "slang.html") to
                "Eet de lichtbolletjes en word zo lang mogelijk. Veeg of gebruik de pijltjes.",
        )
        val folder = folders.firstOrNull { it.name == "Starters" } ?: Folder(newId(), "Starters").also { folders.add(it) }
        for ((info, text) in starters) {
            val (id, title, asset) = info
            if (game(id) != null) continue
            val out = File(contentDir(id).apply { mkdirs() }, "index.html")
            app.assets.open("starters/$asset").use { i -> out.outputStream().use { i.copyTo(it) } }
            games.add(Game(id, title, true, "index.html", text, "JOYORA"))
            folder.games.add(id)
        }
        save()
    }

    fun save() {
        val root = JSONObject()
        root.put("player", playerName)
        root.put("games", JSONArray().also { arr ->
            games.forEach { g ->
                arr.put(JSONObject()
                    .put("id", g.id).put("title", g.title).put("local", g.local).put("source", g.source)
                    .put("description", g.description).put("site", g.site)
                    .put("hasIcon", g.hasIcon).put("hasCover", g.hasCover).put("favorite", g.favorite)
                    .put("orientation", g.orientation).put("addedAt", g.addedAt).put("lastPlayed", g.lastPlayed)
                    .put("playSeconds", g.playSeconds).put("playCount", g.playCount))
            }
        })
        root.put("folders", JSONArray().also { arr ->
            folders.forEach { f ->
                arr.put(JSONObject().put("id", f.id).put("name", f.name).put("games", JSONArray(f.games)))
            }
        })
        val atomic = AtomicFile(File(app.filesDir, "library.json"))
        val out = atomic.startWrite()
        try {
            out.write(root.toString().toByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
        }
    }

    private fun load(file: File) {
        try {
            val root = JSONObject(String(AtomicFile(file).readFully()))
            playerName = root.optString("player", "Speler")
            val ga = root.getJSONArray("games")
            for (i in 0 until ga.length()) {
                val o = ga.getJSONObject(i)
                games.add(Game(
                    o.getString("id"), o.getString("title"), o.getBoolean("local"), o.getString("source"),
                    o.optString("description"), o.optString("site"), o.optBoolean("hasIcon"),
                    o.optBoolean("hasCover"), o.optBoolean("favorite"), o.optString("orientation", "auto"),
                    o.optLong("addedAt"), o.optLong("lastPlayed"), o.optLong("playSeconds"), o.optInt("playCount"),
                ))
            }
            val fa = root.getJSONArray("folders")
            for (i in 0 until fa.length()) {
                val o = fa.getJSONObject(i)
                val ids = o.getJSONArray("games")
                folders.add(Folder(o.getString("id"), o.getString("name"),
                    MutableList(ids.length()) { ids.getString(it) }))
            }
        } catch (e: Exception) {
            // Beschadigd bestand bewaren zodat er niets stilletjes verloren gaat.
            file.copyTo(File(file.parentFile, "library.corrupt.json"), overwrite = true)
        }
    }
}
