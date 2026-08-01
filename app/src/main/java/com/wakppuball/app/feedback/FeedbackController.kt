package com.wakppuball.app.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.Vibrator
import com.wakppuball.app.R

class FeedbackController(context: Context) : AutoCloseable {
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val microCrackSound = soundPool.load(context, R.raw.wax_micro_crack, 1)
    private val breakSound = soundPool.load(context, R.raw.wax_break, 1)
    private var lastDamageStep = 0
    private var lastPressureStep = 0
    private var lastWaxRemovalStep = 0

    fun updateSqueeze(pressure: Float, damage: Float) {
        if (pressure <= 0f) {
            lastPressureStep = 0
            return
        }

        val pressureStep = (pressure.coerceIn(0f, 1f) * 8f).toInt()
        if (pressureStep < lastPressureStep) {
            lastPressureStep = pressureStep
        }
        val step = (damage.coerceIn(0f, 1f) * 12f).toInt()
        if (step + 2 < lastDamageStep) {
            lastDamageStep = step
        }
        if (step <= lastDamageStep) {
            if (pressure >= 0.55f && pressureStep > lastPressureStep) {
                vibrateCrack(
                    durationMillis = (14 + pressureStep).toLong(),
                    amplitude = (112 + pressureStep * 9).coerceAtMost(184),
                )
            }
            lastPressureStep = pressureStep
            return
        }
        lastDamageStep = step
        lastPressureStep = pressureStep

        when {
            step < 5 -> {
                vibrateCrack(
                    durationMillis = (20 + step).toLong(),
                    amplitude = 148 + step * 8,
                )
                playCrunch(
                    intensity = 0.28f + step * 0.06f,
                    pitch = 1.08f + step * 0.015f,
                )
            }

            step < 10 -> {
                vibrateCrack(
                    durationMillis = (24 + step).toLong(),
                    amplitude = (166 + step * 7).coerceAtMost(226),
                )
                playCrunch(
                    intensity = 0.52f + (step - 5) * 0.055f,
                    pitch = 1.03f - (step % 3) * 0.035f,
                    includeDeepSnap = step >= 8,
                )
            }

            else -> {
                vibrateCrack(durationMillis = 36L, amplitude = 236)
                playCrunch(intensity = 0.86f, pitch = 0.90f, includeDeepSnap = true)
            }
        }
    }

    fun breakBall() {
        lastDamageStep = 12
        lastPressureStep = 8
        vibrateCrack(durationMillis = 54L, amplitude = 255)
    }

    fun updateWaxRemoval(removalProgress: Float) {
        val step = (removalProgress.coerceIn(0f, 1f) * 36f).toInt()
        if (step <= lastWaxRemovalStep) return
        lastWaxRemovalStep = step
        vibrateCrack(durationMillis = 27L, amplitude = 198)
        val pitch = 1.04f - removalProgress.coerceIn(0f, 1f) * 0.12f
        playCrunch(
            intensity = 0.60f + removalProgress.coerceIn(0f, 1f) * 0.18f,
            pitch = pitch,
            includeDeepSnap = step % 6 == 0,
        )
    }

    private fun playCrunch(
        intensity: Float,
        pitch: Float,
        includeDeepSnap: Boolean = false,
    ) {
        val strength = intensity.coerceIn(0f, 1f)
        val basePitch = pitch.coerceIn(0.72f, 1.28f)
        val sound = if (includeDeepSnap) breakSound else microCrackSound
        val volume = if (includeDeepSnap) {
            0.28f + strength * 0.44f
        } else {
            0.20f + strength * 0.38f
        }
        val playbackPitch = if (includeDeepSnap) {
            (basePitch * 0.94f).coerceIn(0.74f, 1.20f)
        } else {
            basePitch
        }
        soundPool.play(
            sound,
            volume,
            volume,
            1,
            0,
            playbackPitch,
        )
    }

    private fun vibrateCrack(durationMillis: Long, amplitude: Int) {
        val deviceVibrator = vibrator ?: return
        if (!deviceVibrator.hasVibrator()) return
        val effectiveAmplitude = if (deviceVibrator.hasAmplitudeControl()) {
            amplitude.coerceIn(1, 255)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        deviceVibrator.vibrate(
            VibrationEffect.createOneShot(durationMillis, effectiveAmplitude),
        )
    }

    fun reset() {
        lastDamageStep = 0
        lastPressureStep = 0
        lastWaxRemovalStep = 0
        vibrator?.cancel()
        soundPool.autoPause()
        soundPool.autoResume()
    }

    override fun close() {
        vibrator?.cancel()
        soundPool.release()
    }
}
