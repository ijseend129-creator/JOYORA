package nl.joyora.launcher.ui

import android.content.Context
import android.graphics.*
import android.view.View

enum class Icon { USER, LIBRARY, PLUS, UPLOAD, HEART, GEAR, POWER, GRID, UP, DOWN, BACK, PLAY, WIFI, PAD, MENU }

/** Lijnicoontjes op een raster van 24x24, zodat er geen afbeeldingen nodig zijn. */
class IconView(context: Context, private val icon: Icon, private val color: Int = WHITE) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        c.translate((width - 24 * s) / 2, (height - 24 * s) / 2)
        c.scale(s, s)
        p.color = color
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        fun line(vararg v: Float) {
            val path = Path()
            path.moveTo(v[0], v[1])
            var i = 2
            while (i < v.size) { path.lineTo(v[i], v[i + 1]); i += 2 }
            c.drawPath(path, p)
        }
        fun box(l: Float, t: Float, r: Float, b: Float, rad: Float = 2f) = c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
        fun fill() { p.style = Paint.Style.FILL }
        when (icon) {
            Icon.USER -> { c.drawCircle(12f, 8f, 4f, p); c.drawArc(RectF(4f, 14f, 20f, 28f), 180f, 180f, false, p) }
            Icon.LIBRARY -> { box(3f, 4f, 21f, 20f); line(3f, 10f, 21f, 10f); line(7f, 15f, 12f, 15f) }
            Icon.PLUS -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Icon.UPLOAD -> { line(12f, 15f, 12f, 4f); line(7f, 9f, 12f, 4f, 17f, 9f); line(4f, 15f, 4f, 20f, 20f, 20f, 20f, 15f) }
            Icon.HEART -> {
                val h = Path()
                h.moveTo(12f, 20f)
                h.cubicTo(1f, 13f, 3f, 4f, 8f, 4f); h.cubicTo(10f, 4f, 12f, 6f, 12f, 7.5f)
                h.cubicTo(12f, 6f, 14f, 4f, 16f, 4f); h.cubicTo(21f, 4f, 23f, 13f, 12f, 20f)
                c.drawPath(h, p)
            }
            Icon.GEAR -> {
                c.drawCircle(12f, 12f, 6f, p); c.drawCircle(12f, 12f, 1.5f, p)
                for (i in 0 until 8) { c.save(); c.rotate(i * 45f, 12f, 12f); line(12f, 2.5f, 12f, 5.5f); c.restore() }
            }
            Icon.POWER -> { c.drawArc(RectF(4f, 4f, 20f, 20f), -55f, 290f, false, p); line(12f, 2f, 12f, 11f) }
            Icon.GRID -> { fill(); box(3f, 3f, 11f, 11f); box(13f, 3f, 21f, 11f); box(3f, 13f, 11f, 21f); box(13f, 13f, 21f, 21f) }
            Icon.UP -> { fill(); line(12f, 7f, 20f, 17f, 4f, 17f, 12f, 7f) }
            Icon.DOWN -> { fill(); line(12f, 17f, 4f, 7f, 20f, 7f, 12f, 17f) }
            Icon.BACK -> line(15f, 5f, 8f, 12f, 15f, 19f)
            Icon.PLAY -> { fill(); line(7f, 4f, 20f, 12f, 7f, 20f, 7f, 4f) }
            Icon.WIFI -> {
                c.drawArc(RectF(1f, 5f, 23f, 27f), 225f, 90f, false, p)
                c.drawArc(RectF(6f, 10f, 18f, 22f), 225f, 90f, false, p)
                fill(); c.drawCircle(12f, 17f, 1.8f, p)
            }
            Icon.PAD -> { box(1f, 6f, 23f, 18f, 3f); line(6f, 6f, 6f, 18f); line(18f, 6f, 18f, 18f) }
            Icon.MENU -> { line(5f, 7f, 19f, 7f); line(5f, 12f, 19f, 12f); line(5f, 17f, 19f, 17f) }
        }
    }
}

class BatteryView(context: Context, private val level: Int) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val u = width / 24f
        val h = height.toFloat()
        p.color = WHITE
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f * u
        c.drawRoundRect(RectF(u, u, 21 * u, h - u), 2 * u, 2 * u, p)
        p.style = Paint.Style.FILL
        c.drawRect(3.2f * u, 3.2f * u, 3.2f * u + 15.6f * u * level.coerceIn(0, 100) / 100f, h - 3.2f * u, p)
        c.drawRect(21.5f * u, h * 0.3f, 23 * u, h * 0.7f, p)
    }
}

fun Context.iconButton(icon: Icon, description: String, sizeDp: Int = 40, color: Int = 0x33FFFFFF, action: () -> Unit) =
    android.widget.FrameLayout(this).also { f ->
        f.background = focusable(this, color, sizeDp / 2)
        f.contentDescription = description
        f.addView(IconView(this, icon), android.widget.FrameLayout.LayoutParams(
            dp(sizeDp * 11 / 20), dp(sizeDp * 11 / 20), android.view.Gravity.CENTER))
        f.clickable(action)
        f.size(sizeDp, sizeDp)
    }
