package com.n4ssd.kairolauncher.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Kairo's mark: a square of domed violet glass, the K on it. [framed], it sits sunk in three steps cut into the mat
 * ground, which a light goes round ([turn]) to show how deep they are. The glass and the steps are pictures (nodpi, on a
 * 720-unit box); the K and the lights are drawn. [tint] turns the violet to another colour; null keeps it.
 */
class GlassEmblem(private val res: Resources, private val tint: Int?, private val framed: Boolean = false) : Drawable() {
    private val accent = MarkArt.recolour(ACCENT, tint)
    private val glint = MarkArt.recolour(GLINT, tint)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** How far each step has sunk into place, the outer first, 0 (not there) to 1. */
    val sunk = floatArrayOf(1f, 1f, 1f)

    /** The glass's size about its middle, as it comes down. */
    var zoom = 1f

    /** How far the K's bar has come down and its chevron has slid into place, 0 to 1. */
    var bar = 1f
    var chevron = 1f

    /** Where the glass is: 1 in place, 0 not there; [drop] lifts it, in units of the box, to let it fall. */
    var glass = 1f
    var drop = 0f

    /** A light crossing the glass, 0 to 1; anywhere else, none. */
    var sweep = -1f

    /** Where the travelling light is on its way round, 0 to 1 from the top, clockwise. */
    var turn = 0.62f

    /** The part of the 720-unit box shown: all of it with the steps, or just the glass with its shadow. */
    private val view = if (framed) RectF(0f, 0f, 720f, 720f) else RectF(140f, 144f, 580f, 584f)

    /** The matrix from the 720-unit box to [w] x [h] pixels, for what is drawn over the mark. */
    fun place(w: Float, h: Float): Matrix =
        Matrix().apply { setRectToRect(view, RectF(0f, 0f, w, h), Matrix.ScaleToFit.CENTER) }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.concat(place(b.width().toFloat(), b.height().toFloat()))
        if (framed) drawSteps(canvas)
        if (glass > 0f) {
            canvas.save()
            canvas.translate(0f, -drop)
            canvas.scale(zoom, zoom, CX, CY)
            paint.alpha = (glass.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(MarkArt.layer(res, R.drawable.mark_glass, tint), null, BOX, paint)
            drawShine(canvas, glass)
            drawK(canvas)
            drawSweep(canvas)
            canvas.restore()
        }
        paint.alpha = 255
        canvas.restore()
    }

