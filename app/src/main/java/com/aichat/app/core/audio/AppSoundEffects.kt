package com.aichat.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.aichat.app.R

/**
 * Short UI cues bundled with the app. The listening cue is preloaded so the
 * first tap on the voice button is not silent.
 */
class AppSoundEffects(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private val pool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private var cueId = 0
    private var cueLoaded = false
    private var playWhenLoaded = false

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (sampleId == cueId && status == 0) {
                cueLoaded = true
                if (playWhenLoaded) {
                    playWhenLoaded = false
                    playCue()
                }
            }
        }
        cueId = pool.load(context.applicationContext, R.raw.bee_chat_sound, 1)
    }

    fun playListeningCue() {
        vibrate()
        if (cueLoaded) playCue() else playWhenLoaded = true
    }

    private fun playCue() {
        if (cueId != 0) pool.play(cueId, CUE_VOLUME, CUE_VOLUME, 1, 0, 1f)
    }

    private fun vibrate() {
        val device = vibrator?.takeIf { it.hasVibrator() } ?: return
        runCatching {
            device.vibrate(
                VibrationEffect.createOneShot(
                    VIBRATION_MS,
                    VibrationEffect.DEFAULT_AMPLITUDE,
                ),
            )
        }
    }

    private companion object {
        // App-level gain, independent of the phone's media volume setting. The
        // device volume still sets the maximum the cue can reach.
        const val CUE_VOLUME = 0.0875f
        const val VIBRATION_MS = 30L
    }
}
