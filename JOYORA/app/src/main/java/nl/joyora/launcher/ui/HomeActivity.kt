package nl.joyora.launcher.ui

import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.*
import nl.joyora.launcher.data.Game
import nl.joyora.launcher.data.Library

const val ALL = "all"
const val FAVORITES = "fav"

class HomeActivity : BaseActivity() {
    private var folderId = ALL
    private var selectedId: String? = null
    private var folderPage = 0
    private var topScroll = 0
    private var gridScroll = 0
    private var topView: HorizontalScrollView? = null
    private var gridView: ScrollView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        folderId = savedInstanceState?.getString("open") ?: ALL
        selectedId = savedInstanceState?.getString("selected")
        folderPage = savedInstanceState?.getInt("page") ?: 0
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("open", folderId)
        outState.putString("selected", selectedId)
        outState.putInt("page", folderPage)
    }

    private fun folderName(id: String) = when (id) {
        ALL -> "Alle games"
        FAVORITES -> "Favorieten"
        else -> Library.folder(id)?.name ?: "Alle games"
    }

    private fun folderGames(id: String): List<Game> = when (id) {
        ALL -> Library.recent()
        FAVORITES -> Library.games.filter { it.favorite }
        else -> Library.folder(id)?.games?.mapNotNull { Library.game(it) }.orEmpty()
    }

    override fun refresh() {
        topScroll = topView?.scrollX ?: topScroll
        gridScroll = gridView?.scrollY ?: gridScroll
        if (folderId != ALL && folderId != FAVORITES && Library.folder(folderId) == null) folderId = ALL

        val focusTag = currentFocus?.tag
        val root = LinearLayout(this)
        root.addView(sidebar(), lp(WRAP, WRAP).apply { gravity = Gravity.CENTER_VERTICAL; leftMargin = dp(10) })
        val main = column()
        main.setPadding(dp(14), dp(6), dp(14), dp(10))
        main.addView(statusBar(), lp(MATCH, dp(34)))
        main.addView(topRow(), lp(MATCH, dp(126)))
        val bottom = LinearLayout(this)
        bottom.addView(gamePanel(), lp(0, MATCH, 1f))
        bottom.addView(folderPanel(), lp(dp(216), MATCH).apply { leftMargin = dp(12) })
        main.addView(bottom, lp(MATCH, 0, 1f).apply { topMargin = dp(8) })
        root.addView(main, lp(0, MATCH, 1f))
        setContentView(root)
        if (focusTag != null) root.post {
            val previous: View? = root.findViewWithTag(focusTag)
            previous?.requestFocus()
        }
        topView?.post { topView?.scrollTo(topScroll, 0) }
        gridView?.post { gridView?.scrollTo(0, gridScroll) }
    }

    private fun sidebar(): View {
        val bar = column()
        bar.background = rounded(this, GLASS, 30)
        bar.setPadding(dp(7), dp(8), dp(7), dp(8))
        fun item(icon: Icon, name: String, action: () -> Unit) =
            bar.addView(iconButton(icon, name, 40, action = action).margins(t = 3, b = 3).also { it.tag = "side:$name" })
        item(Icon.USER, "Profiel") { profile() }
        item(Icon.LIBRARY, "Bibliotheek") { library(ALL) }
        item(Icon.PLUS, "Game toevoegen") { addGameDialog(realFolder()) }
        item(Icon.UPLOAD, "Game uploaden") { pickGameFile(realFolder()) }
        item(Icon.HEART, "Favorieten") { library(FAVORITES) }
        item(Icon.GEAR, "Instellingen") { settings() }
        item(Icon.POWER, "Afsluiten") {
            confirm("JOYORA afsluiten?", "Tot de volgende keer!", "Afsluiten") { finishAndRemoveTask() }
        }
        return bar
    }

    private fun realFolder() = Library.folder(folderId)?.id

    private fun library(filter: String) =
        startActivity(Intent(this, LibraryActivity::class.java).putExtra("filter", filter))

    private fun statusBar(): View {
        val bar = LinearLayout(this)
        bar.setGravity(Gravity.CENTER_VERTICAL or Gravity.END)
        bar.addView(label("JOYORA", 17f, WHITE, true).apply { letterSpacing = 0.18f }, lp(0, WRAP, 1f))
        bar.addView(IconView(this, Icon.PAD).size(26, 22))
        val clock = TextClock(this)
        clock.format12Hour = "h:mm a"
        clock.format24Hour = "HH:mm"
        clock.setTextColor(WHITE)
        clock.textSize = 14f
        bar.addView(clock.margins(l = 14))
        val network = (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo
        val wifi = IconView(this, Icon.WIFI).size(18, 18).margins(l = 14)
        wifi.alpha = if (network?.isConnected == true) 1f else 0.3f
        bar.addView(wifi)
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        bar.addView(BatteryView(this, level * 100 / scale.coerceAtLeast(1)).size(24, 13).margins(l = 14, r = 4))
        return bar
    }

    /** Grote tegels: laatst gespeeld of toegevoegd. */
    private fun topRow(): View {
        val scroll = HorizontalScrollView(this)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.clipToPadding = false
        val row = LinearLayout(this)
        row.setGravity(Gravity.CENTER_VERTICAL)
        row.clipChildren = false
        row.setPadding(dp(4), 0, dp(4), 0)
        Library.recent().take(12).forEach { game ->
            val tile = tile(game, true, 16)
            val name = label(game.title, 11f, WHITE, true)
            name.setPadding(dp(8), dp(16), dp(30), dp(7))
            name.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xCC000000.toInt(), 0)
            ).apply {
                val r = dp(16).toFloat()
                setCornerRadii(floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r))
            }
            tile.addView(name, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            tile.addView(iconButton(Icon.PLAY, "Speel ${game.title}", 28, 0xCC5B4FC4.toInt()) { playGame(this, game.id) },
                FrameLayout.LayoutParams(dp(28), dp(28), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(5), dp(5)) })
            tile.clickable { openGame(this, game.id) }
            tile.setOnLongClickListener { gameOptions(game); true }
            tile.zoomOnFocus()
            tile.tag = "top:${game.id}"
            row.addView(tile, lp(dp(114), dp(114)).apply { rightMargin = dp(9) })
        }
        val add = column(IconView(this, Icon.PLUS).size(MATCH, 36),
            label("Game toevoegen", 11f, WHITE, true).apply { gravity = Gravity.CENTER }.size(MATCH, WRAP).margins(t = 8))
        add.setGravity(Gravity.CENTER)
        add.background = focusable(this, GLASS, 18)
        add.clickable { addGameDialog(realFolder()) }
        add.zoomOnFocus()
        row.addView(add, lp(dp(114), dp(114)))
        scroll.addView(row, FrameLayout.LayoutParams(WRAP, MATCH))
        topView = scroll
        return scroll
    }

    private fun gamePanel(): View {
        val panel = column()
        panel.background = rounded(this, GLASS, 20, GLASS_LINE)
        panel.setPadding(dp(14), dp(10), dp(14), dp(8))
        val games = folderGames(folderId)
        val selected = games.firstOrNull { it.id == selectedId } ?: games.firstOrNull()
        selectedId = selected?.id

        val subtitle = label(selected?.title ?: "", 13f, DIM)
        subtitle.setPadding(dp(10), 0, 0, 0)
        val title = label(folderName(folderId), 21f, WHITE, true)
        title.maxWidth = dp(220)
        val divider = View(this).size(1, 20).margins(l = 10)
        divider.setBackgroundColor(GLASS_LINE)
        val header = row(title, divider, subtitle.size(0, WRAP, 1f),
            iconButton(Icon.GRID, "Toon map in bibliotheek", 32, 0) { library(folderId) })
        panel.addView(header, lp(MATCH, dp(34)))

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        if (games.isEmpty()) {
            val empty = label(
                if (folderId == FAVORITES) "Nog geen favorieten. Tik op het hartje bij een game."
                else "Deze map is leeg. Houd een game ingedrukt en kies ‘Mappen…’, of voeg een nieuwe game toe.",
                13f, DIM, lines = 0)
            empty.gravity = Gravity.CENTER
            panel.addView(empty, lp(MATCH, 0, 1f))
        } else {
            val grid = GridLayout(this)
            // Schermbreedte min zijbalk, marges, mappenpaneel en paneelpadding.
            val widthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
            val columns = ((widthDp - 64 - 28 - 228 - 28) / 61).coerceIn(4, 10)
            grid.columnCount = columns
            val tiles = HashMap<String, View>()
            games.forEach { game ->
                val tile = tile(game, false, 10, game.id == selectedId)
                fun select() {
                    if (selectedId == game.id) return
                    tiles[selectedId]?.let { (it as FrameLayout).background = tileBackground(false) }
                    selectedId = game.id
                    tile.background = tileBackground(true)
                    subtitle.text = game.title
                }
                // Eerste tik selecteert, tweede tik speelt.
                tile.clickable { if (selectedId == game.id) playGame(this, game.id) else select() }
                tile.setOnFocusChangeListener { _, has -> if (has) select() }
                tile.setOnLongClickListener { select(); gameOptions(game); true }
                tiles[game.id] = tile
                tile.tag = "grid:${game.id}"
                grid.addView(tile, GridLayout.LayoutParams().apply {
                    width = dp(56); height = dp(56); setMargins(0, dp(3), dp(5), dp(3))
                })
            }
            scroll.addView(grid)
            gridView = scroll
            panel.addView(scroll, lp(MATCH, 0, 1f).apply { topMargin = dp(4) })
        }

        fun footer(text: String, action: () -> Unit) = label(text, 13f, WHITE, true).also {
            it.setPadding(dp(10), dp(6), dp(10), dp(6))
            it.background = focusable(this, 0, 14)
            it.clickable(action)
        }
        val line = View(this)
        line.setBackgroundColor(GLASS_LINE)
        panel.addView(row(
            footer("Ⓐ Open") { selectedId?.let { playGame(this, it) } },
            line.apply { layoutParams = lp(0, dp(1), 1f).apply { setMargins(dp(10), 0, dp(10), 0) } },
            footer("＋ Opties") {
                val game = Library.game(selectedId)
                if (game != null) gameOptions(game) else addGameDialog(realFolder())
            },
        ), lp(MATCH, WRAP))
        return panel
    }

    private fun tileBackground(on: Boolean) = android.graphics.drawable.StateListDrawable().apply {
        val ring = rounded(this@HomeActivity, 0x66FFFFFF, 13, WHITE, 3)
        addState(intArrayOf(android.R.attr.state_focused), ring)
        addState(intArrayOf(), if (on) ring else rounded(this@HomeActivity, 0, 13))
    }

    private fun folderPanel(): View {
        val panel = LinearLayout(this)
        panel.background = rounded(this, GLASS, 20, GLASS_LINE)
        panel.setPadding(dp(8), dp(8), dp(8), dp(8))
        // null = kaart "nieuwe map"
        val ids: List<String?> = listOf(ALL, FAVORITES) + Library.folders.map { it.id } + listOf(null)
        val pages = ids.chunked(4)
        folderPage = folderPage.coerceIn(0, pages.size - 1)
        val grid = column()
        for (r in 0 until 2) {
            val line = LinearLayout(this)
            for (c in 0 until 2) {
                val index = r * 2 + c
                val card = if (index < pages[folderPage].size) folderCard(pages[folderPage][index]) else View(this)
                line.addView(card, lp(0, MATCH, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            grid.addView(line, lp(MATCH, 0, 1f))
        }
        panel.addView(grid, lp(0, MATCH, 1f))
        val arrows = column()
        arrows.setGravity(Gravity.CENTER_HORIZONTAL)
        arrows.background = rounded(this, GLASS, 18)
        fun arrow(icon: Icon, name: String, enabled: Boolean, action: () -> Unit) =
            iconButton(icon, name, 30, 0, action).also { it.alpha = if (enabled) 1f else 0.3f }
        arrows.addView(arrow(Icon.UP, "Vorige mappen", folderPage > 0) { folderPage--; refresh() })
        arrows.addView(View(this), lp(1, 0, 1f))
        arrows.addView(arrow(Icon.GRID, "Nieuwe map", true) { newFolder() })
        arrows.addView(View(this), lp(1, 0, 1f))
        arrows.addView(arrow(Icon.DOWN, "Volgende mappen", folderPage < pages.size - 1) { folderPage++; refresh() })
        panel.addView(arrows, lp(dp(32), MATCH).apply { leftMargin = dp(4) })
        return panel
    }

    private fun folderCard(id: String?): View {
        val card = column()
        card.tag = "folder:$id"
        card.setGravity(Gravity.CENTER)
        card.background = if (id == folderId) rounded(this, 0x66FFFFFF, 16, WHITE, 3) else focusable(this, GLASS, 16)
        if (id == null) {
            card.addView(IconView(this, Icon.PLUS).size(30, 30))
            card.addView(label("Nieuwe map", 10f, WHITE).margins(t = 6))
            card.clickable { newFolder() }
            return card
        }
        val games = folderGames(id)
        for (r in 0 until 2) {
            val line = LinearLayout(this)
            for (c in 0 until 2) {
                val game = games.getOrNull(r * 2 + c)
                val view = if (game != null) art(game, false, 6) else View(this).also { it.background = rounded(this, GLASS, 6) }
                line.addView(view, lp(dp(27), dp(27)).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            card.addView(line, lp(WRAP, WRAP))
        }
        card.addView(label(folderName(id), 10f, WHITE, true).apply { setPadding(dp(4), dp(3), dp(4), 0) })
        card.clickable {
            folderId = id
            selectedId = null
            gridScroll = 0
            gridView = null
            refresh()
        }
        if (Library.folder(id) != null) card.setOnLongClickListener { editFolder(id); true }
        return card
    }

    private fun newFolder() = askText("Nieuwe map", "Naam van de map", "") {
        folderId = Library.addFolder(it).id
        folderPage = (Library.folders.size + 1) / 4
        refresh()
    }

    private fun editFolder(id: String) {
        val folder = Library.folder(id) ?: return
        panel(folder.name) { d ->
            button("Naam wijzigen") {
                d.dismiss()
                askText("Map hernoemen", "Naam", folder.name) { folder.name = it; Library.save(); refresh() }
            }
            button("Game toevoegen aan deze map", true) { d.dismiss(); addGameDialog(id) }
            button("Map verwijderen") {
                d.dismiss()
                confirm("Map verwijderen?", "De games zelf blijven in je bibliotheek.", "Verwijderen") {
                    Library.deleteFolder(folder)
                    refresh()
                }
            }
        }
    }

    private fun profile() {
        val seconds = Library.games.sumOf { it.playSeconds }
        val top = Library.games.filter { it.playSeconds > 0 }.maxByOrNull { it.playSeconds }
        panel(Library.playerName) { d ->
            addView(label("${Library.games.size} games  •  ${duration(seconds)} gespeeld", 14f, DIM))
            if (top != null) addView(label("Meest gespeeld: ${top.title}", 14f, DIM).margins(t = 6))
            button("Naam wijzigen") {
                d.dismiss()
                askText("Je naam", "Naam", Library.playerName) { Library.playerName = it; Library.save() }
            }
        }
    }

    private fun settings() = panel("Instellingen") { d ->
        button("Starter-games terugzetten") { d.dismiss(); Library.addStarters(); refresh() }
        button("Webgegevens en cookies wissen") {
            d.dismiss()
            confirm("Alles wissen?", "Opgeslagen voortgang en logins in álle games gaan verloren.", "Wissen") {
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
                toast("Webgegevens gewist")
            }
        }
        addView(label("JOYORA 1.0", 12f, DIM).margins(t = 12))
    }

    /** Y op een controller of de menuknop opent de opties. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_Y || keyCode == KeyEvent.KEYCODE_BUTTON_START || keyCode == KeyEvent.KEYCODE_MENU) {
            Library.game(selectedId)?.let { gameOptions(it) }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

fun duration(seconds: Long): String = when {
    seconds < 60 -> "${seconds} sec"
    seconds < 3600 -> "${seconds / 60} min"
    else -> "${seconds / 3600} u ${seconds % 3600 / 60} min"
}
