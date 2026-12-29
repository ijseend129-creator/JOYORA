package nl.joyora.launcher.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import nl.joyora.launcher.data.Game
import nl.joyora.launcher.data.Library

class LibraryActivity : BaseActivity() {
    private var filter = ALL
    private var sort = 0
    private var query = ""
    private var shown: List<Game> = emptyList()
    private var grid: GridView? = null
    private var position = 0
    private val sorts = listOf("Recent", "Naam", "Meest gespeeld")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filter = savedInstanceState?.getString("f") ?: intent.getStringExtra("filter") ?: ALL
        sort = savedInstanceState?.getInt("s") ?: 0
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("f", filter)
        outState.putInt("s", sort)
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()

        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val game = shown[i]
            val cover = art(game, true, 14)
            val name = label((if (game.favorite) "♥ " else "") + game.title, 13f, WHITE, true)
            val sub = label(if (game.local) "Op dit toestel" else game.site, 11f, DIM)
            val card = column(cover.size(MATCH, 92), name.margins(l = 4, t = 6), sub.margins(l = 4, t = 2))
            card.setPadding(dp(6), dp(6), dp(6), dp(8))
            card.background = rounded(this@LibraryActivity, GLASS, 18, GLASS_LINE)
            return card
        }
    }

    override fun refresh() {
        position = grid?.firstVisiblePosition ?: position
        if (filter != ALL && filter != FAVORITES && filter != "web" && filter != "local" && Library.folder(filter) == null) filter = ALL

        val root = column()
        root.setPadding(dp(18), dp(10), dp(18), 0)

        val search = input("Zoeken…", query)
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { query = s.toString(); apply() }
        })
        root.addView(row(
            iconButton(Icon.BACK, "Terug", 38) { finish() },
            label("Bibliotheek", 21f, WHITE, true).size(0, WRAP, 1f).margins(l = 12),
            search.size(180, 40),
            pill("⇅ ${sorts[sort]}") { sort = (sort + 1) % sorts.size; refresh() }.margins(l = 8),
            pill("＋ Toevoegen", true) { addGameDialog(Library.folder(filter)?.id) }.margins(l = 8),
        ), lp(MATCH, dp(44)))

        val chips = LinearLayout(this)
        val options = listOf(ALL to "Alle", FAVORITES to "Favorieten", "web" to "Webgames", "local" to "Eigen uploads") +
            Library.folders.map { it.id to it.name }
        options.forEach { (id, name) ->
            val chip = pill(name, id == filter) { filter = id; position = 0; grid = null; refresh() }
            chip.textSize = 12f
            chip.minHeight = dp(32)
            chip.setPadding(dp(14), dp(5), dp(14), dp(5))
            chips.addView(chip, lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        }
        val chipScroll = HorizontalScrollView(this)
        chipScroll.isHorizontalScrollBarEnabled = false
        chipScroll.addView(chips)
        root.addView(chipScroll, lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(8) })

        val view = GridView(this)
        view.numColumns = GridView.AUTO_FIT
        view.columnWidth = dp(164)
        view.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        view.horizontalSpacing = dp(10)
        view.verticalSpacing = dp(10)
        view.clipToPadding = false
        view.setPadding(0, 0, 0, dp(14))
        view.setSelector(focusable(this, 0x33FFFFFF, 18))
        view.setDrawSelectorOnTop(true)
        view.adapter = adapter
        view.setOnItemClickListener { _, _, i, _ -> openGame(this, shown[i].id) }
        view.setOnItemLongClickListener { _, _, i, _ -> gameOptions(shown[i]); true }
        grid = view

        val empty = label("Niets gevonden. Voeg een game toe met ‘＋ Toevoegen’.", 14f, DIM, lines = 0)
        empty.gravity = Gravity.CENTER
        val area = FrameLayout(this)
        area.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        area.addView(empty, FrameLayout.LayoutParams(MATCH, MATCH))
        view.emptyView = empty
        root.addView(area, lp(MATCH, 0, 1f))
        // Onzichtbaar beginpunt zodat het toetsenbord niet vanzelf opent en de controller niet vastzit.
        val start = View(this)
        start.isFocusableInTouchMode = true
        root.addView(start, 0, lp(MATCH, 1))
        setContentView(root)
        start.requestFocus()
        apply()
        view.setSelection(position)
        view.post { if (!view.isInTouchMode) view.requestFocus() }
    }

    private fun apply() {
        var list: List<Game> = when (filter) {
            ALL -> Library.games
            FAVORITES -> Library.games.filter { it.favorite }
            "web" -> Library.games.filter { !it.local }
            "local" -> Library.games.filter { it.local }
            else -> Library.folder(filter)?.games?.mapNotNull { Library.game(it) }.orEmpty()
        }
        if (query.isNotBlank()) list = list.filter { it.title.contains(query.trim(), true) || it.site.contains(query.trim(), true) }
        shown = when (sort) {
            0 -> list.sortedByDescending { maxOf(it.lastPlayed, it.addedAt) }
            1 -> list.sortedBy { it.title.lowercase() }
            else -> list.sortedByDescending { it.playSeconds }
        }
        adapter.notifyDataSetChanged()
    }
}
