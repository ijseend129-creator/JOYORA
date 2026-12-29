package nl.joyora.launcher.ui

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import nl.joyora.launcher.data.Images
import nl.joyora.launcher.data.Importer
import nl.joyora.launcher.data.Library
import nl.joyora.launcher.data.Tasks
import java.io.File
import java.io.IOException

private const val REQ_IMPORT = 1
private const val REQ_COVER = 2

/** Basis voor alle launcherschermen: schaal, volledig scherm en bestanden kiezen. */
abstract class BaseActivity : Activity() {
    private var coverGameId: String? = null
    private var importFolderId: String? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(scaledContext(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Library.init(this)
        coverGameId = savedInstanceState?.getString("cover")
        importFolderId = savedInstanceState?.getString("folder")
        window.decorView.background = Backdrop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("cover", coverGameId)
        outState.putString("folder", importFolderId)
    }

    override fun onResume() {
        super.onResume()
        immersive()
        refresh()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    /** Bouwt het scherm opnieuw op uit de bibliotheek. */
    abstract fun refresh()

    fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    fun pickGameFile(folderId: String?) {
        importFolderId = folderId
        pick("*/*", REQ_IMPORT)
    }

    fun pickCover(gameId: String) {
        coverGameId = gameId
        pick("image/*", REQ_COVER)
    }

    @Suppress("DEPRECATION")
    private fun pick(type: String, code: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type)
        try {
            startActivityForResult(intent, code)
        } catch (e: ActivityNotFoundException) {
            toast("Geen bestandsbeheerder gevonden")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        Library.init(this)
        when (requestCode) {
            REQ_IMPORT -> import(uri)
            REQ_COVER -> setCover(uri)
        }
    }

    private fun import(uri: Uri) {
        val progress: Dialog = progressDialog("Game importeren…")
        val context = applicationContext
        val folderId = importFolderId
        Tasks.run({ Importer.import(context, uri) }) { result ->
            result.onSuccess { game ->
                Library.add(game, folderId)
                if (!isDestroyed) {
                    progress.dismiss()
                    toast("${game.title} toegevoegd")
                    openGame(this, game.id)
                }
            }.onFailure {
                if (!isDestroyed) {
                    progress.dismiss()
                    message("Importeren mislukt", it.message ?: "Onbekende fout")
                }
            }
        }
    }

    private fun setCover(uri: Uri) {
        val id = coverGameId ?: return
        val context = applicationContext
        Tasks.run({
            val temp = File(context.cacheDir, "cover.tmp")
            context.contentResolver.openInputStream(uri)?.use { i -> temp.outputStream().use { i.copyTo(it) } }
                ?: throw IOException("Kan de afbeelding niet openen")
            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(temp.path, options)
            if (options.outWidth <= 0 || temp.length() > 15_000_000) throw IOException("Geen geschikte afbeelding (max. 15 MB)")
            temp
        }) { result ->
            val game = Library.game(id) ?: return@run
            result.onSuccess {
                Library.dir(id).mkdirs()
                it.copyTo(Library.cover(game), overwrite = true)
                game.hasCover = true
                Library.save()
                if (!isDestroyed) refresh()
            }.onFailure { if (!isDestroyed) toast(it.message ?: "Mislukt") }
        }
    }
}

fun openGame(context: Context, id: String) =
    context.startActivity(Intent(context, GameActivity::class.java).putExtra("id", id))

fun playGame(context: Context, id: String) =
    context.startActivity(Intent(context, PlayerActivity::class.java).putExtra("id", id))
