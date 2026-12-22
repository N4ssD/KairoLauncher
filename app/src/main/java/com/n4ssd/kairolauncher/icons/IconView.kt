package com.n4ssd.kairolauncher.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.home.CellLayout
import com.n4ssd.kairolauncher.model.BadgeMode
import com.n4ssd.kairolauncher.ui.onColor

/** How an icon looks on one surface (home, dock, drawer, folder). */
class IconStyle(
    val sizePx: Int,
    val labels: Boolean,
    val labelSize: Float,
    val labelColor: Int,
    val shadow: Boolean,
    val iconShadow: Boolean,
    val horizontal: Boolean = false,
    val font: String = "sans-serif",
    val lines: Int = 1,
) {
    /** Resolved once per surface style instead of calling Typeface.create() for every IconView. */
    val typeface: Typeface by
        lazy(LazyThreadSafetyMode.NONE) {
            if (font == "system") Typeface.DEFAULT else Typeface.create(font, Typeface.NORMAL)
        }
}

/** Badge settings: style "off" / "dots" / "numeric" / "dynamic". [fromIcon]: each badge in its icon's [mainColor]. */
class BadgeStyle(
    val style: BadgeMode,
    val pos: String,
    val scale: Float,
    val color: Int,
    val shape: String = "circle",
    val fromIcon: Boolean = false,
    /** A tinted glass drop with a bright rim. */
    val glass: Boolean = false,
    /** The number rolls (up or down) when the count changes, instead of changing at once. */
    val roll: Boolean = false,
)

/**
 * The colour an icon reads as, from its ARGB [pixels]: the most common hue among its colourful pixels, or the average
 * of all of it when under a fifth is colourful (a grey or black-and-white icon).
 */
fun mainColor(pixels: IntArray): Int {
    val hues = Array(12) { LongArray(4) } // per 30° of hue: count, red, green, blue
    val all = LongArray(4)
    for (p in pixels) {
        if (p ushr 24 < 128) continue
        val r = p shr 16 and 0xFF
        val g = p shr 8 and 0xFF
        val b = p and 0xFF
        val sums = mutableListOf(all)
        val max = maxOf(r, g, b)
        val d = (max - minOf(r, g, b)).toFloat()
        if (max >= 50 && d >= max / 4f) {
            val h = if (max == r) (g - b) / d else if (max == g) 2 + (b - r) / d else 4 + (r - g) / d
            sums += hues[((h * 2 + 12) % 12).toInt().coerceIn(0, 11)]
        }
        for (s in sums) {
            s[0]++
            s[1] += r.toLong()
            s[2] += g.toLong()
            s[3] += b.toLong()
        }
    }
    if (all[0] == 0L) return 0xFF9E9E9E.toInt()
    val best = hues.maxBy { it[0] }.takeIf { it[0] * 5 >= all[0] } ?: all
    return (0xFF shl 24) or
        ((best[1] / best[0]).toInt() shl 16) or
        ((best[2] / best[0]).toInt() shl 8) or
        (best[3] / best[0]).toInt()
}

private val badgeOutlines = java.util.concurrent.ConcurrentHashMap<String, List<Pair<Float, Float>>>()

/** Badge outline in the unit square for [pos]; a teardrop's point faces the icon's centre. */
fun badgeOutline(shape: String, pos: String): List<Pair<Float, Float>> {
    if (shape != "teardrop") return shapeOutline(shape) ?: shapeOutline("circle")!!
    val key = "$shape|$pos"
    return badgeOutlines.getOrPut(key) {
        val o = shapeOutline(shape) ?: shapeOutline("circle")!!
        val mx = pos.endsWith("Right")
        val my = pos.startsWith("bottom") // the outline's point is at the bottom right
        o.map { (x, y) -> (if (mx) 1 - x else x) to (if (my) 1 - y else y) }
    }
}

/**
 * Icon size and label visibility for a [w]x[h] cell (px) holding an icon of [size] over a [labelH]-tall label, which
 * sits a tenth of the icon below it: the icon shrinks to fit, keeping an eleventh of the cell as air (as much as Nova
 * keeps); if that would halve it, the label goes first. Under a label a sixteenth of the cell stays as air, down to
 * half the icon, so a two-line label doesn't touch the icon in the row below (#178).
 */
