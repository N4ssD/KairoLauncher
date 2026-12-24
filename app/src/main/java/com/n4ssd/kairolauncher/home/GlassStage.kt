package com.n4ssd.kairolauncher.home

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.SweepGradient
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.model.homeScreen
import com.n4ssd.kairolauncher.ui.blend
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the light of the glass comes from with the phone held upright: the top left. */
private const val LIGHT = (-0.75 * PI).toFloat()

/** The cards drawn at once: the page in front and one on either side. */
private const val CARDS = 3

/** The light's angle (radians) for gravity [gx], [gy] (m/s²) on the screen and home at page [position]. */
fun lightAngle(gx: Float, gy: Float, position: Float): Float =
    LIGHT + (gx / 9.81f).coerceIn(-1f, 1f) * 1.5f + ((gy / 9.81f).coerceIn(-1f, 1f) - 0.75f) * 0.7f + position * 0.8f

/**
 * What the hold-home edit mode shows behind home: the wallpaper out of focus, a pane of glass for each page that bends
 * the wallpaper at its rim and catches the light, and the glass of the page dots and of the buttons' bar. It sits under
 * home's icons, follows the shrunk pages frame by frame, and is only there while the pages are shrunk.
 *
 * The bending needs the wallpaper itself ([WallpaperCopy]) and Android 13. Without them the panes are drawn over the
 * phone's own wallpaper: dimmed around them, clear inside, with the same light on their rims.
 */
@SuppressLint("ViewConstructor")
class GlassStage(private val a: MainActivity) : View(a) {
    /** The page dots' capsule and the buttons' bar, and the layer that holds both and fades out with them. */
    var capsule: View? = null
    var bar: View? = null
    var veil: View? = null

    private val d = a.dp
    private var glass: Glass? = null
    private var angle = LIGHT
    private var gx = 0f
    private var gy = 0.75f * 9.81f
    private var page = -1
    private var lit = 0L

    /** The wallpaper's own colour, light: Android 12's palette, else the theme's accent. */
    private val tint =
        if (Build.VERSION.SDK_INT >= 31) a.getColor(android.R.color.system_accent1_200)
        else blend(a.m3.primary, Color.WHITE, 0.45f)

    /** Each card: centre, half sides, corner, scale of what shows in it, how far back it stands, what's at its centre. */
    private val cards = FloatArray(CARDS * CARD)
    private val panes = FloatArray(2 * PANE)
    private val before = FloatArray(cards.size + panes.size + 3)
    private val now = FloatArray(before.size)

    // Nothing tells when a page has moved, so the cards are placed again before each frame, and drawn if they changed.
    private val follow =
        ViewTreeObserver.OnPreDrawListener {
            place()
            if (!now.contentEquals(before)) {
                now.copyInto(before)
                invalidate()
            }
            true
        }

