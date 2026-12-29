package nl.joyora.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import nl.joyora.launcher.data.Game
import nl.joyora.launcher.data.Images
import nl.joyora.launcher.data.Library

const val WHITE = -1
const val DIM = 0xCCFFFFFF.toInt()
const val GLASS = 0x33FFFFFF
const val GLASS_LINE = 0x40FFFFFF
const val ACCENT = 0xFF5B4FC4.toInt()
const val INK = 0xFF1E2140.toInt()
const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/**
 * Schaalt de interface zodat het ontwerp (minimaal 730 x 405 eenheden) op elke telefoon
 * en tablet hetzelfde oogt.
 */
fun scaledContext(base: Context): Context {
    val m = base.resources.displayMetrics
    val short = minOf(m.widthPixels, m.heightPixels)
    val long = maxOf(m.widthPixels, m.heightPixels)
    val unit = minOf(short / 405f, long / 730f)
    if (unit <= 0f) return base
    val config = Configuration(base.resources.configuration)
    config.densityDpi = (unit * 160).toInt()
    config.fontScale = 1f
    return base.createConfigurationContext(config)
}

@Suppress("DEPRECATION")
fun Activity.immersive() {
    window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun rounded(context: Context, color: Int, radius: Int, line: Int = 0, lineWidth: Int = 1) =
    GradientDrawable().apply {
        setColor(color)
        setCornerRadius(context.dp(radius).toFloat())
        if (line != 0) setStroke(context.dp(lineWidth), line)
    }

/** Achtergrond met een duidelijke witte rand bij focus (controller/toetsenbord). */
fun focusable(context: Context, color: Int, radius: Int): Drawable = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), rounded(context, color, radius, WHITE, 3))
    addState(intArrayOf(android.R.attr.state_pressed), rounded(context, color or 0x55000000, radius, WHITE, 1))
    addState(intArrayOf(), rounded(context, color, radius, GLASS_LINE, 1))
}

fun View.clickable(action: () -> Unit) {
    isClickable = true
    isFocusable = true
    setOnClickListener { action() }
}

/** Kleine zoom bij focus, zoals op een console. */
fun View.zoomOnFocus(scale: Float = 1.07f) {
    setOnFocusChangeListener { v, has ->
        v.animate().scaleX(if (has) scale else 1f).scaleY(if (has) scale else 1f).setDuration(120).start()
    }
}

fun Context.label(text: CharSequence, size: Float, color: Int = WHITE, bold: Boolean = false, lines: Int = 1) =
    TextView(this).also {
        it.text = text
        it.textSize = size
        it.setTextColor(color)
        it.includeFontPadding = false
        if (bold) it.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        if (lines > 0) {
            it.maxLines = lines
            it.ellipsize = android.text.TextUtils.TruncateAt.END
        }
    }

fun Context.pill(text: String, primary: Boolean = false, action: () -> Unit): TextView =
    label(text, 14f, WHITE, true).also {
        it.gravity = Gravity.CENTER
        it.setPadding(dp(16), dp(10), dp(16), dp(10))
        it.minHeight = dp(40)
        it.background = focusable(this, if (primary) ACCENT else 0x40FFFFFF, 22)
        it.clickable(action)
    }

fun Context.row(vararg views: View) = LinearLayout(this).also { l ->
    l.setGravity(Gravity.CENTER_VERTICAL)
    views.forEach { l.addView(it) }
}

fun Context.column(vararg views: View) = LinearLayout(this).also { l ->
    l.orientation = LinearLayout.VERTICAL
    views.forEach { l.addView(it) }
}

fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

fun <T : View> T.margins(l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): T {
    val p = (layoutParams as? ViewGroup.MarginLayoutParams)
        ?: LinearLayout.LayoutParams(WRAP, WRAP)
    p.setMargins(context.dp(l), context.dp(t), context.dp(r), context.dp(b))
    layoutParams = p
    return this
}

fun <T : View> T.size(w: Int, h: Int, weight: Float = 0f): T {
    layoutParams = lp(if (w > 0) context.dp(w) else w, if (h > 0) context.dp(h) else h, weight)
    return this
}

fun View.clip(radius: Int) {
    val r = context.dp(radius).toFloat()
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, r)
    }
    clipToOutline = true
}

/** Kleurrijke placeholder met initialen voor games zonder afbeelding. */
class ArtDrawable(private val title: String, private val letters: Boolean = true) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = RectF(bounds)
        val hue = ((title.hashCode() and 0x7fffffff) % 360).toFloat()
        paint.shader = LinearGradient(b.left, b.top, b.right, b.bottom,
            Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.92f)),
            Color.HSVToColor(floatArrayOf((hue + 55) % 360, 0.75f, 0.50f)), Shader.TileMode.CLAMP)
        canvas.drawRect(b, paint)
        paint.shader = null
        paint.color = 0x22FFFFFF
        canvas.drawCircle(b.right - b.width() * 0.15f, b.top + b.height() * 0.2f, b.width() * 0.35f, paint)
        if (!letters) return
        val initials = title.split(' ').filter { it.isNotBlank() }.take(2)
            .joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase()
        paint.color = WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = minOf(b.width(), b.height()) * 0.36f
        canvas.drawText(initials, b.centerX(), b.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Afbeelding van een game. [wide] = liever de OG-afbeelding, anders liever het icoon. */
fun Context.art(game: Game, wide: Boolean, radius: Int): ImageView = ImageView(this).also { v ->
    v.scaleType = ImageView.ScaleType.CENTER_CROP
    v.setImageDrawable(ArtDrawable(game.title))
    v.clip(radius)
    val useCover = if (wide) game.hasCover || !game.hasIcon else !game.hasIcon && game.hasCover
    val has = if (useCover) game.hasCover else game.hasIcon
    if (has) Images.load(v, if (useCover) Library.cover(game) else Library.icon(game), if (wide) 700 else 256)
}

/** Vierkante gametegel met rand bij focus of selectie. */
fun Context.tile(game: Game, wide: Boolean, radius: Int, selected: Boolean = false): FrameLayout =
    FrameLayout(this).also { f ->
        val pad = dp(3)
        f.setPadding(pad, pad, pad, pad)
        f.background = StateListDrawable().apply {
            val on = rounded(this@tile, 0x66FFFFFF, radius + 3, WHITE, 3)
            addState(intArrayOf(android.R.attr.state_focused), on)
            addState(intArrayOf(android.R.attr.state_pressed), on)
            addState(intArrayOf(), if (selected) on else rounded(this@tile, 0, radius + 3))
        }
        f.addView(art(game, wide, radius), FrameLayout.LayoutParams(MATCH, MATCH))
        f.contentDescription = game.title
    }

/** Zachte verlopende achtergrond zoals in het ontwerp. */
class Backdrop : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        paint.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(0xFF8C92B8.toInt(), 0xFF7F93B0.toInt(), 0xFF59649F.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        blob(canvas, w * 0.02f, 0f, w * 0.42f, 0xFF9BA552.toInt())
        blob(canvas, w * 0.98f, h * 0.35f, w * 0.40f, 0xFFB5BC4E.toInt())
        blob(canvas, w * 0.66f, h * 1.02f, w * 0.26f, 0xFFA3AE62.toInt())
        blob(canvas, w * 0.45f, h * 0.15f, w * 0.34f, 0xFF8B80C0.toInt())
    }

    private fun blob(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        if (r <= 0) return
        paint.shader = RadialGradient(x, y, r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.OPAQUE
}
