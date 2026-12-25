package com.n4ssd.kairolauncher.icons

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The thin-line drawings of the signs on rows, on a 24-unit grid with 2-unit strokes, each with a movement of its own.
 * [draw] paints the sign [t] seconds into its movement (below 0 at rest), [s] being how far a sign that changes state has
 * gone to the other one, 0 to 1 (it may overshoot).
 */
internal object LiveArt {
    /** How long the movement of [name] lasts, in seconds. */
    fun length(name: String) =
        when (name) {
            "floppy", "download" -> 1.6f
            "delete" -> 1.25f
            "notifications" -> 1.2f
            else -> 1f
        }

    private val SIGNS =
        setOf(
            "apps", "badge", "carousel", "clock", "delete", "dock", "down", "download", "drag", "flashlight", "floppy", "folder",
            "folders", "gesture", "globe", "grid2", "hand", "hide", "home", "homecheck", "image", "info", "link", "lock", "mic",
            "moon", "notifications", "palette", "person", "pin", "play", "power", "radar", "recents", "refresh", "rows_list",
            "search", "settings", "shield", "show", "sparkle", "speaker", "sun", "tabs", "theme", "unlock", "up", "widgets",
            "apps_fine", "bolt", "briefcase", "columns", "dotcircle", "drop", "frost", "full", "half", "layers", "letters", "lines",
            "next", "padding", "pause", "resize", "return", "rows_stack", "shape_card", "shape_disc", "shape_rounded", "sort", "star",
            "vertical", "window", "right",
        )

    /** Whether [name] has a line drawing here. */
    fun has(name: String) = name in SIGNS

    private val parsed = HashMap<String, Path>()
    private val tmp = Path()
    private val part = Path()
    private val measure = PathMeasure()
    private val moves = Matrix()
    private val box = RectF()

    private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

    private fun ease(k: Float) = k * k * (3 - 2 * k)

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

    /** Past its mark, then back onto it. */
    private fun back(k: Float): Float {
        val c = 1.9f
        return 1 + (c + 1) * (k - 1).pow(3) + c * (k - 1).pow(2)
    }

    /** Up and down again between [a] and [b] seconds. */
    private fun hop(t: Float, a: Float, b: Float) = if (t < 0) 0f else sin(PI.toFloat() * seg(t, a, b))

    /** 1 at rest; gone by [gone] seconds, then back from [from] to [to], a little past its mark. */
    private fun again(t: Float, gone: Float, from: Float, to: Float) =
        if (t < 0) 1f else if (t < from) 1 - ease(seg(t, 0f, gone)) else back(seg(t, from, to))

    /** A swinging that dies away. */
    private fun swing(t: Float, rate: Float, decay: Float = 3.4f) =
        if (t < 0) 0f else sin(t * rate) * exp(-t * decay) * (1 - seg(t, 0.75f, 1f))

