package com.nessuno6.jarvis.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiEasing
import kotlin.math.sin

/**
 * Jarvis warm orange gradient palette & motion copied from My Collection's Bixby-style audio recorder
 * (`VoiceCaptureOverlayActivity`), re-toned into a layered sunset-orange aura.
 */
object JarvisBrand {
    val DeepOrange = Color(0xFFE0480F)   // ONEUI-OK: user-requested orange gradient
    val VibrantOrange = Color(0xFFFF6B1A) // ONEUI-OK: user-requested orange gradient
    val WarmAmber = Color(0xFFFF9636)    // ONEUI-OK: user-requested orange gradient
    val SoftApricot = Color(0xFFFFB969)  // ONEUI-OK: user-requested orange gradient
    val CoralGlow = Color(0xFFFF5E3A)    // ONEUI-OK: user-requested orange gradient

    val OrangeGradient: Brush = Brush.linearGradient(
        listOf(WarmAmber, VibrantOrange, DeepOrange),
    )

    val OrangePillGradient: Brush = Brush.horizontalGradient(
        listOf(VibrantOrange, WarmAmber),
    )
}

/**
 * Full-screen U-shaped ambient bottom & side-edge orange aura copied from My Collection's
 * audio recorder (`VoiceCaptureOverlayActivity`), feathering seamlessly into the page background
 * with zero hard horizontal cutoff. Reacts smoothly to live voice `rmsLevel` and `isActive` state.
 */
@Composable
fun JarvisOrangeAuraBackground(
    isListening: Boolean,
    isThinking: Boolean,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
) {
    val isDark = OneUi.colors.isDark
    val infinite = rememberInfiniteTransition(label = "jarvis_orange_aura")
    val glowPulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isThinking) 1150 else 2600, easing = OneUiEasing.Default),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "jarvis_glow_pulse",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Calm ambient presence when idle; brightens and reacts to microphone RMS when listening/thinking
        val baseDrive = when {
            isListening -> 0.34f + rmsLevel * 0.22f
            isThinking -> 0.38f
            else -> if (isDark) 0.22f else 0.19f
        }
        val calmIntensity = (baseDrive * glowPulse).coerceIn(0.14f, 0.56f)

        // 1. Soft top-center ambient sunrise glow (subtle warm atmosphere)
        drawRect(
            brush = Brush.radialGradient(
                0.00f to JarvisBrand.WarmAmber.copy(alpha = calmIntensity * if (isDark) 0.26f else 0.22f),
                0.55f to JarvisBrand.VibrantOrange.copy(alpha = calmIntensity * 0.08f),
                1.00f to Color.Transparent,
                center = Offset(w * 0.50f, h * 0.04f),
                radius = (w * 0.78f).coerceAtLeast(h * 0.32f),
            ),
        )

        // 2. Soft vertical bottom wash sweeping smoothly into the lower ~38% of viewport
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.54f to Color.Transparent,
                0.76f to JarvisBrand.SoftApricot.copy(alpha = calmIntensity * 0.22f),
                0.90f to JarvisBrand.WarmAmber.copy(alpha = calmIntensity * 0.46f),
                1.00f to JarvisBrand.VibrantOrange.copy(alpha = calmIntensity * 0.62f),
                startY = 0f,
                endY = h,
            ),
        )

        // 3. Left & bottom-left deep tangerine lobe (curves gently up the left edge)
        drawRect(
            brush = Brush.radialGradient(
                0.00f to JarvisBrand.CoralGlow.copy(alpha = (calmIntensity * 0.92f).coerceIn(0f, 0.56f)),
                0.45f to JarvisBrand.VibrantOrange.copy(alpha = (calmIntensity * 0.46f).coerceIn(0f, 0.30f)),
                0.80f to JarvisBrand.WarmAmber.copy(alpha = (calmIntensity * 0.12f).coerceIn(0f, 0.10f)),
                1.00f to Color.Transparent,
                center = Offset(w * 0.08f, h * 0.93f),
                radius = (h * 0.38f).coerceAtLeast(w * 0.65f),
            ),
        )

        // 4. Center luminous orange-gold blend right behind the floating capsule
        drawRect(
            brush = Brush.radialGradient(
                0.00f to JarvisBrand.VibrantOrange.copy(alpha = (calmIntensity * 0.84f).coerceIn(0f, 0.50f)),
                0.50f to JarvisBrand.WarmAmber.copy(alpha = (calmIntensity * 0.36f).coerceIn(0f, 0.24f)),
                1.00f to Color.Transparent,
                center = Offset(w * 0.50f, h * 0.97f),
                radius = (h * 0.32f).coerceAtLeast(w * 0.58f),
            ),
        )

        // 5. Lower-right & right-edge golden apricot lobe (curves gently up the right edge)
        drawRect(
            brush = Brush.radialGradient(
                0.00f to JarvisBrand.SoftApricot.copy(alpha = (calmIntensity * 0.86f).coerceIn(0f, 0.48f)),
                0.45f to JarvisBrand.WarmAmber.copy(alpha = (calmIntensity * 0.42f).coerceIn(0f, 0.26f)),
                0.80f to JarvisBrand.CoralGlow.copy(alpha = (calmIntensity * 0.10f).coerceIn(0f, 0.09f)),
                1.00f to Color.Transparent,
                center = Offset(w * 0.92f, h * 0.93f),
                radius = (h * 0.38f).coerceAtLeast(w * 0.65f),
            ),
        )
    }
}

/**
 * Iconic 4-bar live audio equalizer animation copied directly from My Collection's audio recorder
 * (`VoiceCaptureOverlayActivity`), recolored with Jarvis's vibrant vertical orange gradients.
 */
@Composable
fun JarvisOrangeEqualizerBars(
    active: Boolean,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "jarvis_eq_wave")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing), // ONEUI-OK: continuous ambient equalizer loop
            repeatMode = RepeatMode.Restart,
        ),
        label = "jarvis_wave_phase",
    )

    val barGradients = listOf(
        Brush.verticalGradient(listOf(Color(0xFFFFBE6B), Color(0xFFFF6B1A))), // ONEUI-OK: orange equalizer
        Brush.verticalGradient(listOf(Color(0xFFFFA542), Color(0xFFE84A12))), // ONEUI-OK: orange equalizer
        Brush.verticalGradient(listOf(Color(0xFFFFB252), Color(0xFFFF5E1A))), // ONEUI-OK: orange equalizer
        Brush.verticalGradient(listOf(Color(0xFFFFC978), Color(0xFFFF7A26))), // ONEUI-OK: orange equalizer
    )
    val barOffsets = listOf(0f, 1.3f, 2.6f, 3.9f)
    val barWeights = listOf(0.68f, 1.0f, 0.88f, 0.62f)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        barGradients.forEachIndexed { idx, brush ->
            val oscillation = if (active) {
                (0.5f + 0.5f * sin(wavePhase + barOffsets[idx])).toFloat()
            } else {
                // Subtle calm resting wave even when idle
                (0.35f + 0.25f * sin(wavePhase * 0.5f + barOffsets[idx])).toFloat()
            }
            val effectiveRms = if (active) rmsLevel.coerceIn(0.28f, 1f) else 0.22f
            val targetHeight = (7f + (effectiveRms * 18f * barWeights[idx] * (0.45f + 0.55f * oscillation)))
                .coerceIn(7f, 26f).dp
            val animatedHeight by animateDpAsState(
                targetValue = targetHeight,
                animationSpec = tween(durationMillis = 100),
                label = "jarvis_eq_bar_$idx",
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(animatedHeight)
                    .clip(CircleShape)
                    .background(brush),
            )
        }
    }
}
