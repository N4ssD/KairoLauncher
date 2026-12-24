package com.n4ssd.kairolauncher.home

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.n4ssd.kairolauncher.model.Screen
import java.io.File
import kotlin.math.roundToInt

/** Home's wallpaper as the glass of the edit mode needs it: sharp, softened, and far out of focus. */
class Picture(val sharp: Bitmap, val soft: Bitmap, val far: Bitmap)

/**
 * A copy of the wallpaper set through Kairo ([editWallpaper]): Android 14 lets no app read the wallpaper back, and the
 * edit mode's glass bends and blurs it. One per screen of a foldable, each with the id Android gave that wallpaper: once
 * another app has set a new one, the copy no longer matches and isn't used.
 */
object WallpaperCopy {
    private const val PREFS = "wallpaper_copy"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun file(c: Context, screen: Screen, part: String) =
        File(c.filesDir, "wallpaper-${screen.name.lowercase()}-$part.jpg")

    private fun currentId(c: Context) =
        runCatching { WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)

    /** Keeps [crop] of [bitmap], just set on [screen], no taller than [height]. Off the main thread. */
    fun save(c: Context, screen: Screen, bitmap: Bitmap, crop: Rect, height: Int) {
        val id = currentId(c)
        if (id <= 0 || crop.isEmpty) return
        val h = minOf(crop.height(), maxOf(1, height))
        val w = maxOf(1, (crop.width() * h / crop.height().toFloat()).roundToInt())
        val sharp = scaled(bitmap, crop, w, h)
        // The far one first shrinks through the soft one, so no detail is skipped over.
        val soft = blurred(shrunk(sharp, 320), 4)
        val far = blurred(shrunk(soft, 160), 9)
        prefs(c).edit().remove(screen.name).commit()
        for ((part, b) in listOf("sharp" to sharp, "soft" to soft, "far" to far)) {
            file(c, screen, part).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 93, it) }
        }
        prefs(c).edit().putInt(screen.name, id).commit()
    }

    /** The copy of the wallpaper showing now, this [screen]'s first; null when Kairo didn't set it. Off the main thread. */
    fun load(c: Context, screen: Screen): Picture? {
        val id = currentId(c)
        if (id <= 0) return null
        val from =
            listOf(screen, if (screen == Screen.COVER) Screen.INNER else Screen.COVER)
                .firstOrNull { prefs(c).getInt(it.name, -1) == id } ?: return null
        fun read(part: String) = BitmapFactory.decodeFile(file(c, from, part).path)
        return Picture(read("sharp") ?: return null, read("soft") ?: return null, read("far") ?: return null)
    }

    private fun scaled(b: Bitmap, from: Rect, w: Int, h: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(b, from, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        }

    /** Halved until it is [width] px wide: one big step would only look at a few of its pixels. */
    private fun shrunk(b: Bitmap, width: Int): Bitmap {
        var out = b
        while (out.width > width) {
            val w = maxOf(width, out.width / 2)
            out = scaled(out, Rect(0, 0, out.width, out.height), w, maxOf(1, out.height * w / out.width))
        }
        return out
    }

    private fun blurred(b: Bitmap, radius: Int): Bitmap {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        boxBlur(px, b.width, b.height, radius)
        return Bitmap.createBitmap(px, b.width, b.height, Bitmap.Config.ARGB_8888)
    }
}

/** Blurs [px], [w] by [h] opaque pixels, in place: three box passes each way, close to a Gaussian. */
fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int) {
    val line = IntArray(maxOf(w, h))
    fun pass(start: Int, step: Int, n: Int) {
        for (i in 0 until n) line[i] = px[start + i * step]
        val span = 2 * radius + 1
        var r = 0
        var g = 0
        var b = 0
        fun add(i: Int, sign: Int) {
            val c = line[i.coerceIn(0, n - 1)]
            r += sign * (c shr 16 and 0xFF)
            g += sign * (c shr 8 and 0xFF)
            b += sign * (c and 0xFF)
        }
        for (i in -radius..radius) add(i, 1)
        for (i in 0 until n) {
            px[start + i * step] = (0xFF shl 24) or (r / span shl 16) or (g / span shl 8) or (b / span)
            add(i + radius + 1, 1)
            add(i - radius, -1)
        }
    }
    repeat(3) {
        for (y in 0 until h) pass(y * w, 1, w)
        for (x in 0 until w) pass(x, w, h)
    }
}
