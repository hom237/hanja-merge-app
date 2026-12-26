package com.hanjamerge.app.game

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** 진동 (웹 haptic + HNAT): 붙을 때 '톡'(LIGHT) · 꺼낼 때(MEDIUM) · 합성 '찰싹-쿵'(HEAVY). 설정 끄기는 5단계 */
class Haptic(ctx: Context) {
    private val vib: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    } catch (_: Exception) { null }
    var on = true

    fun light() = buzz(longArrayOf(0, 20))
    fun medium() = buzz(longArrayOf(0, 35))
    fun heavy() = buzz(longArrayOf(0, 30, 55, 50))

    private fun buzz(p: LongArray) {
        val v = vib ?: return
        if (!on || !v.hasVibrator()) return
        try { v.vibrate(VibrationEffect.createWaveform(p, -1)) } catch (_: Exception) {}
    }
}