    fun draw(c: Canvas, p: Paint, name: String, s: Float, t: Float) {
        val alpha = p.alpha
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        fun path(d: String) = c.drawPath(parsed.getOrPut(d) { SvgPath.parse(d) }, p)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, p)
        fun ring(x: Float, y: Float, r: Float) = c.drawCircle(x, y, r, p)
        fun dot(x: Float, y: Float, r: Float) {
            p.style = Paint.Style.FILL
            c.drawCircle(x, y, r, p)
            p.style = Paint.Style.STROKE
        }
        fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) {
            box.set(x, y, x + w, y + h)
            c.drawRoundRect(box, r, r, p)
        }
        fun fade(k: Float) {
            p.alpha = (alpha * k.coerceIn(0f, 1f)).toInt()
        }
        fun moved(dx: Float = 0f, dy: Float = 0f, turn: Float = 0f, px: Float = 12f, py: Float = 12f, size: Float = 1f, body: () -> Unit) {
            c.save()
            c.translate(dx, dy)
            if (turn != 0f) c.rotate(turn, px, py)
            if (size != 1f) c.scale(size, size, px, py)
            body()
            c.restore()
        }
        /** The first [k] of the way along [d]: a stroke drawing itself. */
        fun drawn(d: String, k: Float) {
            if (k <= 0.001f) return
            measure.setPath(parsed.getOrPut(d) { SvgPath.parse(d) }, false)
            part.rewind()
            measure.getSegment(0f, measure.length * min(1f, k), part, true)
            c.drawPath(part, p)
        }

        when (name) {
            "floppy", "download" -> {
                var y = 0f
                var o = 1f
                var k = 0f
                var ko = 0f
                var tray = 0f
                if (t >= 0) {
                    if (t < 1.3f) {
                        y = -2.5f * hop(t, 0f, 0.14f) + 9 * seg(t, 0f, 0.34f).pow(3)
                        o = 1 - seg(t, 0.24f, 0.34f)
                        k = 1 - (1 - seg(t, 0.36f, 0.66f)).pow(3)
                        ko = 1 - seg(t, 1.1f, 1.3f)
                        tray = 1.8f * hop(t, 0.3f, 0.55f)
                    } else {
                        y = lerp(-7f, 0f, back(seg(t, 1.3f, 1.6f)))
                        o = seg(t, 1.3f, 1.45f)
                    }
                }
                moved(dy = tray) { path("M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3") }
                if (o > 0f) {
                    fade(o)
                    moved(dy = y) { path("M12 4v11M7.5 10.5L12 15l4.5-4.5") }
                }
                if (k > 0f && ko > 0f) {
                    fade(ko)
                    drawn("M7 9.5l3.5 3.5 6.5-7", k)
                }
            }
            "delete" -> {
                var k = 0f
                var w = 0f
                if (t >= 0) {
                    k = back(seg(t, 0.04f, 0.34f)) * (1 - ease(seg(t, 0.82f, 1.05f)))
                    w = sin((t - 0.2f) * 26) * 7 * hop(t, 0.2f, 0.75f)
                }
                moved(turn = w, py = 20f) { path("M6 8l1 11a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-11M10 11.5v5M14 11.5v5") }
                moved(dx = 1.5f * k, dy = -3.5f * k, turn = 32 * k, px = 20f, py = 7f) { path("M4 7h16M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2") }
            }
            "refresh" -> {
                val a = if (t < 0) 0f else 360 * back(seg(t, 0f, 0.85f))
                moved(turn = a, size = 1 - 0.12f * hop(t, 0f, 0.7f)) {
                    path("M3 12a9 9 0 0 1 15.5-6.2L21 8M21 3v5h-5M21 12a9 9 0 0 1-15.5 6.2L3 16M3 21v-5h5")
                }
            }
            "show", "hide" -> {
                // "show" is an open eye that shuts; "hide" a shut one that opens.
                val shut = if (name == "hide") 1 - s else s
                val k = shut.coerceIn(0f, 1f)
                val y = lerp(4.7f, 19.3f, shut)
                tmp.rewind()
                tmp.moveTo(2f, 12f)
                tmp.cubicTo(6f, y, 18f, y, 22f, 12f)
                c.drawPath(tmp, p)
                fade(1 - seg(k, 0.6f, 1f))
                path("M2 12c4 7.3 16 7.3 20 0")
                fade(1f)
                val r = 3 * (1 - seg(k, 0f, 0.6f))
                if (r > 0.1f) dot(12f, 12f, r)
                val n = max(0f, (shut - 0.6f) / 0.4f) * 2.6f
                if (n > 0.05f) {
                    line(6.5f, 16f, 6.5f - 0.6f * n, 16f + 0.9f * n)
                    line(12f, 17.5f, 12f, 17.5f + 1.1f * n)
                    line(17.5f, 16f, 17.5f + 0.6f * n, 16f + 0.9f * n)
                }
            }
            "lock" -> {
                // The shackle jumps open and snaps shut again.
                val lift = if (t < 0) 0f else ease(seg(t, 0f, 0.2f)) * (1 - back(seg(t, 0.42f, 0.66f)))
                val jolt = 1.2f * hop(t, 0.5f, 0.75f)
                moved(dy = -2.6f * lift + jolt) { drawn("M8 11V7a4 4 0 0 1 8 0v4", 1 - 0.16f * lift.coerceIn(0f, 1f)) }
                moved(dy = jolt) {
                    rect(5f, 11f, 14f, 10f, 2.5f)
                    dot(12f, 16f, 1.4f + 0.6f * hop(t, 0.45f, 0.8f))
                }
            }
            "unlock" -> {
                moved(turn = 16 * swing(t, 18f), px = 8f, py = 11f) { path("M8 11V7a4 4 0 0 1 7.7-1.5") }
                rect(5f, 11f, 14f, 10f, 2.5f)
                dot(12f, 16f, 1.4f + 0.6f * hop(t, 0.1f, 0.6f))
            }
            "notifications" -> {
                val env = if (t < 0) 0f else exp(-t * 3.4f) * (1 - seg(t, 0.9f, 1.2f))
                val a = if (t < 0) 0f else 24 * sin(t * 19) * env
                moved(turn = a, py = 4f) {
                    path("M6 9a6 6 0 0 1 12 0c0 7 3 7 3 9H3c0-2 3-2 3-9")
                    moved(dx = if (t < 0) 0f else 3.4f * sin(t * 19 - 1.3f) * env * ease(seg(t, 0f, 0.14f))) { path("M10 21a2.2 2.2 0 0 0 4 0") }
                }
                val o = hop(t, 0.08f, 0.75f)
                if (o > 0f) {
                    fade(o)
                    path("M2.5 8a10 10 0 0 1 3-5M21.5 8a10 10 0 0 0-3-5")
                }
            }
            "theme" -> {
                // A moon that becomes a sun.
                val k = s.coerceIn(0f, 1f)
                tmp.rewind()
                tmp.addCircle(12f, 12f, lerp(9f, 4.8f, s), Path.Direction.CW)
                part.rewind()
                part.addCircle(lerp(17f, 30f, k), lerp(8f, -6f, k), 7f, Path.Direction.CW)
                tmp.op(part, Path.Op.DIFFERENCE)
                p.style = Paint.Style.FILL
                c.drawPath(tmp, p)
                p.style = Paint.Style.STROKE
                if (k > 0.01f) {
                    fade(k)
                    moved(turn = -90 * (1 - s), size = lerp(0.4f, 1f, max(0f, s))) {
                        for (n in 0 until 8) {
                            val a = n * PI.toFloat() / 4
                            line(12 + 8 * cos(a), 12 + 8 * sin(a), 12 + 10.2f * cos(a), 12 + 10.2f * sin(a))
                        }
                    }
                }
            }
            "folder" -> {
                path("M3 18V7a2 2 0 0 1 2-2h4l2 2.5h8a2 2 0 0 1 2 2V10")
                if (s > 0.01f) {
                    fade(s * 1.5f)
                    moved(dy = -6.5f * s) { path("M8 14V9h8v5") }
                    fade(1f)
                }
                tmp.rewind()
                tmp.moveTo(lerp(3f, 6.5f, s), lerp(10f, 13f, s))
                tmp.lineTo(lerp(21f, 23f, s), lerp(10f, 13f, s))
                tmp.lineTo(lerp(21f, 20.6f, s), lerp(18f, 18.6f, s))
                tmp.lineTo(19f, 20f)
                tmp.lineTo(5f, 20f)
                tmp.lineTo(3f, 18f)
                tmp.close()
                c.drawPath(tmp, p)
            }
            "folders" -> {
                val k = hop(t, 0f, 0.7f)
                moved(dx = 1.6f * k, dy = -1.8f * k, turn = 6 * k) { path("M8 5h4l2 2h5a2 2 0 0 1 2 2v6") }
                moved(dx = -0.8f * k, dy = 0.8f * k) {
                    path("M3 10a2 2 0 0 1 2-2h4l2 2h5a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
                }
            }
            "home", "homecheck" -> {
                val jump = hop(t, 0f, 0.42f)
                moved(dy = -3 * jump) { path("M3 11l9-8 9 8") }
                path("M5 10v10h14V10")
                if (name == "home") {
                    val o = if (t < 0) 0f else ease(seg(t, 0.12f, 0.4f)) * (1 - ease(seg(t, 0.62f, 0.9f)))
                    tmp.rewind()
                    tmp.moveTo(10f, 20f)
                    tmp.lineTo(10f, 14f)
                    tmp.lineTo(lerp(14f, 11.6f, o), lerp(14f, 15.2f, o))
                    tmp.lineTo(lerp(14f, 11.6f, o), lerp(20f, 21f, o))
                    c.drawPath(tmp, p)
                } else drawn("M9 14.5l2.2 2.2 4-4.2", again(t, 0.18f, 0.26f, 0.62f).coerceAtMost(1f))
            }
            "apps" ->
                for ((n, at) in listOf(4f to 4f, 13.5f to 4f, 4f to 13.5f, 13.5f to 13.5f).withIndex()) {
                    val k = hop(t, n * 0.09f, n * 0.09f + 0.45f)
                    moved(px = at.first + 3.25f, py = at.second + 3.25f, size = 1 + 0.3f * k, turn = 12 * k) { rect(at.first, at.second, 6.5f, 6.5f, 1.8f) }
                }
            "grid2" ->
                for (j in 0..2) for (i in 0..2) {
                    val o = (i + j) * 0.06f
                    val k = hop(t, o, o + 0.5f)
                    dot(5f + 7 * i + 2.6f * (i - 1) * k, 5f + 7 * j + 2.6f * (j - 1) * k - 1.5f * k, 1.7f)
                }
            "image" -> {
                rect(3f, 3f, 18f, 18f, 3f)
                fun k(from: Float) = if (t < 0) 0f else ease(seg(t, from, from + 0.2f)) * (1 - back(seg(t, from + 0.22f, from + 0.72f)))
                c.save()
                tmp.rewind()
                box.set(3f, 3f, 21f, 21f)
                tmp.addRoundRect(box, 3f, 3f, Path.Direction.CW)
                c.clipPath(tmp)
                moved(dy = 9 * k(0f)) { path("M3 18l5.5-6 4 4 3-3 5.5 6") }
                moved(dy = 12 * k(0.1f)) { ring(15.5f, 8.5f, 1.8f) }
                c.restore()
            }
            "hand" -> moved(turn = 17 * swing(t, 15f, 2.2f), px = 13f, py = 21f) {
                path(
                    "M18 11V6a2 2 0 0 0-4 0v5M14 10V4a2 2 0 0 0-4 0v6M10 10.5V6a2 2 0 0 0-4 0v8M18 8a2 2 0 0 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.9-6-2.3l-3.6-3.6a2 2 0 0 1 2.8-2.8L7 15",
                )
            }
            "gesture" -> {
                val up = hop(t, 0.05f, 0.65f)
                moved(dy = -3 * up) {
                    path(
                        "M18 11a2 2 0 0 0-4 0M14 11v-1a2 2 0 0 0-4 0v1M10 10V5a2 2 0 0 0-4 0v10M18 11a2 2 0 0 1 4 0v3a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.9-6-2.3l-3.6-3.6a2 2 0 0 1 2.8-2.8L7 16",
                    )
                }
                val k = if (t < 0) 0f else seg(t, 0.15f, 0.7f)
                if (k > 0f && k < 1f) {
                    fade(1 - k)
                    ring(8f, 5f - 3 * up, 2.5f + 5 * k)
                }
            }
            "radar" -> {
                ring(12f, 12f, 9f)
                ring(12f, 12f, 4.5f)
                val a = -45 + if (t < 0) 0f else 360 * ease(seg(t, 0f, 0.95f))
                moved(turn = a) { line(12f, 12f, 21f, 12f) }
                dot(12f, 12f, 1.4f + 0.8f * hop(t, 0.3f, 0.8f))
            }
            "search" -> {
                val env = hop(t, 0f, 0.95f)
                val a = if (t < 0) 0f else t * 9
                moved(dx = 2.2f * cos(a) * env, dy = 2.2f * sin(a) * env, turn = -8 * env) {
                    ring(11f, 11f, 7f)
                    line(16.2f, 16.2f, 21f, 21f)
                }
            }
            "palette" -> {
                moved(turn = 10 * swing(t, 12f)) {
                    path("M12 3a9 9 0 1 0 0 18c1.1 0 1.8-.9 1.8-1.8 0-1.2-.9-1.5-.9-2.4 0-1 .8-1.7 1.8-1.7H17a4 4 0 0 0 4-4C21 6.6 17 3 12 3z")
                }
                for ((n, at) in listOf(7.5f to 12f, 8.8f to 7.8f, 13f to 6.8f, 16.8f to 9.6f).withIndex()) {
                    val k = hop(t, 0.08f + n * 0.1f, 0.45f + n * 0.1f)
                    dot(at.first, at.second, 1.3f + 1.1f * k)
                }
            }
            "play" -> {
                val k = hop(t, 0f, 0.55f)
                moved(dx = 3 * k, size = 1 + 0.12f * k) { path("M8 5.5l11 6.5-11 6.5z") }
                if (k > 0f) {
                    fade(k)
                    line(5f - 3 * k, 9f, 5f, 9f)
                    line(5f - 4 * k, 15f, 5f, 15f)
                }
            }
            "rows_list" ->
                for (n in 0..2) {
                    val y = 6f + 6 * n
                    moved(dx = 3.5f * (hop(t, n * 0.11f, n * 0.11f + 0.34f) - 0.3f * hop(t, n * 0.11f + 0.34f, n * 0.11f + 0.6f))) {
                        dot(4.5f, y, 1.3f)
                        line(9f, y, 20f, y)
                    }
                }
            "carousel" -> {
                val k = hop(t, 0f, 0.8f)
                val slide = if (t < 0) 0f else 3 * sin(t * 2 * PI.toFloat() / 0.8f) * (1 - seg(t, 0.7f, 0.9f))
                moved(dx = slide, size = 1 - 0.12f * k) { rect(8f, 5f, 8f, 14f, 2f) }
                line(4f - 1.5f * k + slide * 0.4f, 8f, 4f - 1.5f * k + slide * 0.4f, 16f)
                line(20f + 1.5f * k + slide * 0.4f, 8f, 20f + 1.5f * k + slide * 0.4f, 16f)
            }
            "widgets" -> {
                val k = hop(t, 0f, 0.5f)
                rect(3.5f, 4.5f, 7f, 7f, 1.6f)
                rect(3.5f, 13.5f, 7f, 7f, 1.6f)
                rect(12.5f, 13.5f, 7f, 7f, 1.6f)
                val turn = 45 + if (t < 0) 0f else 90 * back(seg(t, 0f, 0.7f))
                moved(dx = 1.4f * k, dy = -2 * k, turn = turn, px = 16.5f, py = 7.5f) { rect(13.5f, 4.5f, 6f, 6f, 1.4f) }
            }
            "badge" -> {
                rect(3f, 6f, 15f, 15f, 4f)
                val k = again(t, 0.12f, 0.14f, 0.48f)
                if (k > 0.05f) dot(18f, 6f, 3.2f * k)
                val w = if (t < 0) 0f else seg(t, 0.35f, 0.85f)
                if (w > 0f && w < 1f) {
                    fade(1 - w)
                    ring(18f, 6f, 3.2f + 4 * w)
                }
            }
            "settings" -> moved(turn = if (t < 0) 0f else 135 * back(seg(t, 0f, 0.85f))) {
                ring(12f, 12f, 3f)
                ring(12f, 12f, 7f)
                for (n in 0 until 8) {
                    val a = n * PI.toFloat() / 4
                    line(12 + 7.4f * cos(a), 12 + 7.4f * sin(a), 12 + 9.6f * cos(a), 12 + 9.6f * sin(a))
                }
            }
            "speaker" -> {
                moved(size = 1 + 0.12f * hop(t, 0f, 0.3f), px = 7f) { path("M11 5L6 9H3v6h3l5 4z") }
                moved(dx = 1.4f * hop(t, 0.08f, 0.52f)) { path("M15 9a4.2 4.2 0 0 1 0 6") }
                moved(dx = 2.6f * hop(t, 0.24f, 0.76f)) { path("M18 6.5a8 8 0 0 1 0 11") }
            }
            "globe" -> {
                ring(12f, 12f, 9f)
                line(3f, 12f, 21f, 12f)
                val turn = if (t < 0) 0f else 2 * PI.toFloat() * ease(seg(t, 0f, 0.95f))
                val rx = max(0.3f, 4 * abs(cos(turn)))
                box.set(12 - rx, 3f, 12 + rx, 21f)
                c.drawOval(box, p)
            }
            "shield" -> {
                moved(size = 1 + 0.14f * hop(t, 0f, 0.35f)) { path("M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z") }
                drawn("M8.5 12l2.5 2.5 4.5-5", again(t, 0.18f, 0.24f, 0.6f).coerceAtMost(1f))
            }
            "info" -> {
                ring(12f, 12f, 9f)
                val k = hop(t, 0f, 0.4f)
                line(12f, 11f + 1.2f * hop(t, 0.34f, 0.6f), 12f, 16f)
                dot(12f, 8f - 3.2f * k, 1.3f)
            }
            "dock" -> {
                rect(3f, 4f, 18f, 16f, 3f)
                line(3f, 14f, 21f, 14f)
                for (n in 0..2) dot(8f + 4 * n, 17f - 4.5f * hop(t, n * 0.12f, n * 0.12f + 0.45f), 1.3f)
            }
            "link" -> {
                val k = if (t < 0) 0f else ease(seg(t, 0f, 0.3f)) * (1 - back(seg(t, 0.36f, 0.66f)))
                moved(dx = 1.8f * k, dy = -1.8f * k) { path("M10 14a4 4 0 0 0 6 .4l3-3a4 4 0 0 0-5.7-5.7l-1.5 1.5") }
                moved(dx = -1.8f * k, dy = 1.8f * k) { path("M14 10a4 4 0 0 0-6-.4l-3 3a4 4 0 0 0 5.7 5.7l1.5-1.5") }
            }
            "right" -> {
                val k = hop(t, 0f, 0.35f) - 0.4f * hop(t, 0.35f, 0.65f)
                moved(dx = 4 * k) { path("M5 12h14M13 6l6 6-6 6") }
            }
            "up", "down" -> {
                val way = if (name == "up") -1f else 1f
                var y = 0f
                var o = 1f
                if (t in 0f..0.3f) {
                    y = way * 9 * seg(t, 0f, 0.3f).pow(2)
                    o = 1 - seg(t, 0.16f, 0.3f)
                } else if (t > 0.3f) {
                    y = -way * 8 * (1 - back(seg(t, 0.3f, 0.75f)))
                    o = seg(t, 0.3f, 0.45f)
                }
                fade(o)
                moved(dy = y) { path(if (name == "up") "M12 19V5M6 11l6-6 6 6" else "M12 5v14M6 13l6 6 6-6") }
            }
            "moon" -> {
                moved(turn = -28 * hop(t, 0f, 0.5f) + 10 * swing(t, 11f)) { path("M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z") }
                val k = hop(t, 0.2f, 0.85f)
                if (k > 0f) {
                    dot(17f, 5.5f, 1.5f * k)
                    dot(20.5f, 9.5f, k)
                }
            }
            "tabs" -> {
                rect(3f, 4f, 18f, 16f, 3f)
                line(3f, 10f, 21f, 10f)
                val x = if (t < 0) 0f else 9 * (ease(seg(t, 0f, 0.3f)) - ease(seg(t, 0.55f, 0.9f)))
                line(6f + x, 7f, 9f + x, 7f)
            }
            "drag" -> {
                val k = hop(t, 0f, 0.6f) - 0.6f * hop(t, 0.55f, 0.9f)
                for (j in 0..2) {
                    dot(9f, 6f + 6 * j - 2.6f * k, 1.6f)
                    dot(15f, 6f + 6 * j + 2.6f * k, 1.6f)
                }
            }
            "person" -> {
                moved(dy = -2.4f * hop(t, 0f, 0.4f) + 1.2f * hop(t, 0.4f, 0.65f)) { ring(12f, 8f, 4f) }
                moved(dy = 0.9f * hop(t, 0.36f, 0.62f)) { path("M4 21c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5") }
            }
            "clock" -> {
                ring(12f, 12f, 9f)
                val k = if (t < 0) 0f else back(seg(t, 0f, 0.9f))
                moved(turn = 360 * k) { line(12f, 12f, 12f, 7f) }
                moved(turn = 30 * if (t < 0) 0f else hop(t, 0f, 0.9f)) { line(12f, 12f, 15.2f, 13.8f) }
            }
            "pin" -> {
                val jump = hop(t, 0f, 0.45f)
                moved(dy = -4 * jump) {
                    path("M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21z")
                    ring(12f, 9.5f, 2.5f)
                }
                val w = if (t < 0) 0f else seg(t, 0.4f, 0.85f)
                if (w > 0f && w < 1f) {
                    fade(1 - w)
                    box.set(12 - 3 - 6 * w, 20f - 1.5f * w, 12 + 3 + 6 * w, 22f + 1.5f * w)
                    c.drawOval(box, p)
                }
            }
            "sun" -> {
                ring(12f, 12f, 4f)
                val reach = 9.5f + 1.3f * hop(t, 0f, 0.6f)
                moved(turn = if (t < 0) 0f else 90 * back(seg(t, 0f, 0.85f))) {
                    for (n in 0 until 8) {
                        val a = n * PI.toFloat() / 4
                        line(12 + 7.2f * cos(a), 12 + 7.2f * sin(a), 12 + reach * cos(a), 12 + reach * sin(a))
                    }
                }
            }
            "apps_fine" ->
                for (j in 0..2) for (i in 0..2) {
                    val o = (i + j) * 0.07f
                    val x = 3.5f + 6.25f * i
                    val y = 3.5f + 6.25f * j
                    moved(px = x + 2.25f, py = y + 2.25f, size = 1 - 0.5f * hop(t, o, o + 0.4f)) { rect(x, y, 4.5f, 4.5f, 1.2f) }
                }
            "bolt" -> {
                moved(size = 1 + 0.18f * hop(t, 0f, 0.35f), turn = 9 * swing(t, 20f)) { path("M13 2.5L4.5 13.5H11l-1 8 8.5-11H12z") }
                val k = hop(t, 0.12f, 0.6f)
                if (k > 0f) {
                    fade(k)
                    line(4f, 6f, 4f - 2.2f * k, 6f - 1.2f * k)
                    line(20f, 17f, 20f + 2.2f * k, 17f + 1.2f * k)
                    line(19.5f, 5f, 19.5f + 1.8f * k, 5f - 1.8f * k)
                }
            }
            "briefcase" -> {
                val k = hop(t, 0f, 0.45f)
                moved(dy = -2 * k, turn = 8 * swing(t, 14f)) {
                    rect(3f, 8f, 18f, 12f, 2.5f)
                    moved(dy = -1.6f * hop(t, 0.25f, 0.7f)) { path("M9 8V6a2 2 0 0 1 2-2h2a2 2 0 0 1 2 2v2") }
                    line(3f, 13f, 21f, 13f)
                }
            }
            "columns" ->
                for (n in 0..2) moved(dy = -3 * hop(t, n * 0.12f, n * 0.12f + 0.42f)) { rect(3.5f + 6.5f * n, 4f, 4f, 16f, 1.6f) }
            "dotcircle" -> {
                ring(12f, 12f, 9f)
                dot(12f, 12f, 2.6f + 1.8f * hop(t, 0f, 0.4f))
                val k = if (t < 0) 0f else seg(t, 0.2f, 0.75f)
                if (k > 0f && k < 1f) {
                    fade(1 - k)
                    ring(12f, 12f, 3f + 8f * k)
                }
            }
            "drop" -> {
                // Lifts, falls and spreads.
                val lift = hop(t, 0f, 0.4f)
                val squash = hop(t, 0.38f, 0.66f)
                c.save()
                c.translate(0f, -3.5f * lift + 0.5f * squash)
                c.scale(1 + 0.14f * squash, 1 - 0.14f * squash, 12f, 20f)
                path("M12 3c4 5 6.5 8 6.5 11.5a6.5 6.5 0 0 1-13 0C5.5 11 8 8 12 3z")
                c.restore()
                val k = if (t < 0) 0f else seg(t, 0.4f, 0.9f)
                if (k > 0f && k < 1f) {
                    fade(1 - k)
                    box.set(12 - 5 - 6 * k, 20.5f - 1.6f * k, 12 + 5 + 6 * k, 22.5f + 1.6f * k)
                    c.drawOval(box, p)
                }
            }
            "frost" -> moved(turn = if (t < 0) 0f else 120 * back(seg(t, 0f, 0.9f)), size = 1 + 0.14f * hop(t, 0f, 0.6f)) {
                for (n in 0..5) moved(turn = 60f * n) {
                    line(12f, 12f, 12f, 3f)
                    path("M9.8 4.5L12 6.5l2.2-2")
                }
            }
            "full" -> {
                val k = 1.8f * (hop(t, 0f, 0.4f) - 0.6f * hop(t, 0.4f, 0.75f))
                moved(dx = -k, dy = -k) { path("M4 9V6a2 2 0 0 1 2-2h3") }
                moved(dx = k, dy = -k) { path("M15 4h3a2 2 0 0 1 2 2v3") }
                moved(dx = k, dy = k) { path("M20 15v3a2 2 0 0 1-2 2h-3") }
                moved(dx = -k, dy = k) { path("M9 20H6a2 2 0 0 1-2-2v-3") }
            }
            "half" -> moved(turn = if (t < 0) 0f else 360 * back(seg(t, 0f, 0.85f))) {
                ring(12f, 12f, 9f)
                box.set(3f, 3f, 21f, 21f)
                tmp.rewind()
                tmp.arcTo(box, -90f, 180f, true)
                tmp.close()
                p.style = Paint.Style.FILL
                c.drawPath(tmp, p)
                p.style = Paint.Style.STROKE
            }
            "layers" -> {
                val k = 2.2f * (hop(t, 0f, 0.55f) - 0.35f * hop(t, 0.5f, 0.85f))
                moved(dy = -k) { path("M12 3l9 4.8-9 4.8-9-4.8z") }
                path("M3 12.5l9 4.8 9-4.8")
                moved(dy = k) { path("M3 16.6l9 4.8 9-4.8") }
            }
            "letters" -> {
                moved(dy = -3 * hop(t, 0f, 0.4f)) { path("M2.5 19L7.5 6l5 13M4.3 14.8h6.4") }
                moved(dy = -3 * hop(t, 0.16f, 0.56f)) {
                    ring(17f, 15.6f, 3.4f)
                    line(20.6f, 12.2f, 20.6f, 19f)
                }
            }
            "lines" ->
                for ((n, to) in listOf(20f, 16f, 20f, 12f).withIndex()) {
                    val k = 1 - 0.65f * hop(t, n * 0.1f, n * 0.1f + 0.45f)
                    line(4f, 5f + 4.7f * n, 4f + (to - 4) * k, 5f + 4.7f * n)
                }
            "next" -> {
                val k = hop(t, 0f, 0.3f)
                val again = hop(t, 0.32f, 0.62f)
                moved(dx = 2.5f * k + 1.5f * again) { path("M5 5.5l9.5 6.5L5 18.5z") }
                moved(dx = 1.2f * hop(t, 0.18f, 0.42f)) { line(18.5f, 5.5f, 18.5f, 18.5f) }
            }
            "padding" -> {
                rect(3f, 3f, 18f, 18f, 3f)
                val k = 2.2f * (hop(t, 0f, 0.45f) - hop(t, 0.45f, 0.85f))
                rect(8f - k, 8f - k, 8f + 2 * k, 8f + 2 * k, 1.5f)
            }
            "pause" -> {
                moved(py = 12f, size = 1 - 0.3f * hop(t, 0f, 0.4f)) { rect(6f, 5f, 4f, 14f, 1.4f) }
                moved(px = 16f, size = 1 - 0.3f * hop(t, 0.2f, 0.6f)) { rect(14f, 5f, 4f, 14f, 1.4f) }
            }
            "resize" -> {
                val k = 2f * (hop(t, 0f, 0.45f) - 0.6f * hop(t, 0.45f, 0.8f))
                moved(dx = k, dy = -k) { path("M15 3h6v6M21 3l-6.5 6.5") }
                moved(dx = -k, dy = k) { path("M9 21H3v-6M3 21l6.5-6.5") }
            }
            "return" -> {
                var x = 0f
                var o = 1f
                if (t in 0f..0.28f) {
                    x = -8 * seg(t, 0f, 0.28f).pow(2)
                    o = 1 - seg(t, 0.14f, 0.28f)
                } else if (t > 0.28f) {
                    x = 7 * (1 - back(seg(t, 0.28f, 0.72f)))
                    o = seg(t, 0.28f, 0.42f)
                }
                fade(o)
                moved(dx = x) { path("M9 10l-5 5 5 5M4 15h11a5 5 0 0 0 5-5V4") }
            }
            "rows_stack" ->
                for (n in 0..2) {
                    val k = hop(t, n * 0.11f, n * 0.11f + 0.36f) - 0.3f * hop(t, n * 0.11f + 0.36f, n * 0.11f + 0.62f)
                    moved(dx = (if (n == 1) -3.5f else 3.5f) * k) { rect(3.5f, 3.5f + 6.5f * n, 17f, 4f, 1.6f) }
                }
            "shape_card" -> moved(turn = 11 * swing(t, 13f), size = 1 + 0.08f * hop(t, 0f, 0.4f)) {
                rect(3f, 5f, 18f, 14f, 3f)
                val k = again(t, 0.14f, 0.18f, 0.6f)
                line(7f, 10f, 7f + 10 * k, 10f)
                line(7f, 14f, 7f + 6 * k, 14f)
            }
            "shape_disc", "shape_rounded" -> {
                // The circle squares off and the square rounds out, then each comes back.
                val k = if (t < 0) 0f else ease(seg(t, 0f, 0.35f)) * (1 - ease(seg(t, 0.6f, 0.95f)))
                val r = if (name == "shape_disc") lerp(9f, 3f, k) else lerp(4.5f, 9f, k)
                moved(turn = if (t < 0) 0f else 90 * back(seg(t, 0f, 0.85f))) { rect(3f, 3f, 18f, 18f, r) }
            }
            "sort" -> {
                val k = if (t < 0) 0f else ease(seg(t, 0f, 0.3f)) * (1 - back(seg(t, 0.45f, 0.85f)))
                line(4f, 6f, lerp(20f, 10f, k), 6f)
                line(4f, 12f, 15f, 12f)
                line(4f, 18f, lerp(10f, 20f, k), 18f)
            }
            "star" -> moved(turn = if (t < 0) 0f else 72 * back(seg(t, 0f, 0.7f)), py = 12.8f, size = 1 + 0.22f * hop(t, 0f, 0.55f)) {
                // Five even points, so that a fifth of a turn lands it on itself.
                tmp.rewind()
                for (n in 0..9) {
                    val a = n * PI.toFloat() / 5
                    val r = if (n % 2 == 0) 9.6f else 4.4f
                    if (n == 0) tmp.moveTo(12 + r * sin(a), 12.8f - r * cos(a)) else tmp.lineTo(12 + r * sin(a), 12.8f - r * cos(a))
                }
                tmp.close()
                c.drawPath(tmp, p)
            }
            "vertical" -> {
                val k = 2f * (hop(t, 0f, 0.4f) - 0.5f * hop(t, 0.4f, 0.75f))
                line(12f, 4f - k, 12f, 20f + k)
                moved(dy = -k) { path("M7 8.5L12 4l5 4.5") }
                moved(dy = k) { path("M7 15.5l5 4.5 5-4.5") }
            }
            "window" -> {
                val k = again(t, 0.15f, 0.15f, 0.6f)
                moved(size = 0.6f + 0.4f * k) {
                    rect(3f, 4f, 18f, 16f, 3f)
                    line(3f, 9f, 21f, 9f)
                    dot(6.5f, 6.5f, 0.9f)
                    dot(9.5f, 6.5f, 0.9f)
                }
            }
            "recents" -> {
                val k = hop(t, 0f, 0.7f)
                moved(dx = 2 * k, dy = -1.5f * k) { path("M8 5h11a2 2 0 0 1 2 2v9") }
                moved(dx = -1.5f * k, dy = k) { rect(3f, 8f, 14f, 12f, 2.5f) }
            }
            "mic" -> {
                val k = hop(t, 0f, 0.35f)
                moved(size = 1 + 0.14f * k, py = 9f) { rect(9f, 3f, 6f, 11f, 3f) }
                moved(size = 1 + 0.16f * hop(t, 0.18f, 0.6f), py = 9f) { path("M5 11a7 7 0 0 0 14 0") }
                line(12f, 18f, 12f, 21f)
            }
            "sparkle" -> {
                moved(turn = if (t < 0) 0f else 90 * back(seg(t, 0f, 0.7f)), size = 1 + 0.2f * hop(t, 0f, 0.6f)) {
                    path("M12 3c.8 5.2 3.8 8.2 9 9-5.2.8-8.2 3.8-9 9-.8-5.2-3.8-8.2-9-9 5.2-.8 8.2-3.8 9-9z")
                }
                val k = hop(t, 0.35f, 0.85f)
                if (k > 0f) {
                    dot(19f, 5f, 1.6f * k)
                    dot(5f, 19f, 1.3f * k)
                }
            }
            "power" -> {
                moved(dy = 2.5f * hop(t, 0f, 0.3f)) { line(12f, 3f, 12f, 11f) }
                drawn("M7.5 6.5a8 8 0 1 0 9 0", 1 - 0.8f * hop(t, 0f, 0.75f))
            }
            "flashlight" -> {
                path("M9 11h6v9a1 1 0 0 1-1 1h-4a1 1 0 0 1-1-1zM7.5 7h9L15 11H9z")
                val on = if (t < 0) 0f else ease(seg(t, 0f, 0.15f)) * (1 - seg(t, 0.75f, 1f))
                if (on > 0f) {
                    fade(on)
                    line(12f, 1.5f, 12f, 3.8f)
                    line(6f, 2.5f, 7.6f, 4.3f)
                    line(18f, 2.5f, 16.4f, 4.3f)
                }
            }
        }
        p.alpha = alpha
    }
}

