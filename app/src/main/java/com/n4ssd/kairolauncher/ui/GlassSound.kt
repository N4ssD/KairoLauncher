package com.n4ssd.kairolauncher.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import com.n4ssd.kairolauncher.R

/** The glass's three sounds: a crack, a longer one, and the pane coming down. Silent when the phone is. */
class GlassSound(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool =
        SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
    private val blows = intArrayOf(R.raw.glass_1, R.raw.glass_2, R.raw.glass_3).map { pool.load(context, it, 1) }

    /** The sound of the [blow]th blow, 1 to 3, never quite at the same pitch. */
    fun play(blow: Int) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        pool.play(blows[blow - 1], 0.85f, 0.85f, 1, 0, 0.96f + Math.random().toFloat() * 0.08f)
    }

    fun release() = pool.release()
}
