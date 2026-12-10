package com.example.myapplication.keyboard

import android.content.Context
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.myapplication.R
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import com.example.myapplication.settings.KeyboardOptions

class KeyFeedback(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val sounds = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ready = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val clips: List<Int>
    init {
        sounds.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready.add(id) }
        clips = listOf(R.raw.key_letter, R.raw.key_space, R.raw.key_delete, R.raw.key_enter, R.raw.key_control)
            .map { sounds.load(context, it, 1) }
    }
    fun play(action: KeyAction, options: KeyboardOptions) {
        if (action.type == ActionType.NONE) return
        if (options.soundVolume > 0 && audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            val index = when {
                action.type == ActionType.BACKSPACE || action.type == ActionType.DELETE_WORD -> 2
                action.type == ActionType.ENTER -> 3
                action.text == " " -> 1
                action.type != ActionType.TEXT -> 4
                else -> 0
            }
            val volume = 0.5f * kotlin.math.sqrt(options.soundVolume / 100f)
            if (clips[index] in ready) sounds.play(clips[index], volume, volume, 1, 0, 1f)
        }
        if (options.vibrationStrength > 0 && vibrator?.hasVibrator() == true) {
            val duration = (5 + options.vibrationStrength / 5).toLong()
            if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(duration, (options.vibrationStrength * 255 / 100).coerceAtLeast(1)))
            else { @Suppress("DEPRECATION") vibrator.vibrate(duration) }
        }
    }
    fun release() { sounds.release(); ready.clear() }
}
