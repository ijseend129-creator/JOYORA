package nl.joyora.launcher.ui

import android.app.Activity
import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.widget.*
import nl.joyora.launcher.core.MetaParser
import nl.joyora.launcher.data.*

private const val PANEL = 0xF22B2F55.toInt()

fun Activity.panel(title: String, body: LinearLayout.(Dialog) -> Unit): Dialog {
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val content = column()
    content.setPadding(dp(20), dp(16), dp(20), dp(16))
    content.addView(label(title, 19f, WHITE, true).margins(b = 10))
    content.body(dialog)
    val scroll = ScrollView(this)
    scroll.addView(content)
    scroll.background = rounded(this, PANEL, 20, GLASS_LINE)
    dialog.setContentView(scroll)
    dialog.window?.setBackgroundDrawable(ColorDrawable(0))
    dialog.show()
    val screen = resources.displayMetrics
    dialog.window?.setLayout(minOf(dp(460), (screen.widthPixels * 0.92f).toInt()), WRAP)
    return dialog
}

fun LinearLayout.button(text: String, primary: Boolean = false, action: () -> Unit) =
    context.pill(text, primary, action).also {
        addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(6) })
    }

fun Context.input(hint: String, value: String = ""): EditText = EditText(this).also {
    it.hint = hint
    it.setText(value)
    it.textSize = 15f
    it.setTextColor(WHITE)
    it.setHintTextColor(0x99FFFFFF.toInt())
    it.setSingleLine(true)
    it.background = rounded(this, 0x22FFFFFF, 12, GLASS_LINE)
    it.setPadding(dp(14), dp(10), dp(14), dp(10))
}

fun Activity.progressDialog(text: String): Dialog {
    val d = panel(text) { addView(ProgressBar(context).size(MATCH, 36)) }
    d.setCancelable(false)
    return d
}

fun Activity.message(title: String, text: String) = panel(title) { d ->
    addView(context.label(text, 14f, DIM, lines = 0))
    button("Oké", true) { d.dismiss() }
}

fun Activity.confirm(title: String, text: String, yes: String, action: () -> Unit) = panel(title) { d ->
    addView(context.label(text, 14f, DIM, lines = 0))
    button(yes, true) { d.dismiss(); action() }
    button("Annuleren") { d.dismiss() }
}

fun Activity.askText(title: String, hint: String, value: String, ok: (String) -> Unit) = panel(title) { d ->
    val field = context.input(hint, value)
    addView(field, LinearLayout.LayoutParams(MATCH, WRAP))
    button("Opslaan", true) {
        val text = field.text.toString().trim()
        if (text.isNotEmpty()) { d.dismiss(); ok(text) }
    }
}

fun BaseActivity.addGameDialog(folderId: String? = null) = panel("Game toevoegen") { d ->
    addView(context.label("Plak de link naar een webgame. Logo, afbeelding en info worden automatisch opgehaald.",
        13f, DIM, lines = 0).margins(b = 8))
    val field = context.input("bijv. https://play2048.co")
    field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    field.imeOptions = EditorInfo.IME_ACTION_GO
    addView(field, LinearLayout.LayoutParams(MATCH, WRAP))
    fun go() {
        val url = MetaParser.normalizeUrl(field.text.toString())
        if (url == null) { toast("Vul een geldige weblink in"); return }
        d.dismiss()
        fetchAndPreview(url, folderId)
    }
    field.setOnEditorActionListener { _, _, _ -> go(); true }
    button("Gegevens ophalen", true) { go() }
    button("Plakken uit klembord") {
        val clip = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
        if (text.isNullOrBlank()) toast("Het klembord is leeg") else field.setText(text.toString().trim())
    }
    button("Eigen game uploaden (HTML of ZIP)") { d.dismiss(); pickGameFile(folderId) }
}