fun fitIcon(size: Int, w: Int, h: Int, labelH: Int): Pair<Int, Boolean> {
    val bare = minOf(size, w - w / 11, h - h / 11).coerceAtLeast(0)
    val withLabel = minOf(size, w - w / 11, (h - labelH) * 10 / 11)
    val aired = minOf(withLabel, (h - labelH - h / 16) * 10 / 11).coerceAtLeast(size / 2)
    return if (labelH == 0) bare to true else if (withLabel >= size / 2) aired to true else bare to false
}

/** TalkBack can't drag: an item offers its menu (and on home "Move to page") as accessibility actions instead. */
fun accessibleActions(v: View, menu: () -> Unit, move: (() -> Unit)? = null) {
    v.accessibilityDelegate =
        object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(AccessibilityAction(R.id.action_menu, host.context.getString(R.string.a11y_menu)))
                if (move != null)
                    info.addAction(AccessibilityAction(R.id.action_move, host.context.getString(R.string.move_to_page)))
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?) =
                when {
                    action == R.id.action_menu -> {
                        menu()
                        true
                    }
                    action == R.id.action_move && move != null -> {
                        move()
                        true
                    }
                    else -> super.performAccessibilityAction(host, action, args)
                }
        }
}

/**
 * Soft icon-shape silhouette shown during the rare async decode of an uncached icon, so labels never float over blank
 * voids. Shared across drawer cells on the UI thread with zero bitmap allocations.
 */
class ShapePlaceholderDrawable(private val shape: String, color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private var path: android.graphics.Path? = null
    private var lastW = -1
    private var lastH = -1

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 0 || h <= 0) return
        if (path == null || w != lastW || h != lastH) {
            lastW = w
            lastH = h
            path = shapePath(shape, android.graphics.Rect(0, 0, w, h))
        }
        val dx = b.left.toFloat()
        val dy = b.top.toFloat()
        if (dx == 0f && dy == 0f) {
            canvas.drawPath(path!!, paint)
        } else {
            canvas.save()
            canvas.translate(dx, dy)
            canvas.drawPath(path!!, paint)
            canvas.restore()
        }
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: android.graphics.ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}

