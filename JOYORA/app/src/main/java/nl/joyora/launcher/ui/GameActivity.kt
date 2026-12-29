package nl.joyora.launcher.ui

import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import nl.joyora.launcher.data.*

/** De eigen pagina van een game. */
class GameActivity : BaseActivity() {
    private var busy = false

    override fun refresh() {
        val game = Library.game(intent.getStringExtra("id")) ?: run { finish(); return }
        val root = FrameLayout(this)

        val hero = art(game, true, 0)
        if (!game.hasCover) hero.setImageDrawable(ArtDrawable(game.title, false))
        root.addView(hero, FrameLayout.LayoutParams(MATCH, MATCH))
        val shade = View(this)
        shade.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xF21B1E3D.toInt(), 0xD91B1E3D.toInt(), 0x401B1E3D))
        root.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))

        val info = column()
        info.setPadding(dp(24), dp(14), dp(12), dp(20))
        info.addView(iconButton(Icon.BACK, "Terug", 38) { finish() })
        val icon = art(game, false, 16).size(72, 72)
        val names = column(
            label(game.title, 24f, WHITE, true, 2),
            label(if (game.local) "Eigen upload  •  offline bewaard" else "Webgame  •  ${game.site}", 12f, DIM).margins(t = 6),
        )
        info.addView(row(icon, names.size(0, WRAP, 1f).margins(l = 14)), lp(MATCH, WRAP).apply { topMargin = dp(14) })

        val play = pill("▶   Spelen", true) { playGame(this, game.id) }
        play.textSize = 17f
        val favorite = pill(if (game.favorite) "♥ Favoriet" else "♡ Favoriet") {
            game.favorite = !game.favorite
            Library.save()
            refresh()
        }
        info.addView(row(play.size(170, 48), favorite.size(WRAP, 48).margins(l = 10),
            pill("Mappen") { foldersFor(game) }.size(WRAP, 48).margins(l = 10)), lp(WRAP, WRAP).apply { topMargin = dp(16) })

        if (game.description.isNotBlank())
            info.addView(label(game.description, 14f, WHITE, lines = 0).margins(t = 16).also { it.setLineSpacing(0f, 1.2f) })

        val last = if (game.lastPlayed == 0L) "Nog niet" else
            DateUtils.getRelativeTimeSpanString(game.lastPlayed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
        fun stat(name: String, value: String) = column(label(name, 11f, DIM), label(value, 15f, WHITE, true).margins(t = 4)).also {
            it.setPadding(dp(14), dp(10), dp(14), dp(10))
            it.background = rounded(this, GLASS, 14, GLASS_LINE)
        }
        info.addView(row(stat("Speeltijd", duration(game.playSeconds)),
            stat("Laatst gespeeld", last).margins(l = 8),
            stat("Keer gestart", game.playCount.toString()).margins(l = 8)), lp(WRAP, WRAP).apply { topMargin = dp(16) })

        if (!game.local) info.addView(label(game.source, 11f, DIM, lines = 2).margins(t = 10))

        fun small(text: String, action: () -> Unit) = pill(text, false, action).also {
            it.textSize = 12f
            it.setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val actions = row(
            small("Naam wijzigen") { askText("Naam", "Naam van de game", game.title) { game.title = it; Library.save(); refresh() } },
            small("Beschrijving") {
                askText("Beschrijving", "Beschrijving", game.description) { game.description = it; Library.save(); refresh() }
            }.margins(l = 8),
            small("Eigen cover") { pickCover(game.id) }.margins(l = 8),
        )
        info.addView(actions, lp(WRAP, WRAP).apply { topMargin = dp(16) })
        val more = row(
            small("Verwijderen") {
                confirm("${game.title} verwijderen?",
                    if (game.local) "De geüploade gamebestanden worden van dit toestel gewist." else "De game verdwijnt uit je bibliotheek.",
                    "Verwijderen") { Library.delete(game); finish() }
            },
        )
        if (!game.local) more.addView(small(if (busy) "Bezig…" else "Info vernieuwen") { update(game) }.margins(l = 8))
        info.addView(more, lp(WRAP, WRAP).apply { topMargin = dp(8) })

        val scroll = ScrollView(this)
        scroll.addView(info)
        val width = (resources.displayMetrics.widthPixels * 0.66f).toInt()
        root.addView(scroll, FrameLayout.LayoutParams(width, MATCH, Gravity.START))
        setContentView(root)
        play.requestFocus()
    }

    private fun update(game: Game) {
        if (busy) return
        busy = true
        refresh()
        val url = game.source
        Tasks.run({ Fetcher.fetch(url) }) { result ->
            busy = false
            if (Library.game(game.id) == null) return@run
            result.onSuccess { found ->
                Library.dir(game.id).mkdirs()
                if (found.meta.title.isNotBlank()) game.title = found.meta.title
                if (found.meta.description.isNotBlank()) game.description = found.meta.description
                found.cover?.let { Library.cover(game).writeBytes(it); game.hasCover = true }
                found.icon?.let { Library.icon(game).writeBytes(it); game.hasIcon = true }
                Library.save()
                if (!isDestroyed) toast("Info bijgewerkt")
            }.onFailure { if (!isDestroyed) toast("Vernieuwen mislukt: ${it.message}") }
            if (!isDestroyed) refresh()
        }
    }
}
