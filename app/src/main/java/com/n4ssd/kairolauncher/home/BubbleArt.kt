package com.n4ssd.kairolauncher.home

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.icons.shapePath

// Folder bubbles Kairo draws itself, from the name and the apps of the folder (no picture needed): a gradient with the
// first letter, glass, neon, a mosaic of the apps' colours, or a 3D pearl. Settings: Bubble style and Bubble colours;
// a folder can wear its own style ("bubble:<style>" as its icon). A picture picked for a folder still wins.

/** The styles a bubble can be drawn in ("off" is the usual folder icon). */
val BUBBLE_STYLES = listOf("gradient", "glass", "neon", "mosaic", "pearl")

private fun hsv(c: Int, dh: Float = 0f, s: Float = -1f, v: Float = -1f): Int {
    val a = FloatArray(3)
    Color.colorToHSV(c, a)
    a[0] = (a[0] + dh + 360f) % 360f
    if (s >= 0f) a[1] = s
    if (v >= 0f) a[2] = v
    return Color.HSVToColor(a)
}

/** The colour an icon is known by: the average of its opaque pixels, weighted toward the vivid ones. */
private fun averageColor(d: Drawable): Int? {
    val size = 12
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val old = d.copyBounds()
    return try {
        d.setBounds(0, 0, size, size)
        d.draw(Canvas(bmp))
        var r = 0f
        var g = 0f
        var b = 0f
        var wsum = 0f
        val px = IntArray(size * size).also { bmp.getPixels(it, 0, size, 0, 0, size, size) }
        val hsv = FloatArray(3)
        for (p in px) {
            if (Color.alpha(p) < 128) continue
            Color.colorToHSV(p, hsv)
            val w = 0.15f + hsv[1] * hsv[2]
            r += Color.red(p) * w
            g += Color.green(p) * w
            b += Color.blue(p) * w
            wsum += w
        }
        if (wsum <= 0f) null else Color.rgb((r / wsum).toInt(), (g / wsum).toInt(), (b / wsum).toInt())
    } catch (_: Exception) {
        null
    } finally {
        d.bounds = old
        bmp.recycle()
    }
}

/** Up to four colours for a bubble: the folder's apps ("auto"), the wallpaper's, or the accent colour's. */
fun MainActivity.bubblePalette(icons: List<Drawable>, mode: String): List<Int> {
    val base: List<Int> =
        when (mode) {
            "wallpaper" ->
                if (android.os.Build.VERSION.SDK_INT >= 27)
                    runCatching {
                            WallpaperManager.getInstance(this).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.let {
                                listOfNotNull(it.primaryColor, it.secondaryColor, it.tertiaryColor).map { c -> c.toArgb() }
                            }
                        }
                        .getOrNull()
                        .orEmpty()
                else emptyList()
            "accent" -> listOf(m3.primary)
            else -> icons.mapNotNull(::averageColor)
        }
    val seed = base.firstOrNull() ?: m3.primary
    val out = ArrayList<Int>(4)
    out += base.take(4)
    // Fewer colours than slots: turn the first one's hue a little for each missing one.
    var step = 1
    while (out.size < 4) out += hsv(seed, 28f * step++)
    // A bubble in near-grey colours reads as dull: keep them lively enough to be a coloured bubble.
    return out.map {
        val a = FloatArray(3)
        Color.colorToHSV(it, a)
        Color.HSVToColor(floatArrayOf(a[0], a[1].coerceAtLeast(0.45f), a[2].coerceIn(0.55f, 0.95f)))
    }
}