/** The icon drawn with an optional drop shadow and notification badge. */
class IconImage(context: Context, icon: Drawable, private val shadow: Boolean, val badgeStyle: BadgeStyle) :
    View(context) {
    var icon = icon
        set(v) {
            if (field === v) return
            field = v
            invalidate()
        }

    private var alphaAnim: android.animation.ObjectAnimator? = null

    private val liftPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 0 at rest, 1 held up by a long press: the icon casts a soft shadow (Android 9+, where a shape's shadow draws). */
    var lift = 0f
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }

    /** Set when the icons are in motion (Settings > Icon animations); null leaves the icon exactly as it was. */
    var motion: com.n4ssd.kairolauncher.home.MotionState? = null
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowShader: android.graphics.Shader? = null
    private var glowSize = 0
    private var glowColor = 0

    // Avoid allocating per-icon offscreen GPU saveLayers (and clipping badges outside view bounds) during alpha
    // reveals.
    override fun hasOverlappingRendering(): Boolean = false

    /** Cancels any in-flight reveal fade and restores full opacity (used when recycling a cell). */
    fun cancelReveal() {
        alphaAnim?.cancel()
        alphaAnim = null
        if (alpha != 1f) alpha = 1f
    }

    /**
     * Replaces a placeholder with a freshly decoded [d]. Uses a brief alpha reveal only when [animate] is true and the
     * view is attached, via a dedicated [ObjectAnimator] so it never cancels press-scale animations.
     */
    fun revealIcon(d: Drawable, animate: Boolean = true) {
        val wasPlaceholder = icon is ShapePlaceholderDrawable
        icon = d
        alphaAnim?.cancel()
        alphaAnim = null
        if (animate && wasPlaceholder && isAttachedToWindow && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            alpha = 0.25f
            alphaAnim =
                android.animation.ObjectAnimator.ofFloat(this, ALPHA, 0.25f, 1f).apply {
                    duration = 110L
                    start()
                }
        } else if (alpha != 1f) {
            alpha = 1f
        }
    }

    var badgeCount = 0
        set(v) {
            if (field == v) return
            val old = field
            field = v
            if (
                badgeStyle.roll &&
                    old > 0 &&
                    v > 0 &&
                    isAttachedToWindow &&
                    android.animation.ValueAnimator.areAnimatorsEnabled()
            )
                rollFrom(old, if (v > old) 1 else -1)
            invalidate()
        }

    // The badge's number rolling from the count it showed before: [rollT] runs 0 to 1, [rollDir] is 1 going up.
    private var rollFrom = 0
    private var rollDir = 1
    private var rollT = 1f
    private var rollAnim: android.animation.ValueAnimator? = null
    private var glassShade: android.graphics.Shader? = null
    private var glassRim: android.graphics.Shader? = null

    private fun rollFrom(old: Int, dir: Int) {
        rollFrom = old
        rollDir = dir
        rollAnim?.cancel()
        rollAnim =
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 340L
                interpolator = android.view.animation.OvershootInterpolator(1.1f)
                addUpdateListener {
                    rollT = it.animatedValue as Float
                    invalidate()
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(a: android.animation.Animator) {
                            rollT = 1f
                        }
                    },
                )
                start()
            }
    }

    var badgeIcon: Drawable? = null
        set(v) {
            if (field === v) return
            field = v
            invalidate()
        }

    private val badgeOutline = badgeOutline(badgeStyle.shape, badgeStyle.pos)
    private val badgeRect = android.graphics.Rect()
    private var badgePath: android.graphics.Path? = null // rebuilt only when the badge moves or resizes
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = 0x66000000 }
    private val shadowDst = android.graphics.RectF()
    /**
     * Blank pixels above and below this image inside its IconView; a badge never draws past them onto a neighbour's
     * label.
     */
    var roomUp = 0
    var roomDown = 0
    /** Pixels from this image to its page's left and right edges; a badge never draws past them, off the screen. */
    var roomLeft = Int.MAX_VALUE / 2
    var roomRight = Int.MAX_VALUE / 2

    /** The liquid effect's mesh while a finger stretches this icon (see [LiquidFx]); null at rest. */
    var liquid: LiquidMesh? = null
    private val liquidPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        LiquidFx.register(this)
    }

    override fun onDetachedFromWindow() {
        rollAnim?.cancel()
        rollT = 1f
        LiquidFx.unregister(this)
        super.onDetachedFromWindow()
    }

    /** The icon through its mesh: its picture, laid over the points as the springs moved them. */
    private fun drawLiquid(canvas: Canvas, l: Int, t: Int, s: Int, m: LiquidMesh, bmp: android.graphics.Bitmap) {
        val n = LiquidMesh.N
        for (i in 0..n) for (j in 0..n) {
            val p = i * (n + 1) + j
            m.verts[2 * p] = l + j * s / n.toFloat() + m.ox[p]
            m.verts[2 * p + 1] = t + i * s / n.toFloat() + m.oy[p]
        }
        canvas.drawBitmapMesh(bmp, n, n, m.verts, 0, null, 0, liquidPaint)
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height)
        if (s <= 0) return
        val l = (width - s) / 2
        val t = (height - s) / 2
        if (lift > 0f && android.os.Build.VERSION.SDK_INT >= 28) {
            // The shadow of a rounded square hidden under the icon: only its soft edge shows around and below.
            val d = resources.displayMetrics.density
            liftPaint.color = 0xFF000000.toInt()
            liftPaint.setShadowLayer(12 * d * lift, 0f, 6 * d * lift, ((0x66 * lift).toInt() shl 24))
            canvas.drawRoundRect(l + s * 0.12f, t + s * 0.12f, l + s * 0.88f, t + s * 0.88f, s * 0.2f, s * 0.2f, liftPaint)
        }
        val m = motion
        val moved = m != null && m.active
        if (moved) {
            val cx = l + s / 2f
            val cy = t + s / 2f
            if (m!!.glow > 0f) {
                // The glow's shader is made once for this size and colour; only its strength changes per frame.
                val ic = iconColor() and 0xFFFFFF
                if (glowShader == null || glowSize != s || glowColor != ic) {
                    glowShader =
                        android.graphics.RadialGradient(
                            0f,
                            0f,
                            s * 0.78f,
                            intArrayOf(ic or 0xC8000000.toInt(), ic or 0x60000000, 0),
                            floatArrayOf(0.3f, 0.6f, 1f),
                            android.graphics.Shader.TileMode.CLAMP,
                        )
                    glowSize = s
                    glowColor = ic
                }
                glowPaint.shader = glowShader
                glowPaint.alpha = (255 * m.glow.coerceIn(0f, 1f)).toInt()
                canvas.save()
                canvas.translate(cx, cy)
                canvas.drawCircle(0f, 0f, s * 0.78f, glowPaint)
                canvas.restore()
                glowPaint.shader = null
                glowPaint.alpha = 255
            }
            canvas.save()
            canvas.translate(0f, m.lift * s)
            canvas.scale(m.scale, m.scale, cx, cy)
        }
        if (shadow && icon !is ShapePlaceholderDrawable) {
            val entry =
                shadows[icon]
                    ?: if (!canvas.isHardwareAccelerated) {
                        (makeShadow(icon) ?: NO_SHADOW).also { shadows[icon] = it }
                    } else {
                        scheduleShadow(icon, this)
                        null
                    }
            if (entry != null && entry.bmp != null) {
                val scale = s / SHADOW_PX.toFloat()
                val left = l + entry.dx * scale
                val top = t + s / 30f + entry.dy * scale
                shadowDst.set(left, top, left + entry.bmp.width * scale, top + entry.bmp.height * scale)
                canvas.drawBitmap(entry.bmp, null, shadowDst, shadowPaint)
            }
        }
        val mesh = liquid
        val picture = if (mesh != null) LiquidFx.cached(icon, s) else null
        if (mesh != null && picture != null) drawLiquid(canvas, l, t, s, mesh, picture)
        else {
            icon.setBounds(l, t, l + s, t + s)
            if (swayX == 0f && swayY == 0f) icon.draw(canvas) else drawSwayed(canvas, l, t, s)
        }
        if (moved) canvas.restore()
        if (m != null && m.ring > 0f) {
            // A ripple leaving the icon when it is touched.
            glowPaint.shader = null
            glowPaint.style = Paint.Style.STROKE
            glowPaint.strokeWidth = s * 0.05f * (1f - m.ring)
            glowPaint.color = (iconColor() and 0xFFFFFF) or ((220 * (1f - m.ring)).toInt() shl 24)
            canvas.drawCircle(l + s / 2f, t + s / 2f, s * (0.5f + 0.5f * m.ring), glowPaint)
            glowPaint.style = Paint.Style.FILL
        }
        if (badgeCount <= 0 || badgeStyle.style == BadgeMode.OFF) return
        val r = s * 0.16f * badgeStyle.scale * (if (badgeStyle.style == BadgeMode.DOTS) 0.8f else 1.25f)
        // Sits half off the icon's corner; IconView lets it draw past the image (#82).
        // In the first or last column a 64 dp icon is 4 dp from the screen edge, which cut the badge off: it moves in
        // to fit.
        val over = r * 0.55f
        val cx =
            if (badgeStyle.pos.endsWith("Right")) l + s - r + minOf(over, width - l - s + roomRight.toFloat())
            else l + r - minOf(over, l + roomLeft.toFloat())
        // Vertically only as far as its own view's blank space, or it covers the label of the row above (or its own).
        val cy =
            if (badgeStyle.pos.startsWith("top")) t + r - minOf(r * 0.55f, roomUp.toFloat())
            else t + s - r + minOf(r * 0.55f, roomDown.toFloat())
        val l2 = (cx - r).toInt()
        val t2 = (cy - r).toInt()
        val r2 = (cx + r).toInt()
        val b2 = (cy + r).toInt()
        if (
            badgePath == null ||
                badgeRect.left != l2 ||
                badgeRect.top != t2 ||
                badgeRect.right != r2 ||
                badgeRect.bottom != b2
        ) {
            badgeRect.set(l2, t2, r2, b2)
            badgePath = outlinePath(badgeOutline, badgeRect)
            if (badgeStyle.glass) {
                glassShade =
                    android.graphics.LinearGradient(
                        0f,
                        t2.toFloat(),
                        0f,
                        b2.toFloat(),
                        intArrayOf(0x4DFFFFFF, 0x00FFFFFF, 0x38000000),
                        floatArrayOf(0f, 0.5f, 1f),
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                glassRim =
                    android.graphics.LinearGradient(
                        l2.toFloat(),
                        t2.toFloat(),
                        r2.toFloat(),
                        b2.toFloat(),
                        intArrayOf(0xF2FFFFFF.toInt(), 0x26FFFFFF, 0x1FFFFFFF, 0xB3FFFFFF.toInt()),
                        floatArrayOf(0f, 0.35f, 0.7f, 1f),
                        android.graphics.Shader.TileMode.CLAMP,
                    )
            }
        }
        val path = badgePath!!
        val dyn = badgeIcon
        if (badgeStyle.style == BadgeMode.DYNAMIC && dyn != null) {
            dyn.bounds = badgeRect
            canvas.save()
            canvas.clipPath(path)
            dyn.draw(canvas)
            canvas.restore()
            return
        }
        val fill = if (badgeStyle.fromIcon) iconColor() else badgeStyle.color
        paint.color = if (badgeStyle.glass) (fill and 0xFFFFFF) or 0xD6000000.toInt() else fill
        canvas.drawPath(path, paint)
        if (badgeStyle.glass) drawGlass(canvas, path, r)
        else if (badgeStyle.fromIcon) {
            // In the icon's own colour, a light rim keeps the badge apart from the corner it sits on.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(1f, r * 0.14f)
            paint.color = 0xE6FFFFFF.toInt()
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
        if (badgeStyle.style != BadgeMode.DOTS) {
            paint.color = onColor(fill) // readable on a bright badge (#82), by the same contrast rule as the rest
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = r * 1.2f
            paint.typeface = Typeface.DEFAULT_BOLD
            val baseline = cy - (paint.ascent() + paint.descent()) / 2
            if (badgeStyle.roll && rollT < 1f) {
                // The old number leaves one way as the new one comes from the other, clipped to the badge.
                canvas.save()
                canvas.clipPath(path)
                val shift = r * 1.1f * rollDir
                val color = paint.color
                paint.color = withAlpha(color, ((1f - rollT).coerceIn(0f, 1f) * 255).toInt())
                canvas.drawText(badgeText(rollFrom), cx, baseline - rollT * shift, paint)
                paint.color = withAlpha(color, (rollT.coerceIn(0f, 1f) * 255).toInt())
                canvas.drawText(badgeText(badgeCount), cx, baseline + (1f - rollT) * shift, paint)
                paint.color = color
                canvas.restore()
            } else canvas.drawText(badgeText(badgeCount), cx, baseline, paint)
        }
    }

    private fun badgeText(n: Int) = if (n > 99) "99+" else "$n"

    private fun withAlpha(color: Int, a: Int) = (color and 0xFFFFFF) or (a.coerceIn(0, 255) shl 24)

    /** The glass over a badge's tint: light from the top, a little shade below, and a rim that catches the light. */
    private fun drawGlass(canvas: Canvas, path: android.graphics.Path, r: Float) {
        paint.shader = glassShade
        canvas.drawPath(path, paint)
        paint.shader = glassRim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(1f, r * 0.12f)
        canvas.drawPath(path, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
    }

    /**
     * A held icon's sway (Wiggle "Held icon", home/SwayShadow.kt): how far its picture is off centre inside its own
     * shape, in px, up to [SWAY_MAX] of its size.
     */
    var swayX = 0f
    var swayY = 0f

    /** The icon's own pixels are its shape: its picture, a little larger, slides about inside them. */
    private fun drawSwayed(canvas: Canvas, l: Int, t: Int, s: Int) {
        val r = android.graphics.RectF(l.toFloat(), t.toFloat(), (l + s).toFloat(), (t + s).toFloat())
        val shape = canvas.saveLayer(r, null)
        icon.draw(canvas)
        canvas.saveLayer(r, swayPaint)
        canvas.translate(swayX, swayY)
        // Just enough larger to cover its shape where it moved, if that is as little as 75 % of the icon.
        val zoom = 1 + 2.8f * kotlin.math.hypot(swayX, swayY) / s
        canvas.scale(zoom, zoom, r.centerX(), r.centerY())
        icon.draw(canvas)
        canvas.restoreToCount(shape)
    }

    /**
     * Whether [icon] fills its shape (a backdrop all the way to its sides), so its picture can sway inside it; a bare
     * logo can't. UI thread only.
     */
    fun framed(): Boolean {
        val px = pixels16()
        return listOf(2 + 8 * 16, 13 + 8 * 16, 8 + 2 * 16, 8 + 13 * 16).all { px[it] ushr 24 > 0xC0 }
    }

    /** [icon]'s [mainColor], found once per icon drawable (icons are shared) from a 16 px copy. UI thread only. */
    fun iconColor(): Int = iconColors.getOrPut(icon) { mainColor(pixels16()) }

    /** [icon] as 16×16 pixels. */
    private fun pixels16(): IntArray {
        val old = android.graphics.Rect(icon.bounds)
        // A software canvas refuses icons held by the GPU only (HARDWARE_ICONS), a folder's too: drawn as a window is.
        val shot =
            snapshot(16, 16) {
                icon.setBounds(0, 0, 16, 16)
                icon.draw(it)
            }
        icon.bounds = old
        val bmp =
            if (shot.config != Bitmap.Config.HARDWARE) shot
            else shot.copy(Bitmap.Config.ARGB_8888, false).also { shot.recycle() }
        val px = IntArray(16 * 16).also { bmp.getPixels(it, 0, 16, 0, 0, 16, 16) }
        bmp.recycle()
        return px
    }

    companion object {
        /** How far a held icon's picture may sway off centre, as a share of its size. */
        const val SWAY_MAX = 0.06f
        private val swayPaint =
            Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN) }
        private const val SHADOW_PX = 64
        private val iconColors = java.util.WeakHashMap<Drawable, Int>()

        /**
         * Blurred ALPHA_8 shadow plus the offset returned by [Bitmap.extractAlpha] relative to the [SHADOW_PX] core.
         */
        private class ShadowBitmap(val bmp: Bitmap?, val dx: Int, val dy: Int)

        private val NO_SHADOW = ShadowBitmap(null, 0, 0)

        /**
         * Each icon's downscaled blurred ALPHA_8 shadow (~6 KB, drawn bilinearly at any icon size): icons are shared
         * across home/dock/drawer, so a recycled drawer view hits the cache immediately without recomputing. Dropped
         * with the icon or in [clearShadows]. UI thread only.
         */
        private val shadows = java.util.WeakHashMap<Drawable, ShadowBitmap>()
        private val shadowWaiters =
            java.util.WeakHashMap<Drawable, MutableList<java.lang.ref.WeakReference<IconImage>>>()
        private var shadowGeneration = 0
        private val ui = android.os.Handler(android.os.Looper.getMainLooper())
        private val shadowWorker =
            java.util.concurrent
                .ThreadPoolExecutor(
                    1,
                    1,
                    5L,
                    java.util.concurrent.TimeUnit.SECONDS,
                    java.util.concurrent.LinkedBlockingQueue(),
                ) { r ->
                    Thread(r, "kairo-shadow").apply {
                        isDaemon = true
                        priority = Thread.NORM_PRIORITY - 1
                    }
                }
                .apply { allowCoreThreadTimeOut(true) }

        /** Registers [view] as waiting for [icon]'s shadow and posts one background extraction after frame 1. */
        private fun scheduleShadow(icon: Drawable, view: IconImage) {
            val existing = shadowWaiters[icon]
            if (existing != null) {
                if (existing.none { it.get() === view }) existing += java.lang.ref.WeakReference(view)
                return
            }
            val list = ArrayList<java.lang.ref.WeakReference<IconImage>>(2)
            list += java.lang.ref.WeakReference(view)
            shadowWaiters[icon] = list
            val gen = shadowGeneration
            // Post to the main looper (not view.post, which drops work if this first view detaches) so extraction
            // starts after frame 1 finishes on RenderThread without stranding other attached views sharing [icon].
            ui.post { if (gen == shadowGeneration) startShadow(icon, gen) }
        }

        private fun startShadow(icon: Drawable, gen: Int) {
            if (gen != shadowGeneration || shadowWaiters[icon] == null) return // cleared before post ran
            val srcBmp = (icon as? android.graphics.drawable.BitmapDrawable)?.bitmap?.takeIf { !it.isRecycled }
            val clone = if (srcBmp == null) icon.constantState?.newDrawable()?.mutate() else null
            // Drawables with no constantState (FolderIcon, GlyphIcon): snapshot into an isolated 64x64 bitmap on the
            // UI thread (after frame 1) using snapshot() on API 35+ so hardware child icons render, then blur off it.
            val snapped =
                if (srcBmp == null && clone == null) {
                    runCatching {
                        snapshot(SHADOW_PX, SHADOW_PX) {
                            icon.setBounds(0, 0, SHADOW_PX, SHADOW_PX)
                            icon.draw(it)
                        }
                    }
                        .getOrNull()
                } else null
            if (srcBmp == null && clone == null && snapped == null) {
                shadowWaiters.remove(icon)
                shadows[icon] = NO_SHADOW
                return
            }
            shadowWorker.execute {
                val entry =
                    when {
                        srcBmp != null -> makeShadowFromBitmap(srcBmp)
                        snapped != null -> makeShadowFromBitmap(snapped, recycleInput = true)
                        else -> makeShadow(clone!!)
                    }
                ui.post {
                    if (gen != shadowGeneration) return@post
                    val waiters = shadowWaiters.remove(icon)
                    shadows[icon] = entry ?: NO_SHADOW
                    if (entry != null && waiters != null) {
                        for (ref in waiters) {
                            ref.get()?.let { v -> if (v.isAttachedToWindow && v.icon === icon) v.invalidate() }
                        }
                    }
                }
            }
        }

        private fun makeShadowFromBitmap(src: Bitmap, recycleInput: Boolean = false): ShadowBitmap? = runCatching {
            val sw =
                if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) ?: return null
                else src
            val scaled =
                if (sw.width == SHADOW_PX && sw.height == SHADOW_PX) sw
                else
                    Bitmap.createBitmap(SHADOW_PX, SHADOW_PX, Bitmap.Config.ARGB_8888).also { dst ->
                        Canvas(dst)
                            .drawBitmap(
                                sw,
                                null,
                                android.graphics.Rect(0, 0, SHADOW_PX, SHADOW_PX),
                                Paint(Paint.FILTER_BITMAP_FLAG),
                            )
                    }
            try {
                val radius = (SHADOW_PX / 24f).coerceAtLeast(0.5f)
                val offset = IntArray(2)
                val alpha =
                    scaled.extractAlpha(
                        Paint().apply { maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) },
                        offset,
                    )
                ShadowBitmap(alpha, offset[0], offset[1])
            } finally {
                if (scaled !== sw) scaled.recycle()
                if (sw !== src) sw.recycle()
                if (recycleInput && !src.isRecycled) src.recycle()
            }
        }
            .getOrNull()
            .also { if (it == null && recycleInput && !src.isRecycled) src.recycle() }

        private fun makeShadow(icon: Drawable): ShadowBitmap? = runCatching {
            (icon as? android.graphics.drawable.BitmapDrawable)
                ?.bitmap
                ?.takeIf { !it.isRecycled }
                ?.let {
                    return makeShadowFromBitmap(it)
                }
            // Drawables without constantState (e.g. FolderIcon holding hardware child bitmaps) need snapshot() on
            // API 35+, because Picture-based rendered() drops hardware bitmaps on Android 17.
            val r =
                if (icon.constantState == null)
                    snapshot(SHADOW_PX, SHADOW_PX) {
                        icon.setBounds(0, 0, SHADOW_PX, SHADOW_PX)
                        icon.draw(it)
                    }
                else
                    rendered(SHADOW_PX, SHADOW_PX) {
                        icon.setBounds(0, 0, SHADOW_PX, SHADOW_PX)
                        icon.draw(it)
                    }
            makeShadowFromBitmap(r, recycleInput = true)
        }
            .getOrNull()

        /** Releases cached blurred shadow bitmaps under memory pressure. UI thread only. */
        fun clearShadows() {
            shadowGeneration++
            shadows.clear()
            shadowWaiters.clear()
        }
    }
}

