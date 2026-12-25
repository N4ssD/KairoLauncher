package com.n4ssd.kairolauncher.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.provider.Settings
import com.n4ssd.kairolauncher.KairoActivity

/**
 * Some of Kairo's sounds, loaded to be played at once. Silent when the phone is on silent or vibrate. At the media
 * volume, or the system's when media is all the way down.
 */
class KairoSound(private val context: Context, vararg sounds: Int) {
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
    private val loaded = sounds.map { pool.load(context, it, 1) }

    /** Plays the sound [which], in the order given, at [volume], never quite at the same pitch. */
    fun play(which: Int, volume: Float) {
        if (volume <= 0f) return
        // The phone's own switch: AudioManager says silent whenever Do not disturb is on, ringer or not.
        val ringer = Settings.Global.getInt(context.contentResolver, Settings.Global.MODE_RINGER, AudioManager.RINGER_MODE_NORMAL)
        if (ringer != AudioManager.RINGER_MODE_NORMAL) return
        android.util.Log.i("PLOP", "played $which $volume")
        pool.play(loaded[which], volume, volume, 1, 0, 0.96f + Math.random().toFloat() * 0.08f)
    }

    fun release() = pool.release()
}

/** How loud the sound [key] is, 0 to 1: Kairo's own volume, and nothing once its switch is off. */
fun KairoActivity.soundVolume(key: String): Float = if (looks.on(key)) looks.int("soundVolume") / 100f else 0f