    /** The glass with its K, as one picture of [size] pixels on the same box: what the shards are cut from. */
    fun picture(size: Int): Bitmap {
        val side = size.coerceAtLeast(1)
        // Halved down to near its size first: shrunk in one go, the rim would break up.
        var art = MarkArt.layer(res, R.drawable.mark_glass, tint)
        val wanted = (side * 720f / view.width()).roundToInt()
        while (art.width / 2 >= wanted) art = Bitmap.createScaledBitmap(art, art.width / 2, art.height / 2, true)
        return Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            c.concat(place(side.toFloat(), side.toFloat()))
            paint.alpha = 255
            c.drawBitmap(art, null, BOX, paint)
            drawShine(c, 1f)
            drawK(c)
        }
    }

    private fun rrect(r: RectF, radius: Float) = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }

    /** A glow round ([x], [y]): [colors] at [stops] of the way out to [r]. */
    private fun glow(x: Float, y: Float, r: Float, colors: IntArray, stops: FloatArray) =
        RadialGradient(x, y, r, colors, stops, Shader.TileMode.CLAMP)

    /** The travelling light's place [out] units from the middle, on a rounded square like the steps'. */
    private fun at(out: Float): Pair<Float, Float> {
        val angle = turn * 2f * PI.toFloat() - PI.toFloat() / 2f
        val x = cos(angle)
        val y = sin(angle)
        val square = (abs(x).pow(6) + abs(y).pow(6)).pow(-1f / 6f)
        return 360f + x * square * out to 360f + y * square * out
    }

    private val light = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val pool by lazy {
        glow(0f, 0f, 170f, intArrayOf(alphaOf(blend(accent, glint, 0.5f), 0.6f), alphaOf(accent, 0.22f), alphaOf(accent, 0f)), floatArrayOf(0f, 0.45f, 1f))
    }
    private val edge by lazy {
        glow(0f, 0f, 190f, intArrayOf(alphaOf(Color.WHITE, 0.95f), alphaOf(glint, 0.6f), alphaOf(glint, 0f)), floatArrayOf(0f, 0.35f, 1f))
    }
    private val spot by lazy {
        glow(0f, 0f, 130f, intArrayOf(alphaOf(Color.WHITE, 0.6f), alphaOf(Color.WHITE, 0f)), floatArrayOf(0f, 1f))
    }
    private val moved = Matrix()
    private val between by lazy {
        Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addPath(rrect(STEPS[0], ROUND[0]))
            addPath(rrect(GLASS, GLASS_ROUND))
        }
    }
    private val stepShapes by lazy { STEPS.indices.map { rrect(STEPS[it], ROUND[it]) } }
    private val gem by lazy { rrect(GLASS, GLASS_ROUND) }

    private fun moveTo(shader: Shader, place: Pair<Float, Float>): Shader {
        moved.setTranslate(place.first, place.second)
        shader.setLocalMatrix(moved)
        return shader
    }

    /** The three steps as they sink into place, and the light going round them. */
    private fun drawSteps(canvas: Canvas) {
        LAYERS.forEachIndexed { i, layer ->
            val f = sunk[i]
            if (f <= 0f) return@forEachIndexed
            canvas.save()
            val grow = 1f + (1f - f) * 0.22f
            canvas.scale(grow, grow, 360f, 360f)
            paint.alpha = ((f * 1.4f).coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(MarkArt.layer(res, layer, tint), null, BOX, paint)
            canvas.restore()
        }
        val strength = sunk.min().coerceIn(0f, 1f)
        if (strength <= 0f) return
        light.style = Paint.Style.FILL
        light.color = alphaOf(Color.WHITE, strength)
        light.xfermode = add
        light.shader = null
        light.shader = moveTo(pool, at(240f))
        canvas.drawPath(between, light)
        light.xfermode = null
        light.style = Paint.Style.STROKE
        light.strokeWidth = 3.5f
        STEPS.forEachIndexed { i, step ->
            light.shader = null
            light.shader = moveTo(edge, at(step.width() / 2f))
            canvas.drawPath(stepShapes[i], light)
        }
    }

    /** The travelling light caught on the glass's rim. */
    private fun drawShine(c: Canvas, strength: Float) {
        c.save()
        c.clipPath(gem)
        light.style = Paint.Style.STROKE
        light.xfermode = add
        light.shader = null
        light.shader = moveTo(spot, at(GLASS.width() / 2f))
        light.strokeWidth = 12f
        light.color = alphaOf(Color.WHITE, strength.coerceIn(0f, 1f))
        c.drawPath(gem, light)
        light.strokeWidth = 26f
        light.color = alphaOf(Color.WHITE, strength.coerceIn(0f, 1f) * 0.3f)
        c.drawPath(gem, light)
        light.xfermode = null
        c.restore()
    }

    /** The K's two parts: the bar comes down from its top, the chevron opens from its point. */
    private fun drawK(c: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (bar > 0f) {
            val stem = Path()
            stem.addRoundRect(
                246f, 238.3f, 316.5f, 238.3f + 250f * bar.coerceAtMost(1f),
                floatArrayOf(15.8f, 15.8f, 0f, 0f, 0f, 0f, 15.8f, 15.8f), Path.Direction.CW,
            )
            p.color = alphaOf(INK, minOf(1f, bar * 3))
            c.drawPath(stem, p)
        }
        if (chevron > 0f) {
            val arms = Path()
            val shift = (1f - chevron) * 47f
            listOf(429.9f to 249.5f, 476.1f to 249.5f, 375.8f to 357f, 476.1f to 464.5f, 429.9f to 464.5f, 329f to 357f)
                .forEachIndexed { i, (x, y) -> if (i == 0) arms.moveTo(x + shift, y) else arms.lineTo(x + shift, y) }
            arms.close()
            p.color = alphaOf(INK, chevron.coerceAtMost(1f))
            c.drawPath(arms, p)
        }
    }

    private fun drawSweep(c: Canvas) {
        if (sweep <= 0f || sweep >= 1f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val x = 100f + 520f * sweep
        p.shader =
            LinearGradient(
                x - 80f, 0f, x + 80f, 80f,
                intArrayOf(0x00FFFFFF, 0x8CFFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP,
            )
        c.drawRoundRect(GLASS, GLASS_ROUND, GLASS_ROUND, p)
    }

    private fun alphaOf(color: Int, a: Float) = color and 0xFFFFFF or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

    override fun getIntrinsicWidth() = -1

    override fun getIntrinsicHeight() = -1

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        /** The glass on the 720-unit box, and how round its corners are. */
        val GLASS = RectF(164f, 171f, 556f, 558f)
        const val GLASS_ROUND = 62f

        private const val CX = 360f
        private const val CY = 364.5f
        private val BOX = RectF(0f, 0f, 720f, 720f)

        /** The three steps and how round their corners are, the outer first. */
        private val STEPS = listOf(RectF(80f, 74f, 640f, 646f), RectF(124f, 123.5f, 596f, 598.5f), RectF(159f, 164f, 560f, 575f))
        private val ROUND = floatArrayOf(87f, 66f, 50f)
        private val LAYERS = intArrayOf(R.drawable.mark_step1, R.drawable.mark_step2, R.drawable.mark_step3)

        /** The violet's own light and highlight, and the K's white. */
        private const val ACCENT = 0xFF6A54E6.toInt()
        private const val GLINT = 0xFFC8BEFF.toInt()
        private const val INK = 0xFFFCFCFE.toInt()
    }
}

/** The mark's pictures, turned to the colour asked for and kept. */
private object MarkArt {
    /** The hue the pictures are painted in (#3C2CC0). */
    private const val VIOLET_HUE = 246.5f
    private val kept = LruCache<String, Bitmap>(8)

    fun layer(res: Resources, id: Int, tint: Int?): Bitmap {
        val key = "$id/$tint"
        kept.get(key)?.let { return it }
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inMutable = true
        }
        val art = BitmapFactory.decodeResource(res, id, options)
        if (tint != null) {
            val w = art.width
            val pixels = IntArray(w * art.height)
            art.getPixels(pixels, 0, w, 0, 0, w, art.height)
            var last = 0
            var turned = 0
            for (i in pixels.indices) {
                val c = pixels[i]
                if (c ushr 24 == 0) continue
                if (c != last) {
                    last = c
                    turned = recolour(c, tint)
                }
                pixels[i] = turned
            }
            art.setPixels(pixels, 0, w, 0, 0, w, art.height)
        }
        art.setHasMipMap(true)
        kept.put(key, art)
        return art
    }

    private val hsv = FloatArray(3)

    private fun light(r: Float, g: Float, b: Float) = 0.299f * r + 0.587f * g + 0.114f * b

    /**
     * [color] with its violet turned to [tint]'s hue, as light to the eye as before. Greys and the near-grey of the
     * steps stay; a pale [tint] pales the glass.
     */
    @Synchronized
    fun recolour(color: Int, tint: Int?): Int {
        if (tint == null) return color
        Color.colorToHSV(tint, hsv)
        val hue = hsv[0]
        val strength = if (hsv[1] > 0.45f) 1f else maxOf(hsv[1] / 0.6f, 0.12f)
        Color.colorToHSV(color, hsv)
        val share = ((hsv[1] - 0.25f) / 0.15f).coerceIn(0f, 1f)
        if (share == 0f) return color
        hsv[0] = (hsv[0] + hue - VIOLET_HUE + 720f) % 360f
        hsv[1] = minOf(1f, hsv[1] * strength)
        val turned = Color.HSVToColor(hsv)
        val r = Color.red(color).toFloat()
        val g = Color.green(color).toFloat()
        val b = Color.blue(color).toFloat()
        var nr = Color.red(turned).toFloat()
        var ng = Color.green(turned).toFloat()
        var nb = Color.blue(turned).toFloat()
        val k = (light(r, g, b) / maxOf(1f, light(nr, ng, nb))).pow(0.55f)
        nr = minOf(255f, nr * k)
        ng = minOf(255f, ng * k)
        nb = minOf(255f, nb * k)
        fun mix(a: Float, z: Float) = (a + (z - a) * share).roundToInt()
        return Color.argb(Color.alpha(color), mix(r, nr), mix(g, ng), mix(b, nb))
    }
}

