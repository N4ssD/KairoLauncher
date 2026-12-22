package com.n4ssd.kairolauncher.drawer

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewTreeObserver
import android.widget.AbsListView
import androidx.annotation.RequiresApi

/**
 * The rim of a pill of glass: near the edge it shows what is under it pulled towards the middle, red and blue a little
 * apart, with a thin light; in the middle it lets little through, so the words over it stay readable.
 */
private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float band;
half4 main(float2 p) {
    float2 c = p - size * 0.5;
    float r = min(radius, min(size.x, size.y) * 0.5);
    float2 q = abs(c) - (size * 0.5 - r);
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
    if (d > 0.0) return half4(0.0);
    float e = clamp(1.0 + d / band, 0.0, 1.0);
    float2 n;
    if (q.x > 0.0 || q.y > 0.0) n = normalize(max(q, 0.0) + 0.0001);
    else if (q.x > q.y) n = float2(1.0, 0.0);
    else n = float2(0.0, 1.0);
    n *= sign(c);
    float2 s = p - n * e * e * band * 0.9;
    float2 split = n * e * e * 4.0;
    half4 mid = content.eval(s);
    half4 seen = half4(content.eval(s + split).r, mid.g, content.eval(s - split).b, mid.a);
    float rim = smoothstep(0.78, 1.0, e) * 0.2;
    return seen * mix(0.22, 0.85, e) + half4(rim);
}
"""

/**
 * Liquid glass on the drawer's search bar (Android 13 and up): the row the list cuts off next to [bar] carries on under
 * it, bent by the rim. [grid] is the list, [below] whether the bar sits under it or over it.
 */
@RequiresApi(33)
internal class GlassLens(
    private val bar: View,
    private val grid: AbsListView,
    private val below: Boolean,
    private val radius: Float,
    private val band: Float,
) : Drawable(), ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    private val node = RenderNode("lens")
    private val shader = RuntimeShader(LENS)
    private var seen = 0L
    private val barAt = IntArray(2)
    private val gridAt = IntArray(2)

    fun attach() {
        val under = bar.background
        bar.background = if (under == null) this else LayerDrawable(arrayOf(under, this))
        bar.addOnAttachStateChangeListener(this)
        if (bar.isAttachedToWindow) onViewAttachedToWindow(bar)
    }

    override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(this)

    override fun onViewDetachedFromWindow(v: View) {
        v.viewTreeObserver.removeOnPreDrawListener(this)
        node.discardDisplayList()
        seen = 0L
    }

    /** Records again only when the list or the bar moved: an idle drawer costs nothing. */
    override fun onPreDraw(): Boolean {
        if (!bar.isShown || !grid.isShown || bar.width <= 0 || bar.height <= 0) return true
        val first = grid.getChildAt(0)
        bar.getLocationInWindow(barAt)
        grid.getLocationInWindow(gridAt)
        var now = 17L
        for (n in
            intArrayOf(
                grid.firstVisiblePosition,
                first?.top ?: 0,
                grid.childCount,
                (first?.let { System.identityHashCode(it) } ?: 0),
                barAt[0] - gridAt[0],
                bar.width,
                bar.height,
            )) now = now * 31 + n
        if (now == seen) return true
        seen = now
        node.setPosition(0, 0, bar.width, bar.height)
        val canvas = node.beginRecording()
        try {
            // Just past the list's edge, whatever lies between the two: tabs or a margin.
            canvas.translate(
                (gridAt[0] - barAt[0]).toFloat(),
                if (below) -grid.height.toFloat() else bar.height.toFloat(),
            )
            grid.draw(canvas)
        } finally {
            node.endRecording()
        }
        shader.setFloatUniform("size", bar.width.toFloat(), bar.height.toFloat())
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("band", band)
        node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
        bar.invalidate()
        return true
    }

    override fun draw(canvas: Canvas) {
        if (canvas.isHardwareAccelerated && node.hasDisplayList()) canvas.drawRenderNode(node)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
