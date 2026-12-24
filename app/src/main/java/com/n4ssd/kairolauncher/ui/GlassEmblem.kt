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
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import com.n4ssd.kairolauncher.KairoActivity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Kairo's mark: a square of domed glass in the theme's [accent], light running round its edge in the accent's
 * neighbouring hues, the K on it. [framed], it sits sunk in three frames cut into [ground]. Everything is laid out in a
 * 720-unit box; the glass is the square from (132, 134) to (590, 586).
 */
class GlassEmblem(private val accent: Int, private val framed: Boolean = false, private val ground: Int = Color.BLACK) :
    Drawable() {
    private var tiles: Bitmap? = null
    private var frames: List<Bitmap> = emptyList()
    private var side = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** How far each frame has sunk into place, the outer first, 0 (not there) to 1. */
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

    /** The part of the 720-unit box shown: the frames, or just the glass with its shadow. */
    private val view = if (framed) RectF(34f, 34f, 686f, 692f) else RectF(114f, 118f, 608f, 612f)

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
        if (framed)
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
        if (glass > 0f) {
            canvas.save()
            canvas.translate(0f, -drop)
            canvas.scale(zoom, zoom, CX, CY)
            paint.alpha = (glass.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawBitmap(tiles!!, null, view, paint)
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
        frames =
            if (!framed) emptyList()
            else listOf(Triple(40f, 128f, 0f), Triple(92f, 108f, 0.10f), Triple(122f, 92f, 0.22f))
                .map { (m, r, t) -> layer { drawFrame(it, m, r, t) } }
    }

    private fun rrect(r: RectF, radius: Float) = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }

    /** A blur of [radius] units: mask filters work in the pixels of the picture being made. */
    private fun soft(radius: Float) = BlurMaskFilter(maxOf(0.5f, radius * side / view.width()), BlurMaskFilter.Blur.NORMAL)

    /** One sunk frame [m] units in from the box: shaded under its upper edge, lit on its lower lip. */
    private fun drawFrame(c: Canvas, m: Float, radius: Float, tone: Float) {
        val tint = blend(blend(ground, accent, 0.34f), accent, tone)
        val box = RectF(m, m, 720f - m, 720f - m)
        val shape = rrect(box, radius)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader =
            LinearGradient(0f, m, 0f, 720f - m, blend(tint, Color.BLACK, 0.14f), blend(tint, Color.WHITE, 0.08f), Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        p.shader = null
        c.save()
        c.clipPath(shape)
        // Everything but the frame moved down a little, blurred: the shadow its upper edge casts inside.
        val outside =
            Path().apply {
                fillType = Path.FillType.EVEN_ODD
                addRect(-60f, -60f, 780f, 780f, Path.Direction.CW)
                addRoundRect(RectF(box).apply { offset(0f, 18f) }, radius, radius, Path.Direction.CW)
            }
        p.color = alphaOf(blend(tint, Color.BLACK, 0.55f), 0.85f)
        p.maskFilter = soft(14f)
        c.drawPath(outside, p)
        p.maskFilter = null
        c.restore()
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3.2f
        val lip = blend(tint, Color.WHITE, 0.62f)
        p.color = Color.WHITE
        p.shader = LinearGradient(0f, 360f, 0f, 620f, lip and 0xFFFFFF, alphaOf(lip, 0.9f), Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        val dark = blend(tint, Color.BLACK, 0.4f)
        p.strokeWidth = 2.8f
        p.shader = LinearGradient(0f, 100f, 0f, 360f, alphaOf(dark, 0.6f), dark and 0xFFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
    }

    private fun drawGlass(c: Canvas) {
        val box = RectF(132f, 134f, 590f, 586f)
        val shape = rrect(box, 78f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = alphaOf(blend(accent, Color.BLACK, 0.82f), 0.7f)
        p.maskFilter = soft(if (framed) 22f else 14f)
        c.drawRoundRect(138f, 160f, 582f, 604f, 70f, 70f, p)
        p.maskFilter = null
        p.color = Color.WHITE
        p.shader =
            LinearGradient(0f, 134f, 0f, 586f, blend(accent, Color.BLACK, 0.42f), blend(accent, Color.WHITE, 0.12f), Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        p.shader = null
        c.save()
        c.clipPath(shape)
        // Domed: the rim catches the light.
        p.style = Paint.Style.STROKE
        p.color = alphaOf(blend(accent, Color.WHITE, 0.45f), 0.85f)
        p.strokeWidth = 44f
        p.maskFilter = soft(20f)
        c.drawPath(shape, p)
        // Iridescent light in lobes round the rim, in hues next to the accent's.
        val band = RectF(box).apply { inset(14f, 14f) }
        p.strokeWidth = 16f
        p.maskFilter = soft(7f)
        p.color = Color.WHITE
        p.shader = SweepGradient(CX, CY, lobes(), null)
        c.drawRoundRect(band, 64f, 64f, p)
        p.maskFilter = null
        p.strokeWidth = 3.4f
        p.shader = SweepGradient(CX, CY, rim(), null)
        c.drawRoundRect(RectF(box).apply { inset(3.5f, 3.5f) }, 75f, 75f, p)
        p.shader = null
        // The long glint along the top, and the bright spot in the corner.
        p.style = Paint.Style.FILL
        p.color = alphaOf(Color.WHITE, 0.55f)
        p.maskFilter = soft(5f)
        val arc = Path()
        arc.op(rrect(RectF(160f, 152f, 562f, 300f), 70f), rrect(RectF(160f, 176f, 562f, 330f), 70f), Path.Op.DIFFERENCE)
        c.drawPath(arc, p)
        p.maskFilter = null
        p.color = Color.WHITE
        p.shader = RadialGradient(175f, 181f, 46f, alphaOf(Color.WHITE, 0.75f), 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawOval(RectF(129f, 148f, 221f, 214f), p)
        c.restore()
    }

    /** The lobes' colours all round, from three o'clock clockwise. */
    private fun lobes(): IntArray {
        val hsl = floatArrayOf(0f, 0f, 0f)
        Color.colorToHSV(accent, hsl)
        // (angle, turn of hue in degrees, strength)
        val all = listOf(Triple(-0.65f, 58f, 1f), Triple(2.45f, 50f, 1f), Triple(0.75f, -47f, 0.9f), Triple(-2.4f, -36f, 0.7f), Triple(1.2f, 32f, 0.6f))
        return IntArray(73) { i ->
            val at = (i % 72) * 2 * PI.toFloat() / 72
            var r = 0f
            var g = 0f
            var b = 0f
            var sum = 0f
            for ((centre, turn, force) in all) {
                val away = atan2(sin(at - centre), cos(at - centre))
                val w = exp(-(away / 0.42f) * (away / 0.42f)) * force
                if (w < 0.001f) continue
                val hue = Color.HSVToColor(floatArrayOf((hsl[0] + turn + 360f) % 360f, if (hsl[1] < 0.12f) hsl[1] else 0.44f, 1f))
                r += Color.red(hue) * w
                g += Color.green(hue) * w
                b += Color.blue(hue) * w
                sum += w
            }
            if (sum < 0.001f) 0
            else
                Color.argb(
                    (minOf(1f, sum * 1.2f) * 255).roundToInt(),
                    (r / sum).roundToInt(),
                    (g / sum).roundToInt(),
                    (b / sum).roundToInt(),
                )
        }
    }

    private fun rim() =
        IntArray(73) { i ->
            val at = (i % 72) * 2 * PI.toFloat() / 72
            alphaOf(Color.WHITE, (0.35f + 0.65f * abs(cos(at + 0.8f))) * 0.9f)
        }

    /** The K's two parts: the bar comes down from its top, the chevron opens from its point. */
    private fun drawK(c: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun both(path: Path, alpha: Float) {
            p.color = alphaOf(blend(accent, Color.BLACK, 0.7f), 0.45f * alpha)
            c.save()
            c.translate(0f, 8f)
            c.drawPath(path, p)
            c.restore()
            p.color = alphaOf(0xFFFEFEFF.toInt(), alpha)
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
        c.drawRoundRect(132f, 134f, 590f, 586f, 78f, 78f, p)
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
    }
}

/** The mark alone, as an icon of [size] dp. */
fun KairoActivity.glassMark(size: Int): Drawable =
    android.graphics.drawable.BitmapDrawable(resources, GlassEmblem(m3.signal).picture((size * dp).roundToInt()))
