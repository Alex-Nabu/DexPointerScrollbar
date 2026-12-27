package app.dexpointer.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import app.dexpointer.logic.HapticTick

/**
 * Plays scroll ticks with the strongest API the phone supports.
 * Galaxy S23+ exposes composition primitives, including PRIMITIVE_TICK.
 */
class HapticPlayer(context: Context) {
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private val tickSupported: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)

    private val lowTickSupported: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)

    private val clickSupported: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)

    fun playTicks(ticks: List<HapticTick>, view: View? = null) {
        if (ticks.isEmpty() || !vibrator.hasVibrator()) return
        view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val intensity = ticks.last().intensity.coerceIn(0.05f, 1f)
        val effect = composeTick(intensity) ?: fallbackTick(intensity)
        vibrator.vibrate(effect)
    }

    fun playClick(view: View? = null, intensity: Float = 1f) {
        val strength = intensity.coerceIn(0f, 1f)
        if (strength <= 0f) return
        view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if (!vibrator.hasVibrator()) return
        val effect = when {
            clickSupported -> VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, strength)
                .compose()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            vibrator.hasAmplitudeControl() ->
                VibrationEffect.createOneShot(12, (strength * 255f).toInt().coerceIn(1, 255))
            else -> VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        vibrator.vibrate(effect)
    }

    fun playTopEdge() {
        if (!vibrator.hasVibrator()) return
        val effect = composeTick(0.45f) ?: fallbackTick(0.45f)
        vibrator.vibrate(effect)
    }

    fun playDragReady() {
        if (!vibrator.hasVibrator()) return
        val effect = composeTick(0.85f) ?: fallbackTick(0.85f)
        vibrator.vibrate(effect)
    }

    fun playRightClick() {
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 28, 70, 28),
                    intArrayOf(0, 220, 0, 220),
                    -1,
                ),
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(longArrayOf(0, 28, 70, 28), -1)
        }
    }

    private fun composeTick(intensity: Float): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !tickSupported) return null
        val primitive = if (intensity < 0.45f && lowTickSupported) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
        return VibrationEffect.startComposition()
            .addPrimitive(primitive, intensity)
            .compose()
    }

    private fun fallbackTick(intensity: Float): VibrationEffect {
        val amplitude = (intensity * 255f).toInt().coerceIn(1, 255)
        return if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createOneShot(12, amplitude)
        } else {
            VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE)
        }
    }
}