/** A small reader of SVG path data (M L H V C S Q A Z, absolute or relative): the signs above are written in it. */
internal object SvgPath {
    fun parse(d: String): Path {
        val path = Path()
        var i = 0
        var command = ' '
        var x = 0f
        var y = 0f
        var startX = 0f
        var startY = 0f
        var cx = 0f
        var cy = 0f
        var curved = false
        fun skip() {
            while (i < d.length && (d[i] == ' ' || d[i] == ',')) i++
        }
        fun number(): Float {
            skip()
            val from = i
            if (d[i] == '-' || d[i] == '+') i++
            var dot = false
            while (i < d.length && (d[i].isDigit() || d[i] == '.' && !dot)) {
                if (d[i] == '.') dot = true
                i++
            }
            return d.substring(from, i).toFloat()
        }
        /** An arc's flag: one digit, which may run into what follows. */
        fun flag(): Boolean {
            skip()
            return d[i++] == '1'
        }
        while (true) {
            skip()
            if (i >= d.length) break
            if (d[i].isLetter()) command = d[i++]
            val rel = command.isLowerCase()
            val ox = if (rel) x else 0f
            val oy = if (rel) y else 0f
            val smooth = curved
            curved = false
            when (command.uppercaseChar()) {
                'M' -> {
                    x = ox + number()
                    y = oy + number()
                    path.moveTo(x, y)
                    startX = x
                    startY = y
                    // Further pairs are lines.
                    command = if (rel) 'l' else 'L'
                }
                'L' -> {
                    x = ox + number()
                    y = oy + number()
                    path.lineTo(x, y)
                }
                'H' -> {
                    x = ox + number()
                    path.lineTo(x, y)
                }
                'V' -> {
                    y = oy + number()
                    path.lineTo(x, y)
                }
                'C', 'S' -> {
                    val x1: Float
                    val y1: Float
                    if (command.uppercaseChar() == 'C') {
                        x1 = ox + number()
                        y1 = oy + number()
                    } else {
                        x1 = if (smooth) 2 * x - cx else x
                        y1 = if (smooth) 2 * y - cy else y
                    }
                    cx = ox + number()
                    cy = oy + number()
                    x = ox + number()
                    y = oy + number()
                    path.cubicTo(x1, y1, cx, cy, x, y)
                    curved = true
                }
                'Q' -> {
                    val x1 = ox + number()
                    val y1 = oy + number()
                    x = ox + number()
                    y = oy + number()
                    path.quadTo(x1, y1, x, y)
                }
                'A' -> {
                    // Round arcs only: the two radii are the same and nothing is tilted.
                    val r = number()
                    number()
                    number()
                    val large = flag()
                    val sweep = flag()
                    val nx = ox + number()
                    val ny = oy + number()
                    arc(path, x, y, nx, ny, r, large, sweep)
                    x = nx
                    y = ny
                }
                'Z' -> {
                    path.close()
                    x = startX
                    y = startY
                    command = ' '
                }
                else -> break
            }
        }
        return path
    }