/**
 * Icon plus label. [badgeKey] is the package whose notifications badge it ("" for none, several joined by "|" for
 * folders). A swipe up on the icon calls [onSwipe], a swipe down [onSwipeDown] (icon swipe actions), when set.
 */
class IconView(
    context: Context,
    label: CharSequence,
    icon: Drawable,
    style: IconStyle,
    badge: BadgeStyle,
    badgeKey: String,
) : LinearLayout(context) {
    var badgeKey = badgeKey
        private set

    val image = IconImage(context, icon, style.iconShadow, badge)
    var onSwipe: (() -> Unit)? = null
    var onSwipeDown: (() -> Unit)? = null

    /** The long press has taken this icon up: the press feedback leaves it alone until the menu is gone. */
    var held = false

    /**
     * Press feedback: while a finger is down the icon sinks a little, slowly enough that a long press reads as it
     * building up, and springs back when let go unless a long press took it up ([held]). One for home and the drawer.
     */
    override fun setPressed(pressed: Boolean) {
        val was = isPressed
        super.setPressed(pressed)
        if (pressed == was || held || !PressFeel.on || !android.animation.ValueAnimator.areAnimatorsEnabled()) return
        if (pressed) image.animate().scaleX(0.94f).scaleY(0.94f).setDuration(350).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        else if (image.scaleX != 1f)
            image.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(android.view.animation.OvershootInterpolator(2f)).start()
    }
    private val sizePx = style.sizePx
    private val text: TextView? =
        if (!style.labels) null
        else
            TextView(context).apply {
                text = label
                maxLines = if (style.horizontal) 1 else style.lines
                // Every label takes all its lines, so a one-line label's icon lines up with a two-line one's (#75).
                minLines = maxLines
                typeface = style.typeface
                ellipsize = android.text.TextUtils.TruncateAt.END
                textSize = style.labelSize
                gravity = if (style.horizontal) Gravity.START else Gravity.TOP or Gravity.CENTER_HORIZONTAL
                // A little air between icon and label; touching labels look cramped.
                // Side air too, so a label that fills its cell doesn't run into the next one.
                val side = (3 * resources.displayMetrics.density).toInt()
                // Under the icon, the gap above the label follows the icon's fitted size (see onMeasure).
                if (style.horizontal) setPaddingRelative(style.sizePx / 3, 0, 0, 0) else setPadding(side, 0, side, 0)
                if (style.shadow) setShadowLayer(4f, 0f, 1f, 0xAA000000.toInt())
                setTextColor(style.labelColor)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }

    init {
        orientation = if (style.horizontal) HORIZONTAL else VERTICAL
        gravity = if (style.horizontal) Gravity.CENTER_VERTICAL else Gravity.CENTER
        contentDescription = label
        clipChildren = false // the badge pokes past the icon's corner
        addView(image, LayoutParams(sizePx, sizePx))
        text?.let { addView(it) }
    }

    /** TalkBack reads the badge's count too, which is otherwise only pixels. */
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        val n = image.badgeCount
        if (n <= 0 || image.badgeStyle.style == BadgeMode.OFF) return
        val count = resources.getQuantityString(R.plurals.a11y_notifications, n, n)
        if (android.os.Build.VERSION.SDK_INT >= 30) info.stateDescription = count
        else info.contentDescription = "$contentDescription, $count"
    }

    // A badge on a large icon reaches past its cell too, so the cell's container mustn't clip it either.
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (parent as? ViewGroup)?.clipChildren = false
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val label = text?.takeIf { it.visibility == VISIBLE && orientation == VERTICAL }
        image.roomUp = image.top
        image.roomDown = label?.let { it.top - image.bottom } ?: (height - image.bottom)
        // ponytail: only on home pages and the dock, and to the page's edge, not the screen's: a padded page moves an
        // edge badge in though there is room. Use the position on screen if drawer or folder icons ever reach the edge.
        val page = parent as? CellLayout // null while dragged or in a list: no edge to keep to
        image.roomLeft = if (page != null) l + image.left else Int.MAX_VALUE / 2
        image.roomRight = if (page != null) page.width - r + (width - image.right) else Int.MAX_VALUE / 2
    }

    /** Shows another app in this view, for lists that recycle their views. */
    fun bind(label: CharSequence, icon: Drawable, badgeKey: String) {
        image.animate().cancel()
        image.cancelReveal()
        if (image.scaleX != 1f) image.scaleX = 1f
        if (image.scaleY != 1f) image.scaleY = 1f
        text?.let { if (it.text != label) it.text = label }
        contentDescription = label
        image.icon = icon
        this.badgeKey = badgeKey
        if (visibility != VISIBLE) visibility = VISIBLE
    }

    /** Shrinks the icon (and drops the label) when the cell is too small for them, instead of clipping. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        if (orientation == VERTICAL) {
            fun avail(spec: Int) =
                if (MeasureSpec.getMode(spec) == MeasureSpec.UNSPECIFIED) 1 shl 24 else MeasureSpec.getSize(spec)
            val w = avail(widthSpec)
            val labelH =
                text?.run {
                    measure(
                        MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    )
                    measuredHeight
                } ?: 0
            val (s, showLabel) = fitIcon(sizePx, w, avail(heightSpec), labelH)
            text?.let {
                val v = if (showLabel) VISIBLE else GONE
                if (it.visibility != v) it.visibility = v
                (it.layoutParams as LayoutParams).topMargin = s / 10
            }
            val lp = image.layoutParams
            if (lp.width != s) lp.width = s
            if (lp.height != s) lp.height = s
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    /** Launcher3's press feedback: the icon grows to 1.1× while held, so a long-press visibly lifts it. */
    override fun dispatchSetPressed(pressed: Boolean) {
        super.dispatchSetPressed(pressed)
        val s = if (pressed) 1.1f else 1f
        image
            .animate()
            .scaleX(s)
            .scaleY(s)
            .setDuration(200)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }
}

/** Whether icons answer a press by sinking ("Fluid long press"); set when home is shown, from the setting. */
object PressFeel {
    var on = false
}