    private val tilt =
        object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                gx += (e.values[0] - gx) * 0.12f
                gy += (e.values[1] - gy) * 0.12f
                if (abs(target() - angle) > 0.02f) postInvalidateOnAnimation()
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }

    private val moves = a.looks.on("glassTilt")

    private fun position() = if (a.workspace.width > 0) a.workspace.scrollX / a.workspace.width.toFloat() else 0f

    private fun target() = if (moves) lightAngle(gx, gy, position()) else LIGHT

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        if (Build.VERSION.SDK_INT >= 33) {
            val screen = a.homeScreen()
            val app = a.applicationContext
            Thread {
                    val picture = runCatching { WallpaperCopy.load(app, screen) }.getOrNull() ?: return@Thread
                    post { if (isAttachedToWindow) glass = Glass(picture, tint).also { invalidate() } }
                }
                .start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(follow)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(follow)
        listen(false)
        glass = null
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        listen(isVisible)
    }

    private fun listen(on: Boolean) {
        val sensors = a.getSystemService(SensorManager::class.java) ?: return
        sensors.unregisterListener(tilt)
        if (!on || !moves || a.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode) return
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(tilt, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t

    /** Works out where every pane is, from the views themselves, into [now]. */
    private fun place() {
        val ws = a.workspace
        val e = a.drag.spring.coerceIn(0f, 1f)
        cards.fill(0f)
        panes.fill(0f)
        if (ws.width > 0 && width > 0) {
            var x0 = 0f
            var y0 = 0f
            var v: View = ws
            while (v !== a.root) {
                x0 += v.left
                y0 += v.top
                v = v.parent as? View ?: return
            }
            val s = ws.scaleX
            // The point of the screen that shrinking leaves in place, for the pages and the wallpaper alike.
            val px = x0 + ws.pivotX
            val py = y0 + ws.pivotY
            val air = 4 * d
            // Furthest first: the page in front is drawn last.
            val shown =
                (0 until ws.childCount)
                    .map { ws.getChildAt(it) }
                    .map { it to (it.left + it.width / 2f - ws.scrollX + it.translationX - ws.width / 2f) }
                    .sortedBy { abs(it.second) }
                    .take(CARDS)
                    .asReversed()
            shown.forEachIndexed { i, (c, off) ->
                val k = c.scaleX
                val cx = px + (ws.width / 2f + off - ws.pivotX) * s
                val cy = py + (c.top + c.height / 2f - ws.pivotY) * s
                val back = (abs(off) / ws.width).coerceIn(0f, 1f)
                // At rest the pane is larger than the screen, its rim out of sight.
                val out = 34 * d
                val o = i * CARD
                cards[o] = mix(width / 2f + off, cx, e)
                cards[o + 1] = mix(height / 2f, cy, e)
                cards[o + 2] = mix(width / 2f + out, c.width / 2f * s * k + air, e)
                cards[o + 3] = mix(height / 2f + out, c.height / 2f * s * k + air, e)
                cards[o + 4] = mix(38 * d, 30 * d, e)
                cards[o + 5] = s * k
                cards[o + 6] = back
                // What the wallpaper has at the pane's centre, had the page not been moved aside.
                cards[o + 7] = px + (cards[o] - off * s - px) / s
                cards[o + 8] = py + (cards[o + 1] - py) / s
                cards[o + 9] = if (Build.VERSION.SDK_INT >= 29) c.transitionAlpha else 1f
            }
            val near = position().roundToInt()
            if (near != page) {
                if (page >= 0 && e == 1f) a.root.tick()
                page = near
            }
            pane(capsule, 0, 0.5f)
            pane(bar, PANE, 0f)
        }
        cards.copyInto(now)
        panes.copyInto(now, cards.size)
        now[cards.size + panes.size] = e
        now[cards.size + panes.size + 1] = position()
        now[cards.size + panes.size + 2] = if (glass == null) 0f else 1f
    }

    /** The glass under [v]: its place on the screen, its corner ([round] of its height, or the bar's own), its strength. */
    private fun pane(v: View?, at: Int, round: Float) {
        val layer = veil ?: return
        if (v == null || !v.isAttachedToWindow || v.width == 0) return
        var x = 0f
        var y = 0f
        var p: View = v
        while (p !== a.root) {
            x += p.left + p.translationX
            y += p.top + p.translationY
            p = p.parent as? View ?: return
        }
        panes[at] = x + v.width / 2f
        panes[at + 1] = y + v.height / 2f
        panes[at + 2] = v.width / 2f
        panes[at + 3] = v.height / 2f
        panes[at + 4] = if (round > 0f) v.height * round else 28 * d
        panes[at + 5] = layer.alpha
    }

    override fun onDraw(canvas: Canvas) {
        val e = a.drag.spring.coerceIn(0f, 1f)
        if (e == 0f) return
        // The light swings to its place over the same time at any frame rate.
        val to = target()
        val t = drawingTime
        angle += (to - angle) * (1 - exp(-(t - lit).coerceIn(4, 1000) / 80f))
        lit = t
        if (abs(to - angle) > 0.004f) postInvalidateOnAnimation() else angle = to
        val g = glass
        if (Build.VERSION.SDK_INT >= 33 && g != null && canvas.isHardwareAccelerated) {
            g.draw(canvas, width.toFloat(), height.toFloat(), e, d, angle, cards, panes)
        } else plain(canvas, e)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hole = Path()
    private val box = RectF()

    /** The panes without the wallpaper at hand: a shade around them, clear glass, and light on the rims. */
    private fun plain(canvas: Canvas, e: Float) {
        hole.reset()
        hole.fillType = Path.FillType.EVEN_ODD
        hole.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        val front = (CARDS - 1) * CARD
        if (cards[front + 2] > 0f) {
            cardBox(front)
            hole.addRoundRect(box, cards[front + 4], cards[front + 4], Path.Direction.CW)
        }
        paint.style = Paint.Style.FILL
        paint.color = shade(0x99, e)
        canvas.drawPath(hole, paint)
        for (i in 0 until CARDS) {
            val o = i * CARD
            if (cards[o + 2] <= 0f) continue
            cardBox(o)
            val strength = e * cards[o + 9] * (1 - 0.6f * cards[o + 6])
            rim(canvas, cards[o + 4], strength, 1.6f * d)
            box.inset(9 * d, 9 * d)
            rim(canvas, maxOf(0f, cards[o + 4] - 9 * d), strength * 0.35f, 0.75f * d)
        }
        for (o in intArrayOf(0, PANE)) {
            if (panes[o + 2] <= 0f) continue
            box.set(
                panes[o] - panes[o + 2], panes[o + 1] - panes[o + 3], panes[o] + panes[o + 2], panes[o + 1] + panes[o + 3],
            )
            paint.style = Paint.Style.FILL
            paint.color = 0x2A2A30 or ((0xB3 * panes[o + 5]).roundToInt() shl 24)
            canvas.drawRoundRect(box, panes[o + 4], panes[o + 4], paint)
            rim(canvas, panes[o + 4], panes[o + 5] * 0.7f, d)
        }
    }

    private fun shade(most: Int, e: Float) = (most * e).roundToInt() shl 24

    private fun cardBox(o: Int) =
        box.set(cards[o] - cards[o + 2], cards[o + 1] - cards[o + 3], cards[o] + cards[o + 2], cards[o + 1] + cards[o + 3])

    private val turn = Matrix()

    private fun rim(canvas: Canvas, corner: Float, strength: Float, width: Float) {
        val lit = blend(tint, Color.WHITE, 0.5f)
        val dim = lit and 0xFFFFFF or (0x59 shl 24)
        val sweep = SweepGradient(0f, 0f, intArrayOf(lit, dim, dim, lit, dim, dim, lit), floatArrayOf(0f, .14f, .36f, .5f, .64f, .86f, 1f))
        turn.setRotate((angle * 180 / PI).toFloat())
        turn.postTranslate(box.centerX(), box.centerY())
        sweep.setLocalMatrix(turn)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = Color.BLACK
        paint.shader = sweep
        paint.alpha = (255 * strength.coerceIn(0f, 1f)).roundToInt()
        canvas.drawRoundRect(box, corner, corner, paint)
        paint.shader = null
        paint.alpha = 255
    }

    /**
     * The real glass, on the graphics chip. Everything flat is plain pictures (the wallpaper out of focus, a page's own
     * piece of it, the dark glass of the pages beside); only the rims, where the glass bends, are worked out pixel by
     * pixel, each in a pass over its own surroundings.
     */
    @TargetApi(33)
    private class Glass(private val picture: Picture, tint: Int) {
        private val rim = RuntimeShader(HELPERS + RIM)
        private val pane = RuntimeShader(HELPERS + PANE_GLASS)
        private val rimPaint = Paint().apply { shader = rim }
        private val panePaint = Paint().apply { shader = pane }
        private val sharp = Paint()
        private val soft = Paint()
        private val far = Paint()

        /** The far wallpaper seen through dark glass: 0.42 of its light, and a little of the glass's own. */
        private val dark =
            Paint().apply {
                val own = 0.035f * 255
                colorFilter =
                    ColorMatrixColorFilter(
                        floatArrayOf(.42f, 0f, 0f, 0f, own, 0f, .42f, 0f, 0f, own, 0f, 0f, .42f, 0f, own, 0f, 0f, 0f, 1f, 0f),
                    )
            }
        private val night = Paint()
        private val zoom = systemZoom()
        private val light = floatArrayOf(Color.red(tint) / 255f, Color.green(tint) / 255f, Color.blue(tint) / 255f)
        private val middle = Rect()
        private var w = 0f
        private var h = 0f

        /** [b] over the whole screen, as Android shows the wallpaper. */
        private fun over(b: Bitmap): Shader {
            val s = maxOf(w / b.width, h / b.height) * zoom
            val m = Matrix()
            m.setScale(s, s)
            m.postTranslate((w - b.width * s) / 2, (h - b.height * s) / 2)
            return BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                setLocalMatrix(m)
            }
        }

        private fun fit(width: Float, height: Float) {
            if (w == width && h == height) return
            w = width
            h = height
            sharp.shader = over(picture.sharp)
            soft.shader = over(picture.soft)
            far.shader = over(picture.far)
            dark.shader = far.shader
            for (s in listOf(rim, pane)) {
                s.setInputShader("far", far.shader)
                s.setFloatUniform("tint", light)
            }
            rim.setInputShader("sharp", sharp.shader)
            // Darker towards the bottom, where the buttons are.
            night.shader =
                LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(0x24000000, 0x24000000, 0x3B000000, 0x6B000000, 0x9C000000.toInt(), 0xB3000000.toInt()),
                    floatArrayOf(0f, .15f, .36f, .575f, .79f, 1f), Shader.TileMode.CLAMP,
                )
        }

        private fun Canvas.fill(p: Paint, strength: Float) {
            val a = (255 * strength).roundToInt()
            if (a <= 0) return
            p.alpha = a
            drawPaint(p)
        }

        fun draw(
            canvas: Canvas,
            width: Float,
            height: Float,
            e: Float,
            unit: Float,
            angle: Float,
            cards: FloatArray,
            panes: FloatArray,
        ) {
            fit(width, height)
            // It comes in over the real wallpaper in the first moments, the two being one and the same picture then.
            val there = smooth(0f, 0.22f, e)
            val front = (CARDS - 1) * CARD
            canvas.save()
            if (inside(cards, front, unit)) canvas.clipOutRect(middle)
            val near = smooth(0f, 0.35f, e)
            val away = smooth(0.35f, 1f, e)
            if (near < 1f) canvas.fill(sharp, there)
            if (away < 1f) canvas.fill(soft, there * near)
            canvas.fill(far, away)
            canvas.fill(night, e)
            canvas.restore()
            for (s in listOf(rim, pane)) {
                s.setFloatUniform("u", unit)
                s.setFloatUniform("light", cos(angle), sin(angle))
            }
            for (i in 0 until CARDS) card(canvas, cards, i * CARD, e, there, unit)
            for (i in 0 until 2) glassPane(canvas, panes, i * PANE, unit)
        }

        /** Whether card [o] shows, its [middle] being what lies clear of its rim and corners. */
        private fun inside(cards: FloatArray, o: Int, unit: Float): Boolean {
            val x = cards[o + 2] - 20 * unit
            val y = cards[o + 3] - 20 * unit
            if (x <= 0f || y <= 0f) return false
            middle.set(
                (cards[o] - x).roundToInt(), (cards[o + 1] - y).roundToInt(),
                (cards[o] + x).roundToInt(), (cards[o + 1] + y).roundToInt(),
            )
            return true
        }

        private fun card(canvas: Canvas, cards: FloatArray, o: Int, e: Float, there: Float, unit: Float) {
            if (!inside(cards, o, unit)) return
            val seen = cards[o + 9]
            val s = cards[o + 5]
            val back = cards[o + 6] * e
            canvas.save()
            canvas.clipRect(middle)
            if (back < 1f) {
                canvas.save()
                canvas.translate(cards[o] - cards[o + 7] * s, cards[o + 1] - cards[o + 8] * s)
                canvas.scale(s, s)
                canvas.fill(sharp, there * seen)
                canvas.restore()
            }
            canvas.fill(dark, there * seen * back)
            canvas.restore()
            rim.setFloatUniform("card", cards[o], cards[o + 1], cards[o + 2], cards[o + 3])
            rim.setFloatUniform("mid", cards[o + 7], cards[o + 8])
            rim.setFloatUniform("look", cards[o + 4], s, back, seen)
            rim.setFloatUniform("e", e, there)
            canvas.save()
            canvas.clipOutRect(middle)
            around(canvas, cards[o], cards[o + 1], cards[o + 2] + 40 * unit, cards[o + 3] + 40 * unit, rimPaint)
            canvas.restore()
        }

        private fun glassPane(canvas: Canvas, panes: FloatArray, o: Int, unit: Float) {
            if (panes[o + 2] <= 0f || panes[o + 5] <= 0f) return
            pane.setFloatUniform("card", panes[o], panes[o + 1], panes[o + 2], panes[o + 3])
            pane.setFloatUniform("look", panes[o + 4], panes[o + 5])
            around(canvas, panes[o], panes[o + 1], panes[o + 2] + 24 * unit, panes[o + 3] + 24 * unit, panePaint)
        }

        private fun around(canvas: Canvas, x: Float, y: Float, halfW: Float, halfH: Float, p: Paint) =
            canvas.drawRect(maxOf(0f, x - halfW), maxOf(0f, y - halfH), minOf(w, x + halfW), minOf(h, y + halfH), p)
    }

    private companion object {
        /** Numbers kept for a card and for a pane (see [cards] and [panes]). */
        const val CARD = 10
        const val PANE = 6

        /** Android draws the wallpaper behind home a little larger than the screen; 1 where it doesn't say by how much. */
        @SuppressLint("DiscouragedApi")
        fun systemZoom(): Float =
            runCatching {
                    val r = Resources.getSystem()
                    r.getFloat(r.getIdentifier("config_wallpaperMaxScale", "dimen", "android"))
                }
                .getOrDefault(1f)
                .coerceIn(1f, 1.5f)

        fun smooth(from: Float, to: Float, x: Float): Float {
            val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }

        /** What both glasses share: the distance to a rounded box, the way its edge faces, and where the light sparks. */
        const val HELPERS =
            """
uniform shader far;
uniform float4 card;
uniform float2 light;
uniform float3 tint;
uniform float u;

float box(float2 a, float r) {
    return min(max(a.x, a.y), 0.0) + length(max(a, float2(0.0))) - r;
}
float2 slope(float2 q, float2 a) {
    float2 s = float2(q.x < 0.0 ? -1.0 : 1.0, q.y < 0.0 ? -1.0 : 1.0);
    if (a.x > 0.0 && a.y > 0.0) return s * normalize(a);
    return a.x > a.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}
float line(float d, float w) { return exp(-d * d / (w * w)); }
"""

        /**
         * The rim of a page's card, inside and just outside it. Inside, the wallpaper shrunk with the page is bent as by
         * a lens, each colour a little more than the last; on the edge two thin lines, bright where the light meets
         * them; around it a shade, and the light's colour glowing.
         */
        const val RIM =
            """
uniform shader sharp;
uniform float2 mid;
uniform float4 look;
uniform float2 e;

half4 main(float2 q) {
    float2 o = q - card.xy;
    float2 a = abs(o) - card.zw + look.x;
    float d = box(a, look.x);
    float2 n = slope(o, a);
    float k = look.z;
    float on = look.w * e.x;
    float within = smoothstep(0.7, -0.7, d) * look.w * e.y;
    float band = 10.0 * u;
    float l = clamp(1.0 + d / band, 0.0, 1.0);
    float turn = dot(n, light);
    float facing = max(turn, 0.0) + 0.6 * max(-turn, 0.0);
    float aim = dot(normalize(o / card.zw + float2(1e-4)), light);
    float f = pow(abs(aim), 7.0) * (aim > 0.0 ? 1.0 : 0.8);

    float t = l * l * 26.0 * u * e.x * (1.0 - 0.5 * k);
    float2 z = mid + o / look.y;
    float2 b = n * t / look.y;
    float3 g = float3(sharp.eval(z - b * 0.8).r, sharp.eval(z - b).g, sharp.eval(z - b * 1.22).b);
    g = mix(g, far.eval(q - n * t).rgb * 0.42 + 0.035, k);
    g += e.x * (1.0 - 0.72 * k) * (l * l * 0.1 + line(d + band, 0.7 * u) * (0.16 + 0.3 * f)
        + line(d + band * 0.62, 1.6 * u) * 0.16 * facing);

    float shade = 0.42 * on * exp(-max(d, 0.0) / (12.0 * u)) * smoothstep(40.0 * u, 24.0 * u, d);
    float4 c = mix(float4(0.0, 0.0, 0.0, shade), float4(clamp(g, 0.0, 1.0), 1.0), within);
    float edge = on * line(d + 1.2 * u, 1.05 * u) * (0.4 + 0.3 * facing + 0.3 * f) * (1.0 - 0.58 * k);
    c = mix(c, float4(mix(float3(1.0), tint, 0.55), 1.0), edge);
    float3 glow = tint * tint * 1.2 * on * (1.0 - k)
        * (f * line(d + 2.0 * u, 2.6 * u) * 0.55 + f * f * exp(-abs(d) / (8.0 * u)) * smoothstep(40.0 * u, 24.0 * u, d) * 0.75);
    c.rgb += (1.0 - c.rgb) * clamp(glow, 0.0, 1.0);
    c.a = max(c.a, max(c.r, max(c.g, c.b)));
    return half4(c);
}
"""

        /** The dark glass under the page dots and the buttons: the far wallpaper bent at a rim lit from above. */
        const val PANE_GLASS =
            """
uniform float2 look;

half4 main(float2 q) {
    float2 o = q - card.xy;
    float2 a = abs(o) - card.zw + look.x;
    float d = box(a, look.x);
    float2 n = slope(o, a);
    float within = smoothstep(0.7, -0.7, d);
    float l = clamp(1.0 + d / (9.0 * u), 0.0, 1.0);
    float3 g = far.eval(q - n * l * l * 30.0 * u).rgb * 0.36 + 0.05 + l * l * 0.05;
    float shade = 0.35 * exp(-max(d, 0.0) / (8.0 * u)) * smoothstep(24.0 * u, 12.0 * u, d);
    float4 c = mix(float4(0.0, 0.0, 0.0, shade), float4(g, 1.0), within);
    float aim = dot(normalize(o / card.zw + float2(1e-4)), light);
    float edge = line(d + 0.9 * u, 0.85 * u) * (0.24 + 0.3 * max(-n.y, 0.0) + 0.35 * pow(abs(aim), 5.0));
    c = mix(c, float4(mix(float3(1.0), tint, 0.25), 1.0), edge);
    return half4(c * look.y);
}
"""
    }
}
