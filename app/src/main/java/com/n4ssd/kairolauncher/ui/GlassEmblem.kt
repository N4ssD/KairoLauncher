package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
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
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.icons.outlinePath
import com.n4ssd.kairolauncher.icons.shapeOutline
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the mark is made of: a satin face, domed glass, or a face lit from inside. */
enum class MarkStyle { MAT, GLASS, OLED }

/** The six colours the mark comes in: their light, their highlight, and the ground's own name for them. */
enum class MarkColor(val light: Int, val glint: Int, val label: Int) {
    VIOLET(0xFF7B52F0.toInt(), 0xFFCBB8FF.toInt(), R.string.mark_violet),
    JADE(0xFF17C683.toInt(), 0xFFB4F7D9.toInt(), R.string.mark_jade),
    ROUGE(0xFFE8333C.toInt(), 0xFFFFB0B4.toInt(), R.string.mark_rouge),
    CORAIL(0xFFF4673A.toInt(), 0xFFFFC5AC.toInt(), R.string.mark_coral),
    ARDOISE(0xFF4E95D6.toInt(), 0xFFC2E2FF.toInt(), R.string.mark_slate),
    TAUPE(0xFFB39477.toInt(), 0xFFF2DFC9.toInt(), R.string.mark_taupe);

    val value get() = name.lowercase()

    companion object {
        /** The colour a setting's value names; violet, Kairo's own, for anything else. */
        fun of(value: String) = entries.firstOrNull { it.value == value } ?: VIOLET
    }
}

/**
 * Kairo's mark: a square of coloured [style] with the K on it. [framed], it sits sunk in a plate cut into the ground.
 * The plate and the square are the reference pictures, one for each style and colour (nodpi), by [day] in a light
 * plate; the K and the lights are drawn. Matte and glass have a light going round ([turn]); OLED [pulses], its light
 * breathing ([breath]).
 */
