package com.n4ssd.kairolauncher.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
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
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import com.n4ssd.kairolauncher.KairoActivity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Kairo's mark, "Nuit": a square of near-black domed glass lit from below in the theme's colour, the K on it. [framed], it
 * sits sunk in three steps cut into black, which a light goes round ([turn]) to show how deep they are. Everything is laid
 * out in a 720-unit box; the glass is the square from (132, 134) to (590, 586).
 */
class GlassEmblem(theme: Int, private val framed: Boolean = false) : Drawable() {
    private val tones = tonesOf(theme)
    private val ground = tones[0]
    private val accent = tones[1]
    private val glint = tones[2]
    private var tiles: Bitmap? = null
    private var spill: Bitmap? = null
    private var frames: List<Bitmap> = emptyList()
    private var side = 0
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

    /** The part of the 720-unit box shown: all of it with the steps and their halo, or just the glass with its shadow. */
    private val view = if (framed) RectF(0f, 0f, 720f, 720f) else RectF(114f, 118f, 608f, 612f)

    /** The matrix from the 720-unit box to [w] x [h] pixels, for what is drawn over the mark. */
    fun place(w: Float, h: Float): Matrix =
        Matrix().apply { setRectToRect(view, RectF(0f, 0f, w, h), Matrix.ScaleToFit.CENTER) }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        render(minOf(b.width(), b.height()))
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.concat(place(b.width().toFloat(), b.height().toFloat()))
        if (framed) drawSteps(canvas)
        if (glass > 0f) {
            canvas.save()
            canvas.translate(0f, -drop)
            canvas.scale(zoom, zoom, CX, CY)
            paint.alpha = (glass.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(tiles!!, null, view, paint)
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
        render(size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            c.concat(place(size.toFloat(), size.toFloat()))
            paint.alpha = 255
            c.drawBitmap(tiles!!, null, view, paint)
            drawShine(c, 1f)
            drawK(c)
        }
    }

    private fun render(size: Int) {
        if (size == side && tiles != null) return
        side = size.coerceAtLeast(1)
        fun layer(paintIt: (Canvas) -> Unit) =
            Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
                val c = Canvas(it)
                c.scale(side / view.width(), side / view.height())
                c.translate(-view.left, -view.top)
                paintIt(c)
            }
        tiles = layer(::drawGlass)
        spill = if (framed) layer(::drawSpill) else null
        frames = if (!framed) emptyList() else STEPS.indices.map { i -> layer { drawStep(it, i) } }
    }

    private fun rrect(l: Float, t: Float, r: Float, b: Float, radius: Float) =
        Path().apply { addRoundRect(l, t, r, b, radius, radius, Path.Direction.CW) }

    private fun step(i: Int) = STEPS[i].let { (m, r) -> rrect(m, m, 720f - m, 720f - m, r) }

    private fun glassShape() = rrect(132f, 134f, 590f, 586f, 82f)

    /** A blur of [sigma] units of the box: mask filters follow the canvas's scale. */
    private fun soft(sigma: Float) = BlurMaskFilter(sigma / 0.57735f, BlurMaskFilter.Blur.NORMAL)

    /** A glow round ([x], [y]): [colors] at [stops] of the way out to [r]. */
    private fun glow(x: Float, y: Float, r: Float, colors: IntArray, stops: FloatArray) =
        RadialGradient(x, y, r, colors, stops, Shader.TileMode.CLAMP)

    private fun down(colors: IntArray, stops: FloatArray?, top: Float = 134f, bottom: Float = 586f) =
        LinearGradient(0f, top, 0f, bottom, colors, stops, Shader.TileMode.CLAMP)

    /** The theme's halo on the black round the steps. */
    private fun drawSpill(c: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader =
            glow(
                361f, 375f, 358f,
                intArrayOf(alphaOf(accent, 0.75f), alphaOf(accent, 0.75f), alphaOf(accent, 0.3f), alphaOf(accent, 0f)),
                floatArrayOf(0f, 0.335f, 0.7f, 1f),
            )
        c.drawRect(0f, 0f, 720f, 720f, p)
    }

