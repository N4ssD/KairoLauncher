package com.n4ssd.kairolauncher.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** A point of the mark's picture. */
class Spot(val x: Float, val y: Float)

/** A length of crack between two points; [ring] is how far out it starts. */
class Crack(val from: Spot, val to: Spot, val ring: Int)

/** A piece of the broken glass: its outline, its middle, and how it lies once cracked ([lean], [tone], 0 to 1). */
class Shard(val outline: List<Spot>, val lean: Spot, val tone: Float) {
    val mid = Spot(outline.map { it.x }.average().toFloat(), outline.map { it.y }.average().toFloat())
}

/**
 * How a pane breaks from a blow at [blow]: cracks run out from it, crooked, others go round, and the pieces are exactly
 * what lies between them, cut to [rim] (the pane's outline, clockwise). No two breaks are the same ([random]).
 */
class GlassBreak(val blow: Spot, rim: List<Spot>, private val random: Random) {
    /** Each crack from the blow outward, as the points it goes through. */
    val rays: List<List<Spot>>
    val rings = ArrayList<Crack>()
    val shards = ArrayList<Shard>()

    init {
        val steps = FloatArray(RAYS) { 0.55f + random.nextFloat() * 0.9f }
        var angle = random.nextFloat() * TURN
        rays =
            steps.map { step ->
                angle += step / steps.sum() * TURN
                var wander = 0f
                listOf(blow) +
                    RINGS.map { ring ->
                        wander += (random.nextFloat() - 0.5f) * 0.16f
                        val out = ring * (0.8f + random.nextFloat() * 0.42f)
                        Spot(blow.x + cos(angle + wander) * out, blow.y + sin(angle + wander) * out)
                    }
            }
        rays.indices.forEach { i -> between(rays[i], rays[(i + 1) % RAYS], rim) }
    }

    /** The pieces between two neighbouring cracks. */
    private fun between(one: List<Spot>, other: List<Spot>, rim: List<Spot>) {
        var k = 0
        while (k < RINGS.size) {
            // Farther out, some pieces are longer: daggers.
            val end = if (k in 2..RINGS.size - 2 && random.nextFloat() < 0.42f) k + 2 else k + 1
            if (k in 1..3) rings.add(Crack(one[k], other[k], k))
            if (k == 0) piece(listOf(blow, one[1], other[1]), rim)
            else if (k > 1 && random.nextFloat() < 0.3f) {
                // Along the cracks' own points, so that no gap is left where they bend.
                piece(one.subList(k, end + 1) + other[end], rim)
                piece(listOf(one[k]) + other.subList(k, end + 1).reversed(), rim)
            } else piece(one.subList(k, end + 1) + other.subList(k, end + 1).reversed(), rim)
            k = end
        }
    }

    private fun piece(outline: List<Spot>, rim: List<Spot>) {
        val cut = clipped(outline, rim)
        if (cut.size < 3 || area(cut) < 15f) return
        shards.add(Shard(cut, Spot(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f), random.nextFloat()))
    }

    private companion object {
        const val RAYS = 13
        const val TURN = 2f * PI.toFloat()

        /** How far from the blow the cracks bend and the rings go round; the last is past any edge. */
        val RINGS = floatArrayOf(17f, 44f, 84f, 136f, 205f, 400f)
    }
}

/** The surface of [outline]. */
fun area(outline: List<Spot>): Float =
    abs(outline.indices.sumOf { i ->
        val a = outline[i]
        val b = outline[(i + 1) % outline.size]
        (a.x * b.y - a.y * b.x).toDouble()
    }).toFloat() / 2f

/** What of [outline] lies inside [frame], a convex outline given clockwise on screen. */
fun clipped(outline: List<Spot>, frame: List<Spot>): List<Spot> {
    var left = outline
    frame.indices.forEach { i ->
        val a = frame[i]
        val b = frame[(i + 1) % frame.size]
        fun side(p: Spot) = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
        val kept = ArrayList<Spot>(left.size + 2)
        left.indices.forEach { k ->
            val p = left[k]
            val q = left[(k + 1) % left.size]
            val u = side(p)
            val v = side(q)
            if (u >= 0f) kept.add(p)
            if ((u >= 0f) != (v >= 0f)) kept.add(Spot(p.x + (q.x - p.x) * u / (u - v), p.y + (q.y - p.y) * u / (u - v)))
        }
        left = kept
    }
    return left
}

/** A square's outline with corners [round], clockwise. */
fun roundedOutline(left: Float, top: Float, right: Float, bottom: Float, round: Float): List<Spot> =
    listOf(
        Triple(right - round, top + round, -90),
        Triple(right - round, bottom - round, 0),
        Triple(left + round, bottom - round, 90),
        Triple(left + round, top + round, 180),
    ).flatMap { (x, y, from) ->
        (0..8).map { i ->
            val a = (from + i * 11.25f) * PI.toFloat() / 180f
            Spot(x + cos(a) * round, y + sin(a) * round)
        }
    }

/** How far [a] is from [b]. */
fun gap(a: Spot, b: Spot) = hypot(a.x - b.x, a.y - b.y)

/** A break's own time, [t] seconds in: full speed for a blink, then slow, then a little faster than life. */
fun slowed(t: Float): Float =
    when {
        t < 0.055f -> t
        t < 0.09f -> (t - 0.055f).let { 0.055f + it - 0.86f / 0.07f * it * it }
        t < 0.36f -> 0.07495f + 0.14f * (t - 0.09f)
        t < 0.5f -> (t - 0.36f).let { 0.11275f + 0.14f * it + 1.06f / 0.28f * it * it }
        else -> 0.20655f + 1.2f * (t - 0.5f)
    }