class GlassEmblem(
    private val res: Resources,
    private val style: MarkStyle,
    val color: MarkColor,
    private val framed: Boolean = false,
    val pulses: Boolean = false,
    val day: Boolean = false,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** A light goes round the matte and the glass; the OLED's own light only breathes. */
    val travels = style != MarkStyle.OLED

    /** How bright the OLED's light is now, 0 (at its lowest) to 1. */
    var breath = 1f

    /** How far each ring of the plate has sunk into place, the outer first, 0 (not there) to 1. */
    val sunk = floatArrayOf(1f, 1f)

    /** The glass's size about its middle, as it comes down. */
    var zoom = 1f

    /** How far the K's bar has come down and its chevron has slid into place, 0 to 1. */
    var bar = 1f
    var chevron = 1f

    /** How much of the glass is there: 1 in place, 0 none. */
    var glass = 1f

    /** What the glass stands on, seen when it is gone. */
    val floor by lazy { if (day) 0xFFD7D9E3.toInt() else art.getPixel(186, 327) }

    /** A light crossing the glass, 0 to 1; anywhere else, none. */
    var sweep = -1f

    /** Where the travelling light is on its way round, 0 to 1 from the top, clockwise. */
    var turn = 0.62f

    /** The part of the picture shown: the whole plate, or just the square with its shadow. */
    private val view = if (framed) RectF(-26f, -18f, 398f, 406f) else RectF(52f, 62f, 319f, 329f)

    /** The matrix from the picture to [w] x [h] pixels, for what is drawn over the mark. */
    fun place(w: Float, h: Float): Matrix =
        Matrix().apply { setRectToRect(view, RectF(0f, 0f, w, h), Matrix.ScaleToFit.CENTER) }

    private val art by lazy { MarkArt.of(res, style, color, day) }

    /** The picture with its light at the lowest, for the breathing. */
    private val dim by lazy { MarkArt.dimmed(res, style, color, day) }
    private val artShader by lazy { BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    private val dimShader by lazy { BitmapShader(dim, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }

    /** [shape] cut out of the picture, at [alpha] and with the light where [breath] has it. */
    private fun piece(c: Canvas, shape: Path, alpha: Float) {
        val level = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        paint.alpha = level
        paint.shader = if (pulses) dimShader else artShader
        c.drawPath(shape, paint)
        if (pulses && breath > 0f) {
            paint.alpha = (level * breath.coerceIn(0f, 1f)).roundToInt()
            paint.shader = artShader
            c.drawPath(shape, paint)
        }
        paint.shader = null
    }

    /** The whole picture, as it is when everything is in place. */
    private fun whole(c: Canvas) {
        paint.alpha = 255
        c.drawBitmap(if (pulses) dim else art, 0f, 0f, paint)
        if (pulses && breath > 0f) {
            paint.alpha = (breath.coerceIn(0f, 1f) * 255).roundToInt()
            c.drawBitmap(art, 0f, 0f, paint)
            paint.alpha = 255
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.concat(place(b.width().toFloat(), b.height().toFloat()))
        val still = framed && glass == 1f && zoom == 1f && sunk.all { it == 1f }
        if (still) whole(canvas)
        if (framed && !still) drawRings(canvas)
        // On a light plate the light only shows on the glass.
        if (framed && travels && !day) drawTravel(canvas)
        if (glass > 0f) {
            canvas.save()
            canvas.scale(zoom, zoom, CX, CY)
            if (!still) piece(canvas, gem, glass)
            if (travels) drawShine(canvas, glass)
            drawK(canvas)
            drawSweep(canvas)
            canvas.restore()
        }
        paint.alpha = 255
        canvas.restore()
    }

    /** The square with its K, as one picture of [size] pixels: what the small logos are and the shards are cut from. */
    fun picture(size: Int): Bitmap {
        val side = size.coerceAtLeast(1)
        return Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            c.concat(place(side.toFloat(), side.toFloat()))
            piece(c, gem, 1f)
            if (travels) drawShine(c, 1f)
            drawK(c)
        }
    }

    /**
     * The square's glass poured into [outline] (an icon shape, in the unit square), its rim following the shape's edge,
     * with the K on it: Kairo's own icon, [size] pixels.
     */
    fun shaped(size: Int, outline: List<Pair<Float, Float>>): Bitmap {
        val w = art.width
        val from = IntArray(w * art.height).also { art.getPixels(it, 0, w, 0, 0, w, art.height) }
        val limit = reach(outline)
        val pixels = poured(from, w, limit, size)
        val skin = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(skin, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            c.drawPath(outlinePath(outline, Rect(0, 0, size, size)), fill)
            val scale = size / GLASS.width() * kFit(limit)
            c.translate(size / 2f, size / 2f)
            c.scale(scale, scale)
            c.translate(-GLASS.centerX(), -GLASS.centerY())
            drawK(c)
        }
    }

    private fun rrect(r: RectF, radius: Float) = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }

    /** A glow round ([x], [y]): [colors] at [stops] of the way out to [r]. */
    private fun glow(x: Float, y: Float, r: Float, colors: IntArray, stops: FloatArray) =
        RadialGradient(x, y, r, colors, stops, Shader.TileMode.CLAMP)

    /** The travelling light's place [out] units from the middle, on a rounded square like the plate's. */
    private fun at(out: Float): Pair<Float, Float> {
        val angle = turn * 2f * PI.toFloat() - PI.toFloat() / 2f
        val x = cos(angle)
        val y = sin(angle)
        val square = (abs(x).pow(6) + abs(y).pow(6)).pow(-1f / 6f)
        return CX + x * square * out to CY + y * square * out
    }

    private val light = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val pool by lazy {
        glow(0f, 0f, 100f, intArrayOf(alphaOf(blend(color.light, color.glint, 0.5f), 0.45f), alphaOf(color.light, 0.16f), alphaOf(color.light, 0f)), floatArrayOf(0f, 0.45f, 1f))
    }
    private val edge by lazy {
        glow(0f, 0f, 112f, intArrayOf(alphaOf(Color.WHITE, 0.95f), alphaOf(color.glint, 0.6f), alphaOf(color.glint, 0f)), floatArrayOf(0f, 0.35f, 1f))
    }
    private val spot by lazy {
        glow(0f, 0f, 77f, intArrayOf(alphaOf(Color.WHITE, 0.6f), alphaOf(Color.WHITE, 0f)), floatArrayOf(0f, 1f))
    }
    private val moved = Matrix()
    private val between by lazy {
        Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addPath(rrect(PLATE, PLATE_ROUND))
            addPath(rrect(GLASS, GLASS_ROUND))
        }
    }
    private val stepShapes by lazy { listOf(rrect(PLATE, PLATE_ROUND), rrect(MIDDLE, MIDDLE_ROUND), rrect(GLASS, GLASS_ROUND)) }
    private val rings by lazy {
        listOf(PLATE to MIDDLE, MIDDLE to GLASS).mapIndexed { i, (out, inner) ->
            Path().apply {
                fillType = Path.FillType.EVEN_ODD
                // The outer ring takes the soft edge round the plate with it.
                if (i == 0) addRect(0f, 0f, 372f, 388f, Path.Direction.CW) else addPath(rrect(out, MIDDLE_ROUND))
                addPath(rrect(inner, if (i == 0) MIDDLE_ROUND else GLASS_ROUND))
            }
        }
    }
    private val gem by lazy { rrect(GLASS, GLASS_ROUND) }

    private fun moveTo(shader: Shader, place: Pair<Float, Float>): Shader {
        moved.setTranslate(place.first, place.second)
        shader.setLocalMatrix(moved)
        return shader
    }

    /** The plate's two rings as they sink into place, and the floor the square comes down on. */
    private fun drawRings(canvas: Canvas) {
        rings.forEachIndexed { i, ring ->
            val f = sunk[i]
            if (f <= 0f) return@forEachIndexed
            canvas.save()
            val grow = 1f + (1f - f) * 0.22f
            canvas.scale(grow, grow, CX, CY)
            piece(canvas, ring, f * 1.4f)
            canvas.restore()
        }
        val shown = sunk.min().coerceIn(0f, 1f)
        if (shown <= 0f) return
        light.shader = null
        light.style = Paint.Style.FILL
        light.color = alphaOf(floor, shown)
        canvas.drawPath(gem, light)
    }

    /** The light going round the plate. */
    private fun drawTravel(canvas: Canvas) {
        val strength = sunk.min().coerceIn(0f, 1f)
        if (strength <= 0f) return
        light.style = Paint.Style.FILL
        light.color = alphaOf(Color.WHITE, strength)
        light.xfermode = add
        light.shader = null
        light.shader = moveTo(pool, at(141f))
        canvas.drawPath(between, light)
        light.xfermode = null
        light.style = Paint.Style.STROKE
        light.strokeWidth = 2.1f
        listOf(PLATE, MIDDLE, GLASS).forEachIndexed { i, step ->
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
        light.strokeWidth = 7f
        light.color = alphaOf(Color.WHITE, strength.coerceIn(0f, 1f))
        c.drawPath(gem, light)
        light.strokeWidth = 15f
        light.color = alphaOf(Color.WHITE, strength.coerceIn(0f, 1f) * 0.3f)
        c.drawPath(gem, light)
        light.xfermode = null
        c.restore()
    }

    /** The K's two parts: the bar comes down from its top, the chevron opens from its point. */
    private fun drawK(c: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Each picture has its K a hair to one side.
        val dx = when (style) {
            MarkStyle.MAT -> -4f
            MarkStyle.GLASS -> 0f
            MarkStyle.OLED -> -3f
        }
        if (bar > 0f) {
            p.color = alphaOf(INK, minOf(1f, bar * 3))
            c.drawRoundRect(125f + dx, 125f, 165f + dx, 125f + 140.5f * bar.coerceAtMost(1f), 8f, 8f, p)
        }
        if (chevron > 0f) {
            val arms = Path()
            val shift = dx + (1f - chevron) * 28f
            listOf(233f to 132.75f, 256f to 132.75f, 198.25f to 192.5f, 256.75f to 251.25f, 233f to 251.25f, 173.75f to 192.5f)
                .forEachIndexed { i, (x, y) -> if (i == 0) arms.moveTo(x + shift, y) else arms.lineTo(x + shift, y) }
            arms.close()
            p.color = alphaOf(INK, chevron.coerceAtMost(1f))
            c.drawPath(arms, p)
        }
    }

    private fun drawSweep(c: Canvas) {
        if (sweep <= 0f || sweep >= 1f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val x = 40f + 300f * sweep
        p.shader =
            LinearGradient(
                x - 48f, 0f, x + 48f, 48f,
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
        /** The square on its picture, and how round its corners are. */
        val GLASS = RectF(69f, 77f, 302.5f, 314.5f)
        const val GLASS_ROUND = 42f

        /** The plate and the ring cut inside it. */
        val PLATE = RectF(21f, 22.5f, 350f, 364.5f)
        private val MIDDLE = RectF(47f, 51.5f, 324f, 337f)
        const val PLATE_ROUND = 76f
        private const val MIDDLE_ROUND = 58f

        private const val CX = 185.5f
        private const val CY = 195.5f
        private const val INK = 0xFFFCFCFE.toInt()
    }
}

/** How many angles an edge is measured at, clockwise from the right. */
private const val ANGLE_STEPS = 720

/** How far the edge of [outline], a closed shape round the middle of the unit square, is from that middle, at every angle. */
fun reach(outline: List<Pair<Float, Float>>): FloatArray =
    FloatArray(ANGLE_STEPS) { i ->
        val a = 2.0 * PI * i / ANGLE_STEPS
        val dx = cos(a)
        val dy = sin(a)
        var far = 0.0
        outline.indices.forEach { k ->
            val x = outline[k].first - 0.5
            val y = outline[k].second - 0.5
            val next = outline[(k + 1) % outline.size]
            val ex = next.first - 0.5 - x
            val ey = next.second - 0.5 - y
            val cross = dx * ey - dy * ex
            if (abs(cross) > 1e-12) {
                val t = (x * ey - y * ex) / cross
                val u = (x * dy - y * dx) / cross
                if (t > far && u >= -1e-6 && u <= 1 + 1e-6) far = t
            }
        }
        far.toFloat()
    }

/** [reach] at [angle], between the two measured nearest. */
fun reachAt(reach: FloatArray, angle: Float): Float {
    val at = (angle / (2f * PI.toFloat())).mod(1f) * reach.size
    val i = at.toInt()
    val part = at - i
    return reach[i % reach.size] * (1 - part) + reach[(i + 1) % reach.size] * part
}

/**
 * The K's corners, from the middle of the square (185.75, 195.75 on its picture), as parts of its width (233.5). Plain
 * numbers, not [GlassEmblem.GLASS], so the tests can read them without Android.
 */
private val K_CORNERS =
    listOf(
        125f to 125f, 165f to 125f, 165f to 265.5f, 125f to 265.5f, 233f to 132.75f, 256f to 132.75f,
        198.25f to 192.5f, 256.75f to 251.25f, 233f to 251.25f, 173.75f to 192.5f,
    ).map { (x, y) -> (x - 185.75f) / 233.5f to (y - 195.75f) / 233.5f }

/** How big the K can be in a shape of [reach], as a part of its size on the square, to stay clear of the edge. */
fun kFit(reach: FloatArray): Float =
    minOf(1f, K_CORNERS.minOf { (x, y) -> reachAt(reach, atan2(y, x)) * 0.86f / hypot(x, y) })

/** The square's own corners, as an icon shape: what the glass is read from. */
private val SQUARE by lazy { reach(shapeOutline("custom:r18,r18,r18,r18")!!) }

/**
 * The glass of the picture [from] ([width] wide), stretched along every line from the middle so that the square's edge
 * falls on [edge], as [size]×[size] pixels. Past the edge the rim goes on, for the shape to cut cleanly.
 */
private fun poured(from: IntArray, width: Int, edge: FloatArray, size: Int): IntArray {
    val glass = GlassEmblem.GLASS
    return IntArray(size * size) { i ->
        val dx = (i % size + 0.5f) / size - 0.5f
        val dy = (i / size + 0.5f) / size - 0.5f
        val angle = atan2(dy, dx)
        // Just short of the square's own edge, whose last pixel is already half the plate under it.
        val out = minOf(1f, hypot(dx, dy) / reachAt(edge, angle)) * 0.992f * reachAt(SQUARE, angle)
        val u = glass.centerX() + out * cos(angle) * glass.width() - 0.5f
        val v = glass.centerY() + out * sin(angle) * glass.height() - 0.5f
        mixedAt(from, width, u, v)
    }
}

/** The colour at ([u], [v]) of [pixels], mixed from the four pixels round it. */
private fun mixedAt(pixels: IntArray, width: Int, u: Float, v: Float): Int {
    val x = u.toInt()
    val y = v.toInt()
    val fx = u - x
    val fy = v - y
    val a = pixels[y * width + x]
    val b = pixels[y * width + x + 1]
    val c = pixels[(y + 1) * width + x]
    val d = pixels[(y + 1) * width + x + 1]
    var mixed = 0
    for (shift in 0..24 step 8) {
        val top = (a ushr shift and 0xFF) * (1 - fx) + (b ushr shift and 0xFF) * fx
        val low = (c ushr shift and 0xFF) * (1 - fx) + (d ushr shift and 0xFF) * fx
        mixed = mixed or ((top * (1 - fy) + low * fy).roundToInt() shl shift)
    }
    return mixed
}

/** The mark's pictures, one for each style and colour, in the dark plate and in the light one, kept once read. */
private object MarkArt {
    private val kept = LruCache<String, Bitmap>(6)

    private fun id(style: MarkStyle, color: MarkColor) =
        when (style) {
            MarkStyle.MAT ->
                intArrayOf(
                    R.drawable.mark_mat_violet, R.drawable.mark_mat_jade, R.drawable.mark_mat_rouge,
                    R.drawable.mark_mat_corail, R.drawable.mark_mat_ardoise, R.drawable.mark_mat_taupe,
                )
            MarkStyle.GLASS ->
                intArrayOf(
                    R.drawable.mark_glass_violet, R.drawable.mark_glass_jade, R.drawable.mark_glass_rouge,
                    R.drawable.mark_glass_corail, R.drawable.mark_glass_ardoise, R.drawable.mark_glass_taupe,
                )
            MarkStyle.OLED ->
                intArrayOf(
                    R.drawable.mark_oled_violet, R.drawable.mark_oled_jade, R.drawable.mark_oled_rouge,
                    R.drawable.mark_oled_corail, R.drawable.mark_oled_ardoise, R.drawable.mark_oled_taupe,
                )
        }[color.ordinal]

    private fun dayId(style: MarkStyle, color: MarkColor) =
        when (style) {
            MarkStyle.MAT ->
                intArrayOf(
                    R.drawable.mark_day_mat_violet, R.drawable.mark_day_mat_jade, R.drawable.mark_day_mat_rouge,
                    R.drawable.mark_day_mat_corail, R.drawable.mark_day_mat_ardoise, R.drawable.mark_day_mat_taupe,
                )
            MarkStyle.GLASS ->
                intArrayOf(
                    R.drawable.mark_day_glass_violet, R.drawable.mark_day_glass_jade, R.drawable.mark_day_glass_rouge,
                    R.drawable.mark_day_glass_corail, R.drawable.mark_day_glass_ardoise, R.drawable.mark_day_glass_taupe,
                )
            MarkStyle.OLED ->
                intArrayOf(
                    R.drawable.mark_day_oled_violet, R.drawable.mark_day_oled_jade, R.drawable.mark_day_oled_rouge,
                    R.drawable.mark_day_oled_corail, R.drawable.mark_day_oled_ardoise, R.drawable.mark_day_oled_taupe,
                )
        }[color.ordinal]

    fun of(res: Resources, style: MarkStyle, color: MarkColor, day: Boolean): Bitmap {
        val key = "${style.name}/${color.name}/$day"
        kept.get(key)?.let { return it }
        val options = BitmapFactory.Options().apply { inScaled = false }
        return BitmapFactory.decodeResource(res, if (day) dayId(style, color) else id(style, color), options).also { kept.put(key, it) }
    }

    /** The picture with what shines in it turned down, and the rest as it is: a light plate has no light of its own. */
    fun dimmed(res: Resources, style: MarkStyle, color: MarkColor, day: Boolean): Bitmap {
        val key = "${style.name}/${color.name}/$day/dim"
        kept.get(key)?.let { return it }
        val art = of(res, style, color, day)
        val w = art.width
        val pixels = IntArray(w * art.height)
        art.getPixels(pixels, 0, w, 0, 0, w, art.height)
        fun value(c: Int) = maxOf(Color.red(c), Color.green(c), Color.blue(c))
        // The dark plate's own floor is the dark the light is measured from; in a light one, the square's darkest.
        val floor = if (day) 40 else value(art.getPixel(186, 327)) + 6
        // Beside a light plate, the pale rim goes down to the glass's own deep colour: plain dark would turn it grey.
        val low = if (day) blend(Color.BLACK, color.light, 0.5f) else Color.BLACK
        for (i in pixels.indices) {
            val c = pixels[i]
            if (c ushr 24 == 0) continue
            val part = if (day) onGlass(i % w + 0.5f, i / w + 0.5f) else 1f
            if (part == 0f) continue
            val lost = LOWEST * part * ((value(c) - floor) / 110f).coerceIn(0f, 1f)
            pixels[i] = blend(c, low, if (day) lost * 1.4f else lost) and 0xFFFFFF or (c and 0xFF000000.toInt())
        }
        return Bitmap.createBitmap(pixels, w, art.height, Bitmap.Config.ARGB_8888).also { kept.put(key, it) }
    }

    /** Whether ([x], [y]) is on the square, 0 to 1, soft over its edge. */
    private fun onGlass(x: Float, y: Float): Float {
        val glass = GlassEmblem.GLASS
        val round = GlassEmblem.GLASS_ROUND
        val dx = abs(x - glass.centerX()) - glass.width() / 2 + round
        val dy = abs(y - glass.centerY()) - glass.height() / 2 + round
        val past = hypot(maxOf(dx, 0f), maxOf(dy, 0f)) + minOf(maxOf(dx, dy), 0f) - round
        return ((2.5f - past) / 2.5f).coerceIn(0f, 1f)
    }

    /** How much of its light the OLED loses at the bottom of a breath. */
    private const val LOWEST = 0.55f
}

/** The OLED's breathing: its light goes down and up again, nothing else moves. One for each view that shows the mark. */
class Breath {
    private var from = 0L

    /** Sets [emblem]'s light for now and asks [view] for the next frame; a view out of sight is not drawn, so it stops. */
    fun drive(view: View, emblem: GlassEmblem) {
        val on =
            emblem.pulses && ValueAnimator.areAnimatorsEnabled() &&
                !view.context.getSystemService(PowerManager::class.java).isPowerSaveMode
        if (!on) {
            emblem.breath = 1f
            return
        }
        val now = SystemClock.uptimeMillis()
        if (from == 0L) from = now
        // It starts at its brightest, as the still mark is.
        emblem.breath = 0.5f + 0.5f * cos((now - from) % PERIOD / PERIOD.toFloat() * 2f * PI.toFloat())
        view.postInvalidateDelayed(FRAME)
    }

    private companion object {
        const val PERIOD = 5000L

        /** Between two frames: enough for a slow light, and easy on the battery. */
        const val FRAME = 50L
    }
}

/**
 * The mark as set: the big one [framed] in its style and in the plate of the look showing, the small ones always glass,
 * both in the chosen colour.
 */
fun KairoActivity.markEmblem(framed: Boolean): GlassEmblem {
    val style = if (framed) markStyle() else MarkStyle.GLASS
    val pulses = style == MarkStyle.OLED && framed && looks.on("markPulse")
    return GlassEmblem(resources, style, markColor(), framed, pulses, framed && markDay)
}

/** The mark is sunk in a light ground: the look showing is a light one. */
val KairoActivity.markDay
    get() = onColor(m3.surface) != Color.WHITE

/** The ground of the mark as set, for the look showing. */
fun KairoActivity.markGround() = MarkBackdrop(markStyle(), markColor(), markDay)

private fun KairoActivity.markColor() = MarkColor.of(looks.str("markColor"))

private fun KairoActivity.markStyle(): MarkStyle = MarkStyle.entries.firstOrNull { it.name.lowercase() == looks.str("markStyle") } ?: MarkStyle.GLASS

/** The mark alone, as an icon of [size] dp. */
fun KairoActivity.glassMark(size: Int): Drawable =
    android.graphics.drawable.BitmapDrawable(resources, markEmblem(framed = false).picture((size * dp).roundToInt()))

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
