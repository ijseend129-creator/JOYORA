package nl.joyora.launcher.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView
import java.io.File

object Images {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Laadt verkleind op de achtergrond; [view] houdt zijn placeholder tot het klaar is. */
    fun load(view: ImageView, file: File, maxPx: Int) {
        val key = "${file.path}:${file.lastModified()}:$maxPx"
        view.tag = key
        cache.get(key)?.let { view.setImageBitmap(it); return }
        Tasks.run({ decode(file, maxPx) }) { result ->
            val bitmap = result.getOrNull() ?: return@run
            cache.put(key, bitmap)
            if (view.tag == key) view.setImageBitmap(bitmap)
        }
    }

    private fun decode(file: File, maxPx: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxPx) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
