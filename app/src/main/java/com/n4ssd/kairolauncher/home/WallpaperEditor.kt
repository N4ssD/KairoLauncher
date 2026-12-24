package com.n4ssd.kairolauncher.home

import android.app.Dialog
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.model.homeScreen
import kotlin.math.max
import com.n4ssd.kairolauncher.ui.VIOLET

/** The longest side the picture is decoded at: enough for any phone screen, small enough for memory. */
private const val WALLPAPER_MAX_SIDE = 4096

/** Decodes [uri] upright (its EXIF turn applied) and no bigger than [WALLPAPER_MAX_SIDE]. */
private fun Context.decodeWallpaper(uri: Uri): Bitmap? =
    runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > WALLPAPER_MAX_SIDE) sample *= 2
            val raw =
                contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return null
            val turn =
                runCatching {
                        contentResolver.openInputStream(uri)?.use {
                            when (
                                android.media.ExifInterface(it)
                                    .getAttributeInt(
                                        android.media.ExifInterface.TAG_ORIENTATION,
                                        android.media.ExifInterface.ORIENTATION_NORMAL,
                                    )
                            ) {
                                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                else -> 0f
                            }
                        } ?: 0f
                    }
                    .getOrDefault(0f)
            if (turn == 0f) raw
            else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn) }, true)
        }
        .getOrNull()

/**
 * The picture under a fixed frame, the frame being the whole screen: one finger moves it, two fingers zoom it, and it
 * always covers the screen. [crop] is what the screen shows, in the picture's own pixels.
 */
private class WallpaperCropView(context: Context, private val bitmap: Bitmap) : View(context) {
    private val m = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private val scaler =
        ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(d: ScaleGestureDetector): Boolean {
                    m.postScale(d.scaleFactor, d.scaleFactor, d.focusX, d.focusY)
                    fit()
                    return true
                }
            },
        )

    private fun minScale() = max(width / bitmap.width.toFloat(), height / bitmap.height.toFloat())

    private fun scale() = FloatArray(9).also(m::getValues)[Matrix.MSCALE_X]

    /** Never smaller than the screen, never beyond four times a fill, and never leaving a gap at an edge. */
    private fun fit() {
        val s = scale()
        val lo = minScale()
        if (s < lo) m.postScale(lo / s, lo / s, width / 2f, height / 2f)
        else if (s > lo * 4) m.postScale(lo * 4 / s, lo * 4 / s, width / 2f, height / 2f)
        val r = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()).also(m::mapRect)
        var dx = 0f
        var dy = 0f
        if (r.left > 0) dx = -r.left else if (r.right < width) dx = width - r.right
        if (r.top > 0) dy = -r.top else if (r.bottom < height) dy = height - r.bottom
        m.postTranslate(dx, dy)
        invalidate()
    }

    /** Back to the picture filling the screen, centred. */
    fun center() {
        val s = minScale()
        m.setScale(s, s)
        m.postTranslate((width - bitmap.width * s) / 2, (height - bitmap.height * s) / 2)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = center()

    override fun onDraw(canvas: Canvas) {
        canvas.drawBitmap(bitmap, m, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x
                lastY = e.y
                dragging = true
            }
            MotionEvent.ACTION_POINTER_DOWN -> dragging = false
            MotionEvent.ACTION_POINTER_UP -> {
                val i = if (e.actionIndex == 0) 1 else 0
                lastX = e.getX(i)
                lastY = e.getY(i)
                dragging = true
            }
            MotionEvent.ACTION_MOVE ->
                if (dragging && e.pointerCount == 1 && !scaler.isInProgress) {
                    m.postTranslate(e.x - lastX, e.y - lastY)
                    lastX = e.x
                    lastY = e.y
                    fit()
                }
        }
        return true
    }

    fun crop(): Rect {
        val inv = Matrix()
        m.invert(inv)
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat()).also(inv::mapRect)
        return Rect(
            r.left.toInt().coerceIn(0, bitmap.width - 1),
            r.top.toInt().coerceIn(0, bitmap.height - 1),
            r.right.toInt().coerceIn(1, bitmap.width),
            r.bottom.toInt().coerceIn(1, bitmap.height),
        )
    }
}