private fun BaseActivity.fetchAndPreview(url: String, folderId: String?) {
    var cancelled = false
    val progress = panel("Gegevens ophalen…") { d ->
        addView(ProgressBar(context).size(MATCH, 36))
        button("Annuleren") { cancelled = true; d.dismiss() }
    }
    progress.setOnCancelListener { cancelled = true }
    Tasks.run({ Fetcher.fetch(url) }) { result ->
        if (cancelled || isDestroyed) return@run
        progress.dismiss()
        result.onSuccess { preview(it, folderId) }.onFailure { error ->
            panel("Ophalen mislukt") { d ->
                addView(context.label(error.message ?: "Geen verbinding", 13f, DIM, lines = 0))
                button("Opnieuw proberen", true) { d.dismiss(); fetchAndPreview(url, folderId) }
                button("Toch toevoegen zonder gegevens") {
                    d.dismiss()
                    val host = android.net.Uri.parse(url).host.orEmpty()
                    val game = Game(Library.newId(), host.removePrefix("www."), false, url, site = host)
                    Library.add(game, folderId)
                    openGame(context, game.id)
                }
            }
        }
    }
}

private fun BaseActivity.preview(found: Fetched, folderId: String?) = panel("Gevonden game") { d ->
    val host = android.net.Uri.parse(found.url).host.orEmpty().removePrefix("www.")
    val title = found.meta.title.ifBlank { host }
    fun picture(bytes: ByteArray?, w: Int, h: Int, max: Int): ImageView = ImageView(context).also { v ->
        v.scaleType = ImageView.ScaleType.CENTER_CROP
        v.setImageDrawable(ArtDrawable(title))
        v.clip(12)
        if (bytes != null) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2
            v.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }))
        }
        v.size(w, h)
    }
    addView(context.row(
        picture(found.cover, 170, 90, 600),
        picture(found.icon, 64, 64, 200).margins(l = 12),
    ))
    val field = context.input("Naam", title)
    addView(field, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(10) })
    addView(context.label(host, 12f, DIM).margins(t = 8))
    if (found.meta.description.isNotBlank())
        addView(context.label(found.meta.description, 13f, DIM, lines = 3).margins(t = 4))
    button("Toevoegen aan bibliotheek", true) {
        d.dismiss()
        val game = Game(Library.newId(), field.text.toString().trim().ifBlank { title }, false, found.url,
            found.meta.description, found.meta.siteName.ifBlank { host })
        Library.dir(game.id).mkdirs()
        found.cover?.let { Library.cover(game).writeBytes(it); game.hasCover = true }
        found.icon?.let { Library.icon(game).writeBytes(it); game.hasIcon = true }
        Library.add(game, folderId)
        openGame(context, game.id)
    }
    button("Annuleren") { d.dismiss() }
}

/** Vinkjes om een game in mappen te zetten. */
fun BaseActivity.foldersFor(game: Game): Dialog = panel("Mappen voor ${game.title}") { d ->
    Library.folders.forEach { f ->
        val inside = game.id in f.games
        button((if (inside) "✓  " else "＋  ") + f.name, inside) {
            if (inside) f.games.remove(game.id) else f.games.add(game.id)
            Library.save()
            d.dismiss()
            refresh()
            foldersFor(game)
        }
    }
    button("Nieuwe map…") {
        d.dismiss()
        askText("Nieuwe map", "Naam van de map", "") {
            Library.addFolder(it).games.add(game.id)
            Library.save()
            refresh()
        }
    }
    button("Klaar") { d.dismiss() }
}

fun BaseActivity.gameOptions(game: Game) = panel(game.title) { d ->
    button("▶  Spelen", true) { d.dismiss(); playGame(context, game.id) }
    button("Gamepagina") { d.dismiss(); openGame(context, game.id) }
    button(if (game.favorite) "♥  Uit favorieten" else "♡  Favoriet") {
        game.favorite = !game.favorite
        Library.save()
        d.dismiss()
        refresh()
    }
    button("Mappen…") { d.dismiss(); foldersFor(game) }
}