    /** A round arc written by its ends, as SVG does, turned into the centre and angles Android draws with. */
    private fun arc(path: Path, x0: Float, y0: Float, x1: Float, y1: Float, a: Float, large: Boolean, sweep: Boolean) {
        if (x0 == x1 && y0 == y1) return
        if (a == 0f) return path.lineTo(x1, y1)
        val px = (x0 - x1) / 2
        val py = (y0 - y1) / 2
        val d2 = px * px + py * py
        val r = max(abs(a), sqrt(d2))
        val k = (if (large != sweep) 1f else -1f) * sqrt(max(0f, (r * r - d2) / d2))
        val cxp = k * py
        val cyp = -k * px
        val cx = cxp + (x0 + x1) / 2
        val cy = cyp + (y0 + y1) / 2
        fun angle(ux: Float, uy: Float) = atan2(uy, ux) * 180 / PI.toFloat()
        val from = angle(px - cxp, py - cyp)
        var span = angle(-px - cxp, -py - cyp) - from
        while (!sweep && span > 0) span -= 360
        while (sweep && span < 0) span += 360
        while (span > 360) span -= 360
        while (span < -360) span += 360
        // Joined on, not begun anew: the outline stays one stroke.
        path.arcTo(RectF(cx - r, cy - r, cx + r, cy + r), from, span, false)
    }
}
