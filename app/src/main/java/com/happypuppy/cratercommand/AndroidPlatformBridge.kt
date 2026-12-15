package com.happypuppy.cratercommand

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AndroidHapticDriver(context: Context) : HapticDriver {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    override fun trigger(kind: HapticKind) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val effect = when (kind) {
            HapticKind.UI_TAP -> VibrationEffect.createOneShot(14L, 70)
            HapticKind.AIM_DETENT -> VibrationEffect.createOneShot(8L, 45)
            HapticKind.FIRE_LIGHT -> VibrationEffect.createOneShot(24L, 120)
            HapticKind.FIRE_HEAVY -> VibrationEffect.createOneShot(46L, 210)
            HapticKind.EXPLOSION -> VibrationEffect.createOneShot(60L, 240)
            HapticKind.MATCH_OVER -> VibrationEffect.createWaveform(longArrayOf(0, 35, 50, 55), -1)
        }
        try {
            vib.vibrate(effect)
        } catch (_: Exception) {
            // Ignore hardware/emulator vibration errors safely.
        }
    }
}
