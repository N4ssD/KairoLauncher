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
// first letter, glass, neon (in your own colour, if you like), a mosaic of the apps themselves, or a 3D pearl. Settings: Bubble style and Bubble colours;
// a folder can wear its own style ("bubble:<style>" as its icon). A picture picked for a folder still wins.

/** The styles a bubble can be drawn in ("off" is the usual folder icon). */
val BUBBLE_STYLES = listOf("gradient", "neon", "mosaic", "pile", "orbit", "halo", "ring")

/** The backgrounds of the mosaic bubble. */
val MOSAIC_BACKGROUNDS = listOf("dark", "glass", "color", "clear")

/**
 * A bubble's style and its option from the text kept for it: "neon", "neon:#FF8800" (its own colour), "mosaic:glass"
 * (its background). Styles that no longer exist read as what they became: glass is the mosaic on glass, the pearl a
 * gradient.
 */
fun bubbleSpec(raw: String): Pair<String, String> {
    val style = raw.substringBefore(':')
    val opt = raw.substringAfter(':', "")
    return when (style) {
        "glass" -> "mosaic" to "glass"
        "pearl" -> "gradient" to opt
        else -> style to opt
    }
}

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
fun MainActivity.bubblePalette(icons: List<Drawable>, mode: String, ownColor: Int? = null): List<Int> {
    // Your own colour (the setting's, or this folder's): kept as it is (neon only lifts it to a vivid, bright version of itself).
    if (mode == "custom" || ownColor != null) {
        val own = ownColor ?: looks.color("bubbleColor")
        val lit = FloatArray(3).also { Color.colorToHSV(own, it) }.let { Color.HSVToColor(floatArrayOf(it[0], it[1].coerceAtLeast(0.55f), 1f)) }
        return listOf(lit, hsv(lit, 24f), hsv(lit, -24f), hsv(lit, 48f))
    }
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
    private val glowPower: Float = 0.7f,
    private val mosaicGrid: Int = 0,
    private val mosaicBg: String = "dark",
    private val total: Int = icons.size,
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
        path.set(shapePath(shape, b))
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
        if (glowing) paint.setShadowLayer(w * 0.14f * glowPower.coerceIn(0.1f, 1f), 0f, 0f, color)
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
                glow.alpha = (255 * glowPower.coerceIn(0.05f, 1f)).toInt()
                glow.maskFilter = BlurMaskFilter(w * (0.03f + 0.07f * glowPower), BlurMaskFilter.Blur.NORMAL)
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
                // The apps themselves, tiled in a grid, on the background mosaicBg says.
                when (mosaicBg) {
                    "glass" -> {
                        paint.shader = LinearGradient(f.left, f.top, f.right, f.bottom, (c0 and 0xFFFFFF) or 0xAA000000.toInt(), (c1 and 0xFFFFFF) or 0x88000000.toInt(), Shader.TileMode.CLAMP)
                        canvas.drawPath(path, paint)
                        paint.shader = LinearGradient(0f, f.top, 0f, f.centerY(), 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                        canvas.drawPath(path, paint)
                        paint.shader = null
                    }
                    "color" -> {
                        paint.shader = LinearGradient(f.left, f.top, f.right, f.bottom, c0, hsv(c2, 0f, -1f, 0.7f), Shader.TileMode.CLAMP)
                        canvas.drawPath(path, paint)
                        paint.shader = null
                    }
                    "clear" -> {}
                    else -> {
                        paint.shader = LinearGradient(f.left, f.top, f.right, f.bottom, hsv(c0, 0f, 0.5f, 0.32f), hsv(c1, 0f, 0.5f, 0.2f), Shader.TileMode.CLAMP)
                        canvas.drawPath(path, paint)
                        paint.shader = null
                    }
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = maxOf(1.5f, w / 45f)
                paint.color = if (mosaicBg == "clear") 0x00FFFFFF else if (mosaicBg == "glass") 0x8CFFFFFF.toInt() else 0x33FFFFFF
                if (mosaicBg != "clear") canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
                val shown = icons.take(9)
                val n = if (mosaicGrid in 2..3) mosaicGrid else if (shown.size <= 4) 2 else 3
                val pad = w * 0.12f
                val gap = w * 0.05f
                val cell = (w - 2 * pad - gap * (n - 1)) / n
                for ((i, d) in shown.take(n * n).withIndex()) {
                    val x = f.left + pad + (i % n) * (cell + gap)
                    val y = f.top + pad + (i / n) * (cell + gap)
                    d.setBounds(x.toInt(), y.toInt(), (x + cell).toInt(), (y + cell).toInt())
                    d.draw(canvas)
                }
            }
            "pile" -> {
                // Up to three apps as cards fanned out, the first in front.
                val cards = icons.take(3)
                val size = w * 0.62f
                for (i in cards.indices.reversed()) {
                    val (dx, rot) = when (i) { 1 -> -0.09f to -13f; 2 -> 0.09f to 13f; else -> 0f to 0f }
                    val cx = f.centerX() + dx * w
                    val cy = f.centerY() + w * (if (i == 0) 0.03f else 0f)
                    canvas.save()
                    canvas.rotate(rot, cx, f.bottom - w * 0.1f)
                    paint.style = Paint.Style.FILL
                    paint.color = 0x33000000
                    canvas.drawRoundRect(RectF(cx - size / 2, cy - size / 2 + w * 0.03f, cx + size / 2, cy + size / 2 + w * 0.03f), size * 0.24f, size * 0.24f, paint)
                    cards[i].setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
                    cards[i].draw(canvas)
                    canvas.restore()
                }
            }
            "orbit" -> {
                // An app at the centre, the others on a dashed ring around it.
                val r = w * 0.4f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = maxOf(1.5f, w / 45f)
                paint.color = (c0 and 0xFFFFFF) or 0xAA000000.toInt()
                paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(w * 0.05f, w * 0.045f), 0f)
                canvas.drawCircle(f.centerX(), f.centerY(), r, paint)
                paint.pathEffect = null
                icons.firstOrNull()?.let {
                    val h = w * 0.17f
                    it.setBounds((f.centerX() - h).toInt(), (f.centerY() - h).toInt(), (f.centerX() + h).toInt(), (f.centerY() + h).toInt())
                    it.draw(canvas)
                }
                val others = icons.drop(1).take(5)
                for ((i, d) in others.withIndex()) {
                    val ang = Math.toRadians(-90.0 + 360.0 * i / maxOf(1, others.size) + 20.0)
                    val cx = f.centerX() + (r * Math.cos(ang)).toFloat()
                    val cy = f.centerY() + (r * Math.sin(ang)).toFloat()
                    val h = w * 0.1f
                    d.setBounds((cx - h).toInt(), (cy - h).toInt(), (cx + h).toInt(), (cy + h).toInt())
                    d.draw(canvas)
                }
            }
            "halo" -> {
                // The first app with a soft glow of the folder's colour behind it.
                val power = glowPower.coerceIn(0.1f, 1f)
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(f.centerX(), f.centerY(), w * 0.5f, intArrayOf((c0 and 0xFFFFFF) or ((255 * power).toInt() shl 24), (c0 and 0xFFFFFF) or ((90 * power).toInt() shl 24), (c0 and 0xFFFFFF)), floatArrayOf(0.25f, 0.65f, 1f), Shader.TileMode.CLAMP)
                canvas.drawCircle(f.centerX(), f.centerY(), w * 0.5f, paint)
                paint.shader = null
                icons.firstOrNull()?.let {
                    val h = w * 0.3f
                    it.setBounds((f.centerX() - h).toInt(), (f.centerY() - h).toInt(), (f.centerX() + h).toInt(), (f.centerY() + h).toInt())
                    it.draw(canvas)
                }
            }
            "ring" -> {
                // A ring of the folder's colour round its first app, and how many apps are inside.
                val r = w * 0.42f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = maxOf(2f, w / 16f)
                paint.color = c0
                canvas.drawCircle(f.centerX(), f.centerY(), r, paint)
                icons.firstOrNull()?.let {
                    val h = w * 0.24f
                    it.setBounds((f.centerX() - h).toInt(), (f.centerY() - h).toInt(), (f.centerX() + h).toInt(), (f.centerY() + h).toInt())
                    it.draw(canvas)
                }
                val bx = f.centerX() + r * 0.72f
                val by = f.centerY() + r * 0.72f
                paint.style = Paint.Style.FILL
                paint.color = c0
                canvas.drawCircle(bx, by, w * 0.15f, paint)
                paint.color = hsv(c0, 0f, -1f, 0.2f)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = w * 0.19f
                canvas.drawText(total.toString(), bx, by - (paint.ascent() + paint.descent()) / 2, paint)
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