    /** One step, the outer first: black, lit from inside, shaded under its upper edge and lit on its lower lip. */
    private fun drawStep(c: Canvas, i: Int) {
        val (m, radius) = STEPS[i]
        val shape = step(i)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.BLACK
        c.drawPath(shape, p)
        val reach = floatArrayOf(360f, 330f, 300f)[i]
        val from = 150f / reach
        val near = alphaOf(accent, floatArrayOf(0.34f, 0.55f, 0.85f)[i])
        p.shader =
            glow(
                361f, 380f, reach,
                intArrayOf(near, near, alphaOf(ground, floatArrayOf(0.45f, 0.7f, 0.9f)[i]), alphaOf(ground, floatArrayOf(0.12f, 0.2f, 0.3f)[i])),
                floatArrayOf(0f, from, from + 0.6f * (1f - from), 1f),
            )
        c.drawPath(shape, p)
        p.shader = null
        c.save()
        c.clipPath(shape)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 36f
        p.color = alphaOf(Color.BLACK, 0.92f)
        p.maskFilter = soft(16f)
        c.drawPath(rrect(m, m + 10f, 720f - m, 720f - m + 46f, radius), p)
        p.maskFilter = null
        c.restore()
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3.6f
        p.color = Color.WHITE
        p.shader =
            down(
                intArrayOf(alphaOf(Color.BLACK, 0.6f), alphaOf(glint, 0f), alphaOf(glint, floatArrayOf(0.55f, 0.78f, 1f)[i])),
                floatArrayOf(0f, 0.42f, 1f),
                m,
                720f - m,
            )
        c.drawPath(shape, p)
    }

    /** The travelling light's place [out] units from the middle, on a rounded square like the steps'. */
    private fun at(out: Float): Pair<Float, Float> {
        val angle = turn * 2f * PI.toFloat() - PI.toFloat() / 2f
        val x = cos(angle)
        val y = sin(angle)
        val square = (abs(x).pow(6) + abs(y).pow(6)).pow(-1f / 6f)
        return 361f + x * square * out to 362f + y * square * out
    }

