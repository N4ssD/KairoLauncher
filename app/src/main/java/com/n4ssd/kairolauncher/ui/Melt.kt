package com.n4ssd.kairolauncher.ui

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import kotlin.math.abs
import kotlin.math.roundToInt

/** Sharp, then three blurs. */
private const val LEVELS = 4
private const val STEPS = 16
private val RADII = floatArrayOf(2f, 5.5f, 12f)

/**
 * How one edge melts, in pixels down the view: between [fadeFrom] and [fadeTo] what's there goes from gone to whole
 * (at the top) or from whole to gone (at the bottom), and between [blurFrom] and [blurTo] the blur goes from most to
 * none, or from none to most. An edge that only fades leaves the blur's two out.
 */
data class MeltEdge(val fadeFrom: Float, val fadeTo: Float, val blurFrom: Float? = null, val blurTo: Float? = null)

/**
 * Draws a view's content with soft edges: toward an edge it fades, and may blur more and more, into whatever is behind,
 * with no veil and no line. Android 12 and later blur; before, the edges only fade.
 */
class Melt(private val dp: Float) {
    var top: MeltEdge? = null
    var bottom: MeltEdge? = null

    /** How much of each edge shows, 0 to 1: nothing at the top of a list, or at its end. */
    var above = 0f
    var below = 0f

    /** How strong the whole effect is, 0 to 1. */
    var strength = 1f

