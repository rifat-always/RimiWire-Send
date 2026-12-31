package com.example.sharedrop.core

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Provides subtle haptic and notification sound cues when transfers succeed or fail.
 * Respects user preferences stored in SettingsDataStore.
 */
object TransferFeedbackHelper {

    fun playCompleted(
        context: Context,
        hapticEnabled: Boolean,
        soundEnabled: Boolean
    ) {
        if (hapticEnabled) {
            vibrate(context, longArrayOf(0L, 40L, 55L, 70L), intArrayOf(0, 140, 0, 200))
        }
        if (soundEnabled) {
            playSystemTone(context, RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    fun playFailed(
        context: Context,
        hapticEnabled: Boolean,
        soundEnabled: Boolean
    ) {
        if (hapticEnabled) {
            vibrate(context, longArrayOf(0L, 120L, 70L, 120L), intArrayOf(0, 220, 0, 220))
        }
        if (soundEnabled) {
            playSystemTone(context, RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    private fun vibrate(context: Context, timings: LongArray, amplitudes: IntArray) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        }
    }

    private fun playSystemTone(context: Context, type: Int) {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(type) ?: return
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
            ringtone.play()
        }
    }
}