    private val light = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val pool by lazy {
        glow(0f, 0f, 190f, intArrayOf(alphaOf(blend(accent, glint, 0.5f), 0.75f), alphaOf(accent, 0.28f), alphaOf(accent, 0f)), floatArrayOf(0f, 0.45f, 1f))
    }
    private val edge by lazy {
        glow(0f, 0f, 200f, intArrayOf(alphaOf(Color.WHITE, 0.95f), alphaOf(glint, 0.6f), alphaOf(glint, 0f)), floatArrayOf(0f, 0.35f, 1f))
    }
    private val spot by lazy {
        glow(0f, 0f, 150f, intArrayOf(alphaOf(Color.WHITE, 0.7f), alphaOf(Color.WHITE, 0f)), floatArrayOf(0f, 1f))
    }
    private val moved = Matrix()
    private val between by lazy {
        Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRoundRect(40f, 40f, 680f, 680f, 128f, 128f, Path.Direction.CW)
            addRoundRect(132f, 134f, 590f, 586f, 82f, 82f, Path.Direction.CW)
        }
    }
    private val stepShapes by lazy { STEPS.indices.map(::step) }
    private val gem by lazy { glassShape() }

    private fun moveTo(shader: Shader, place: Pair<Float, Float>): Shader {
        moved.setTranslate(place.first, place.second)
        shader.setLocalMatrix(moved)
        return shader
    }

    /** The halo, the three steps as they sink into place, and the light going round them. */
    private fun drawSteps(canvas: Canvas) {
        paint.alpha = (sunk[0].coerceIn(0f, 1f) * 255).roundToInt()
        canvas.drawBitmap(spill!!, null, view, paint)
        frames.forEachIndexed { i, frame ->
            val f = sunk[i]
            if (f <= 0f) return@forEachIndexed
            canvas.save()
            val grow = 1f + (1f - f) * 0.22f
            canvas.scale(grow, grow, CX, CY)
            paint.alpha = ((f * 1.4f).coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(frame, null, view, paint)
            canvas.restore()
        }
        val strength = sunk.min().coerceIn(0f, 1f)
        if (strength <= 0f) return
        light.style = Paint.Style.FILL
        light.color = alphaOf(Color.WHITE, strength)
        light.xfermode = add
        light.shader = null
        light.shader = moveTo(pool, at(268f))
        canvas.drawPath(between, light)
        light.xfermode = null
        light.style = Paint.Style.STROKE
        light.strokeWidth = 4.5f
        STEPS.forEachIndexed { i, (m, _) ->
            light.shader = null
            light.shader = moveTo(edge, at(360f - m))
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
        light.shader = moveTo(spot, at(226f))
        light.strokeWidth = 14f
        light.color = alphaOf(Color.WHITE, strength.coerceIn(0f, 1f))
        c.drawPath(gem, light)
        light.strokeWidth = 30f
        light.color = alphaOf(Color.WHITE, strength.coerceIn(0f, 1f) * 0.35f)
        c.drawPath(gem, light)
        light.xfermode = null
        c.restore()
    }

    private fun drawGlass(c: Canvas) {
        val shape = glassShape()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = alphaOf(blend(accent, Color.BLACK, 0.45f), 0.9f)
        p.maskFilter = soft(if (framed) 26f else 10f)
        c.drawRoundRect(138f, 170f, 582f, 612f, 72f, 72f, p)
        p.maskFilter = null
        p.color = Color.WHITE
        p.shader =
            down(
                intArrayOf(blend(ground, Color.BLACK, 0.82f), blend(ground, Color.BLACK, 0.5f), blend(accent, Color.BLACK, 0.08f)),
                floatArrayOf(0f, 0.55f, 1f),
            )
        c.drawPath(shape, p)
        c.save()
        c.clipPath(shape)
        val dusk = Color.argb(128, 0, 0, 6)
        p.shader = glow(361f, 300f, 300f, intArrayOf(dusk, dusk, Color.argb(0, 0, 0, 6)), floatArrayOf(0f, 0.067f, 1f))
        c.drawRect(132f, 134f, 590f, 586f, p)
        val warm = blend(accent, glint, 0.35f)
        p.shader = glow(361f, 610f, 250f, intArrayOf(alphaOf(warm, 0.9f), alphaOf(warm, 0.9f), alphaOf(accent, 0f)), floatArrayOf(0f, 0.04f, 1f))
        c.drawRect(132f, 134f, 590f, 586f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.color = alphaOf(accent, 0.6f)
        p.strokeWidth = 40f
        p.maskFilter = soft(18f)
        c.drawPath(shape, p)
        // Iridescent light in lobes round the rim.
        p.color = Color.WHITE
        p.shader = SweepGradient(361f, 360f, lobes(), LOBE_STOPS)
        p.strokeWidth = 30f
        p.maskFilter = soft(9f)
        c.drawPath(rrect(143f, 145f, 579f, 575f, 72f), p)
        p.strokeWidth = 7f
        p.maskFilter = soft(1.5f)
        c.drawPath(rrect(139f, 141f, 583f, 579f, 76f), p)
        p.strokeWidth = 3f
        p.maskFilter = soft(2f)
        p.shader =
            down(intArrayOf(alphaOf(Color.WHITE, 0.5f), alphaOf(Color.WHITE, 0.08f), alphaOf(Color.WHITE, 0.4f)), null)
        c.drawPath(rrect(162f, 164f, 560f, 556f, 58f), p)
        p.shader = null
        // The glints: the bright corner, the long line along the top and the opposite corner.
        p.strokeCap = Paint.Cap.ROUND
        p.color = alphaOf(Color.WHITE, 0.95f)
        p.strokeWidth = 17f
        p.maskFilter = soft(6f)
        c.drawPath(
            Path().apply {
                moveTo(154f, 268f)
                arcTo(154f, 156f, 274f, 276f, 180f, 90f, false)
                lineTo(268f, 156f)
            },
            p,
        )
        p.color = alphaOf(Color.WHITE, 0.4f)
        p.strokeWidth = 7f
        p.maskFilter = soft(5f)
        c.drawLine(230f, 152f, 505f, 152f, p)
        p.color = alphaOf(Color.WHITE, 0.75f)
        p.strokeWidth = 8f
        p.maskFilter = soft(4f)
        c.drawPath(
            Path().apply {
                moveTo(566f, 520f)
                arcTo(474f, 472f, 566f, 564f, 0f, 90f, false)
            },
            p,
        )
        p.maskFilter = null
        p.strokeCap = Paint.Cap.BUTT
        c.restore()
        p.strokeWidth = 2.6f
        p.color = Color.WHITE
        p.shader =
            down(intArrayOf(alphaOf(Color.WHITE, 0.9f), alphaOf(glint, 0.6f), alphaOf(Color.WHITE, 0.75f)), floatArrayOf(0f, 0.45f, 1f))
        c.drawPath(rrect(133.5f, 135.5f, 588.5f, 584.5f, 81f), p)
    }

    /** The lobes' colours all round, from three o'clock clockwise; clear stops keep their neighbour's hue. */
    private fun lobes(): IntArray {
        val noAccent = alphaOf(accent, 0f)
        val noGlint = alphaOf(glint, 0f)
        return intArrayOf(
            noGlint, glint, accent, noAccent, noAccent, accent, glint, noGlint, noAccent, accent,
            blend(accent, Color.WHITE, 0.35f), glint, noGlint,
        )
    }

    /** The K's two parts: the bar comes down from its top, the chevron opens from its point. */
    private fun drawK(c: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun both(path: Path, alpha: Float) {
            p.color = alphaOf(Color.rgb(0, 0, 12), 0.7f * alpha)
            p.maskFilter = soft(6f)
            c.save()
            c.translate(0f, 10f)
            c.drawPath(path, p)
            c.restore()
            p.maskFilter = null
            p.color = alphaOf(Color.WHITE, alpha)
            c.drawPath(path, p)
        }
        if (bar > 0f) {
            val stem = Path()
            stem.addRoundRect(
                222f, 210f, 307f, 210f + 304f * bar.coerceAtMost(1f),
                floatArrayOf(17f, 17f, 0f, 0f, 0f, 0f, 17f, 17f), Path.Direction.CW,
            )
            both(stem, minOf(1f, bar * 3))
        }
        if (chevron > 0f) {
            val arms = Path()
            val shift = (1f - chevron) * 55f
            listOf(450f to 227f, 508f to 227f, 388f to 355f, 508f to 483f, 450f to 483f, 328f to 355f)
                .forEachIndexed { i, (x, y) -> if (i == 0) arms.moveTo(x + shift, y) else arms.lineTo(x + shift, y) }
            arms.close()
            both(arms, chevron.coerceAtMost(1f))
        }
    }

    private fun drawSweep(c: Canvas) {
        if (sweep <= 0f || sweep >= 1f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val x = 60f + 600f * sweep
        p.shader =
            LinearGradient(
                x - 90f, 0f, x + 90f, 90f,
                intArrayOf(0x00FFFFFF, 0x8CFFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP,
            )
        c.drawRoundRect(132f, 134f, 590f, 586f, 82f, 82f, p)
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

    private companion object {
        /** The middle of the glass. */
        const val CX = 361f
        const val CY = 360f

        /** How far in each step is cut and how round its corners are, the outer first. */
        val STEPS = listOf(40f to 128f, 92f to 108f, 122f to 92f)
        val LOBE_STOPS = floatArrayOf(0f, 0.10f, 0.17f, 0.25f, 0.33f, 0.40f, 0.50f, 0.58f, 0.66f, 0.75f, 0.83f, 0.90f, 1f)
    }
}

/** The themes of the mark: ground, accent and glint. */
private val BLUE = intArrayOf(0xFF1D2470.toInt(), 0xFF4A5CF0.toInt(), 0xFFA9B4FF.toInt())
private val SLATE = intArrayOf(0xFF484952.toInt(), 0xFF7F8EE9.toInt(), 0xFF9798A1.toInt())
private val THEMES =
    listOf(
        intArrayOf(0xFF0F4640.toInt(), 0xFF12B39A.toInt(), 0xFF7DF0DA.toInt()),
        intArrayOf(0xFF50362C.toInt(), 0xFFF7582A.toInt(), 0xFFFDA288.toInt()),
        intArrayOf(0xFF3E3B77.toInt(), 0xFF6853BA.toInt(), 0xFFACA0EB.toInt()),
        intArrayOf(0xFF244F45.toInt(), 0xFF00B17A.toInt(), 0xFF61BE95.toInt()),
        intArrayOf(0xFF562D35.toInt(), 0xFFE94450.toInt(), 0xFFFF9299.toInt()),
    )

/** The theme colour [color] as the mark shows it: full and lively where the theme's own is pale. */
fun markAccent(color: Int): Int = tonesOf(color)[1]

/**
 * The mark's ground, accent and glint for the theme colour [color]: blue for every blue, pale wallpaper ones too, slate
 * for a grey, the theme of the nearest hue, else one built the same way from that hue.
 */
private fun tonesOf(color: Int): IntArray {
    val hsv = FloatArray(3)
    Color.colorToHSV(color, hsv)
    val hue = hsv[0]
    if (hsv[1] < 0.08f) return SLATE
    if (hue in 200f..250f) return BLUE
    val near = FloatArray(3)
    for (theme in THEMES) {
        Color.colorToHSV(theme[1], near)
        if (abs((near[0] - hue + 540f) % 360f - 180f) <= 9f) return theme
    }
    val accent = Color.HSVToColor(floatArrayOf(hue, maxOf(hsv[1], 0.69f), 0.94f))
    return intArrayOf(blend(accent, Color.BLACK, 0.58f), accent, blend(accent, Color.WHITE, 0.5f))
}

/** The mark alone, as an icon of [size] dp. */
fun KairoActivity.glassMark(size: Int): Drawable =
    android.graphics.drawable.BitmapDrawable(resources, GlassEmblem(m3.signal).picture((size * dp).roundToInt()))