    private var made: List<Any?> = emptyList()
    private val masks = Array(LEVELS) { Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) } }
    private val adds = Paint().apply { if (Build.VERSION.SDK_INT >= 29) blendMode = BlendMode.PLUS }
    private var blurs: Blurs? = null

    /** The content as last recorded, sharp, for what wants to show it blurred behind itself. */
    val recorded: RenderNode?
        @android.annotation.TargetApi(29) get() = blurs?.sharp

    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun along(y: Float, from: Float, to: Float) = smooth((y - from) / maxOf(1f, to - from))

    /** How much shows at [y], and how blurred: 0 sharp, up to [LEVELS] - 1. */
    private fun look(y: Float): Pair<Float, Float> {
        var fade = 1f
        var blur = 0f
        top?.let {
            fade *= 1f - (1f - along(y, it.fadeFrom, it.fadeTo)) * above
            if (it.blurFrom != null && it.blurTo != null) blur = (1f - along(y, it.blurFrom, it.blurTo)) * above
        }
        bottom?.let {
            fade *= 1f - along(y, it.fadeFrom, it.fadeTo) * below
            if (it.blurFrom != null && it.blurTo != null) blur = maxOf(blur, along(y, it.blurFrom, it.blurTo) * below)
        }
        return (1f - strength * (1f - fade)) to blur * strength * (LEVELS - 1)
    }

    private fun topBand(h: Int) = top?.let { maxOf(it.fadeTo, it.blurTo ?: it.fadeTo).roundToInt().coerceIn(1, h) } ?: 1

    private fun bottomBand(h: Int) =
        bottom?.let { (h - minOf(it.fadeFrom, it.blurFrom ?: it.fadeFrom)).roundToInt().coerceIn(1, h) } ?: 1

    /** The page's share in each level of blur, down the view, as a mask of its own per level. */
    private fun shade(height: Int, levels: Int) {
        val key = listOf(height, top, bottom, above, below, strength, levels)
        if (key == made) return
        made = key
        val h = height.toFloat()
        val upper = topBand(height)
        val lower = bottomBand(height)
        val at = ArrayList<Float>()
        for (i in 0..STEPS) at += upper * i / STEPS.toFloat()
        for (i in 0..STEPS) at += maxOf(at.last(), h - lower + lower * i / STEPS.toFloat())
        val looks = at.map(::look)
        val places = FloatArray(at.size) { (at[it] / h).coerceIn(0f, 1f) }
        for (level in 0 until levels) {
            val colors =
                IntArray(at.size) {
                    val (fade, force) = looks[it]
                    val share = if (levels == 1) 1f else (1f - abs(force - level)).coerceIn(0f, 1f)
                    (share * fade * 255).roundToInt() shl 24
                }
            masks[level].shader = LinearGradient(0f, 0f, 0f, h, colors, places, Shader.TileMode.CLAMP)
        }
    }

    /** Draws [content], [width] by [height], onto [canvas] with its edges melting. */
    fun draw(canvas: Canvas, width: Int, height: Int, content: (Canvas) -> Unit) {
        if (height == 0 || width == 0) return content(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val flat = strength == 0f || (above == 0f && below == 0f)
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated) {
            val blur = blurs ?: Blurs().also { blurs = it }
            blur.record(width, height, content)
            if (flat) {
                canvas.drawRenderNode(blur.sharp)
                return
            }
            shade(height, LEVELS)
            // Only the edges are composed off screen; what's between them is drawn straight.
            val upper = if (top != null && above > 0f) topBand(height).toFloat() else 0f
            val lower = if (bottom != null && below > 0f) h - bottomBand(height) else h
            if (upper >= lower) {
                edge(canvas, blur, 0f, h, w)
                return
            }
            val middle = canvas.save()
            canvas.clipRect(0f, upper, w, lower)
            canvas.drawRenderNode(blur.sharp)
            canvas.restoreToCount(middle)
            if (upper > 0f) edge(canvas, blur, 0f, upper, w)
            if (lower < h) edge(canvas, blur, lower, h, w)
        } else if (flat) {
            content(canvas)
        } else {
            shade(height, 1)
            val own = canvas.saveLayer(0f, 0f, w, h, null)
            content(canvas)
            canvas.drawRect(0f, 0f, w, h, masks[0])
            canvas.restoreToCount(own)
        }
    }

    /** The content between [from] and [to], its sharp and blurred levels each masked to its share and added up. */
    @android.annotation.TargetApi(31)
    private fun edge(canvas: Canvas, blur: Blurs, from: Float, to: Float, w: Float) {
        val all = canvas.saveLayer(0f, from, w, to, null)
        canvas.clipRect(0f, from, w, to)
        for (level in 0 until LEVELS) {
            val own = canvas.saveLayer(0f, from, w, to, adds)
            if (level == 0) canvas.drawRenderNode(blur.sharp) else blur.draw(canvas, level, from, to)
            canvas.drawRect(0f, from, w, to, masks[level])
            canvas.restoreToCount(own)
        }
        canvas.restoreToCount(all)
    }

    /** The content recorded once, then drawn blurred, only along the edges, at each strength. */
    @android.annotation.TargetApi(31)
    private inner class Blurs {
        val sharp = RenderNode("page")
        private val tops = Array(LEVELS - 1) { node(RADII[it]) }
        private val bottoms = Array(LEVELS - 1) { node(RADII[it]) }

        private fun node(radius: Float) =
            RenderNode("soft").apply {
                setRenderEffect(RenderEffect.createBlurEffect(radius * dp, radius * dp, Shader.TileMode.CLAMP))
            }

        fun record(width: Int, height: Int, content: (Canvas) -> Unit) {
            sharp.setPosition(0, 0, width, height)
            val c = sharp.beginRecording()
            try {
                content(c)
            } finally {
                sharp.endRecording()
            }
            for (node in tops) band(node, width, 0, topBand(height))
            for (node in bottoms) band(node, width, height - bottomBand(height), height)
        }

        private fun band(node: RenderNode, width: Int, from: Int, to: Int) {
            node.setPosition(0, from, width, to)
            val c = node.beginRecording()
            try {
                c.translate(0f, -from.toFloat())
                c.drawRenderNode(sharp)
            } finally {
                node.endRecording()
            }
        }

        /** The blurred bands that reach into [from]..[to]. */
        fun draw(canvas: Canvas, level: Int, from: Float, to: Float) {
            if (top != null && above > 0f && from < topBand(sharp.height)) canvas.drawRenderNode(tops[level - 1])
            if (bottom != null && below > 0f && to > sharp.height - bottomBand(sharp.height))
                canvas.drawRenderNode(bottoms[level - 1])
        }
    }
}