/**
 * The wallpaper editor, as Nova has one: the picked picture fills the screen, moved and zoomed under the thumb to
 * centre what matters, then set for the home screen, the lock screen or both.
 */
fun MainActivity.editWallpaper(uri: Uri) {
    val bitmap = decodeWallpaper(uri) ?: return toast(R.string.wallpaper_unreadable)
    val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    val crop = WallpaperCropView(this, bitmap)
    var target = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK

    fun pill(text: String, filled: Boolean, onClick: () -> Unit) =
        TextView(this).apply {
            this.text = text
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            val pad = (14 * dp).toInt()
            setPadding(pad, (10 * dp).toInt(), pad, (10 * dp).toInt())
            background =
                GradientDrawable().apply {
                    cornerRadius = 40 * dp
                    setColor(if (filled) VIOLET.accent else 0x88000000.toInt())
                }
            setOnClickListener { onClick() }
        }

    val targets =
        listOf(
            R.string.wallpaper_both to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
            R.string.wallpaper_home to WallpaperManager.FLAG_SYSTEM,
            R.string.wallpaper_lock to WallpaperManager.FLAG_LOCK,
        )
    val chips = mutableListOf<TextView>()
    val chipRow =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER
            targets.forEach { (label, flag) ->
                val chip =
                    pill(getString(label), flag == target) {
                        target = flag
                        chips.forEachIndexed { i, c ->
                            val on = targets[i].second == target
                            (c.background as GradientDrawable).setColor(if (on) VIOLET.accent else 0x88000000.toInt())
                        }
                    }
                chips += chip
                addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginStart = (4 * dp).toInt(); marginEnd = (4 * dp).toInt() })
            }
        }
    val actions =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(pill(getString(R.string.cancel), false) { dialog.dismiss() })
            addView(
                pill(getString(R.string.wallpaper_center), false) { crop.center() },
                LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * dp).toInt(); marginEnd = (8 * dp).toInt() },
            )
            addView(
                pill(getString(R.string.wallpaper_apply), true) {
                    val hint = crop.crop()
                    val flag = target
                    val screen = homeScreen()
                    val height = crop.height
                    dialog.dismiss()
                    Thread {
                            val ok =
                                runCatching {
                                        WallpaperManager.getInstance(this@editWallpaper)
                                            .setBitmap(bitmap, hint, true, flag)
                                    }
                                    .isSuccess
                            // For the glass of the edit mode. Without its copy it does with a simpler glass.
                            if (ok && flag and WallpaperManager.FLAG_SYSTEM != 0)
                                runCatching { WallpaperCopy.save(applicationContext, screen, bitmap, hint, height) }
                                    .onFailure { android.util.Log.w("Kairo", "wallpaper copy failed", it) }
                            runOnUiThread { toast(if (ok) R.string.wallpaper_set else R.string.no_app_handles) }
                        }
                        .start()
                },
            )
        }
    val bar =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(chipRow, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = (10 * dp).toInt() })
            addView(actions)
        }
    val hint =
        TextView(this).apply {
            setText(R.string.wallpaper_hint)
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            setShadowLayer(6f, 0f, 0f, 0xFF000000.toInt())
            gravity = Gravity.CENTER
        }
    val root =
        FrameLayout(this).apply {
            addView(crop, ViewGroup.LayoutParams(-1, -1))
            addView(hint, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { topMargin = (56 * dp).toInt() })
            addView(
                pill(getString(R.string.wallpaper_phone), false) {
                    dialog.dismiss()
                    homeMenus.openWallpaperPicker()
                },
                FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (96 * dp).toInt() },
            )
            addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (56 * dp).toInt() })
        }
    dialog.setContentView(root)
    dialog.window?.apply {
        setLayout(-1, -1)
        addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
    }
    dialog.show()
}