/** A folder bubble drawn from its [colors], [letter] and apps' [icons]. */
class BubbleIcon(
    private val icons: List<Drawable>,
    private val style: String,
    private val shape: String,
    private val colors: List<Int>,
    private val letter: String,
    private val slots: List<Slot>,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val f = RectF()
    private var builtFor = Rect()

    private fun build(b: Rect) {
        builtFor = Rect(b)
        f.set(b)
        path.rewind()
        if (style == "pearl") path.addCircle(f.centerX(), f.centerY(), f.width() / 2, Path.Direction.CW)
        else path.set(shapePath(shape, b))
    }

    private fun letterAt(canvas: Canvas, color: Int, glowing: Boolean) {
        val w = f.width()
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = w * 0.5f
        paint.color = color
        if (glowing) paint.setShadowLayer(w * 0.1f, 0f, 0f, color)
        canvas.drawText(letter, f.centerX(), f.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
        paint.clearShadowLayer()
    }

    private fun miniIcons(canvas: Canvas) {
        val w = f.width()
        for (i in slots.indices.reversed()) {
            if (i >= icons.size) continue
            val s = slots[i]
            val half = s.size * w / 2
            val cx = f.left + s.cx * w
            val cy = f.top + s.cy * f.height()
            canvas.save()
            if (s.rotation != 0f) canvas.rotate(s.rotation, cx, cy)
            icons[i].setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            icons[i].draw(canvas)
            canvas.restore()
        }
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        if (bounds != builtFor) build(bounds)
        val w = f.width()
        val c0 = colors[0]
        val c1 = colors[1]
        val c2 = colors[2]
        val c3 = colors[3]
        paint.reset()
        paint.isAntiAlias = true
        when (style) {
            "gradient" -> {
                paint.shader = LinearGradient(f.left, f.top, f.right, f.bottom, c0, hsv(c2, 0f, -1f, 0.7f), Shader.TileMode.CLAMP)
                canvas.drawPath(path, paint)
                paint.shader = null
                // A soft light from the top, so the bubble has a little depth.
                paint.shader = LinearGradient(0f, f.top, 0f, f.centerY(), 0x44FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                canvas.drawPath(path, paint)
                paint.shader = null
                letterAt(canvas, 0xFFFFFFFF.toInt(), false)
            }
            "glass" -> {
                paint.shader =
                    LinearGradient(
                        f.left,
                        f.top,
                        f.right,
                        f.bottom,
                        (c0 and 0xFFFFFF) or 0xAA000000.toInt(),
                        (c1 and 0xFFFFFF) or 0x88000000.toInt(),
                        Shader.TileMode.CLAMP,
                    )
                canvas.drawPath(path, paint)
                paint.shader =
                    LinearGradient(0f, f.top, 0f, f.centerY(), 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                canvas.drawPath(path, paint)
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = maxOf(1.5f, w / 40f)
                paint.color = 0x8CFFFFFF.toInt()
                canvas.drawPath(path, paint)
                miniIcons(canvas)
            }
            "neon" -> {
                paint.style = Paint.Style.FILL
                paint.color = 0xFF0C0D12.toInt()
                canvas.drawPath(path, paint)
                val stroke = maxOf(2f, w / 28f)
                glow.reset()
                glow.isAntiAlias = true
                glow.style = Paint.Style.STROKE
                glow.strokeWidth = stroke * 1.8f
                glow.color = c0
                glow.alpha = 170
                glow.maskFilter = BlurMaskFilter(w * 0.07f, BlurMaskFilter.Blur.NORMAL)
                canvas.save()
                canvas.clipPath(path)
                canvas.drawPath(path, glow)
                canvas.restore()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = stroke
                paint.color = c0
                canvas.drawPath(path, paint)
                letterAt(canvas, c0, true)
            }
            "mosaic" -> {
                canvas.save()
                canvas.clipPath(path)
                paint.style = Paint.Style.FILL
                val hx = f.centerX()
                val hy = f.centerY()
                val tiles = listOf(c0 to RectF(f.left, f.top, hx, hy), c1 to RectF(hx, f.top, f.right, hy), c2 to RectF(f.left, hy, hx, f.bottom), c3 to RectF(hx, hy, f.right, f.bottom))
                for ((c, r) in tiles) {
                    paint.color = c
                    canvas.drawRect(r, paint)
                }
                paint.color = 0x55000000
                paint.strokeWidth = maxOf(1f, w / 60f)
                canvas.drawLine(hx, f.top, hx, f.bottom, paint)
                canvas.drawLine(f.left, hy, f.right, hy, paint)
                canvas.restore()
                letterAt(canvas, 0xE6FFFFFF.toInt(), false)
            }
            else -> { // pearl
                val cx = f.left + w * 0.34f
                val cy = f.top + f.height() * 0.28f
                paint.shader =
                    RadialGradient(cx, cy, w * 0.85f, intArrayOf(hsv(c0, 0f, 0.25f, 1f), c0, hsv(c2, 0f, -1f, 0.55f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                canvas.drawPath(path, paint)
                paint.shader = null
                // The shine on the pearl.
                paint.color = 0x55FFFFFF
                canvas.drawOval(RectF(f.left + w * 0.2f, f.top + w * 0.1f, f.left + w * 0.58f, f.top + w * 0.3f), paint)
                letterAt(canvas, 0xFFFFFFFF.toInt(), false)
            }
        }
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** The first letter or digit of [name], upper-case, as a bubble's symbol; a dot when there is none. */
fun bubbleLetter(name: CharSequence): String =
    name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "•"