/** The colour the mark is set to wear: null for its own violet. */
/** A mark colour's value as the colour its dot shows. */
fun KairoActivity.markDot(value: String): Int =
    when (value) {
        "violet" -> 0xFF5A45D8.toInt()
        "theme" -> litAccent(m3.signal)
        else -> runCatching { Color.parseColor(value) }.getOrDefault(m3.raised)
    }

fun KairoActivity.markTint(): Int? =
    when (val v = looks.str("markColor")) {
        "violet" -> null
        "theme" -> litAccent(m3.signal)
        else -> runCatching { Color.parseColor(v) }.getOrNull()
    }

/** The mark alone, as an icon of [size] dp. */
fun KairoActivity.glassMark(size: Int): Drawable =
    android.graphics.drawable.BitmapDrawable(resources, GlassEmblem(resources, markTint()).picture((size * dp).roundToInt()))

/** The theme colour [color] full and lively: the dark look's accent is too pale for something lit. */
fun litAccent(color: Int): Int {
    val hsv = FloatArray(3)
    Color.colorToHSV(color, hsv)
    val hue = hsv[0]
    if (hsv[1] < 0.08f) return SLATE
    if (hue in 200f..250f) return BLUE
    val near = FloatArray(3)
    for (theme in THEMES) {
        Color.colorToHSV(theme, near)
        if (abs((near[0] - hue + 540f) % 360f - 180f) <= 9f) return theme
    }
    return Color.HSVToColor(floatArrayOf(hue, maxOf(hsv[1], 0.69f), 0.94f))
}

/** A blue for every blue, pale wallpaper ones too, a slate for a grey, and the theme colours of the nearest hue. */
private const val BLUE = 0xFF4A5CF0.toInt()
private const val SLATE = 0xFF7F8EE9.toInt()
private val THEMES =
    intArrayOf(0xFF12B39A.toInt(), 0xFFF7582A.toInt(), 0xFF6853BA.toInt(), 0xFF00B17A.toInt(), 0xFFE94450.toInt())
