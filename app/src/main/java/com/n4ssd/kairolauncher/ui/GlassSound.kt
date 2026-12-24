package com.n4ssd.kairolauncher.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.provider.Settings
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.R

/**
 * The glass's three sounds: a crack, a longer one, and the pane coming down. Silent when the phone is on silent or
 * vibrate. At the media volume, or the system's when media is all the way down.
 */
class GlassSound(private val context: Context) {
    private val media = context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    private val pool =
        SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (media) AudioAttributes.USAGE_GAME else AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
    private val blows = intArrayOf(R.raw.glass_1, R.raw.glass_2, R.raw.glass_3).map { pool.load(context, it, 1) }

    /** The sound of the [blow]th blow, 1 to 3, at [volume], never quite at the same pitch. */
    fun play(blow: Int, volume: Float) {
        android.util.Log.i("VERRE", "blow=$blow volume=$volume")
        if (volume <= 0f) return
        // The phone's own switch: AudioManager says silent whenever Do not disturb is on, ringer or not.
        val ringer = Settings.Global.getInt(context.contentResolver, Settings.Global.MODE_RINGER, AudioManager.RINGER_MODE_NORMAL)
        if (ringer != AudioManager.RINGER_MODE_NORMAL) return
        val id = pool.play(blows[blow - 1], volume, volume, 1, 0, 0.96f + Math.random().toFloat() * 0.08f)
        android.util.Log.i("VERRE", "stream=$id")
    }

    fun release() = pool.release()
}

/** How loud the sound [key] is, 0 to 1: Kairo's own volume, and nothing once its switch is off. */
fun KairoActivity.soundVolume(key: String): Float = if (looks.on(key)) looks.int("soundVolume") / 100f else 0f
