package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

enum class OrbVisualMode {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
}

/**
 * Custom Jetpack Compose Canvas futuristic voice orb reacting in real time to microphone
 * audio amplitude, Gemini neural processing, and TTS playback states.
 */
@Composable
fun NeuralOrb(
    mode: OrbVisualMode,
    audioLevel: Float,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTagName: String = "voice_orb_button",
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val transition = rememberInfiniteTransition(label = "neural_orb_motion")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    OrbVisualMode.PROCESSING -> 2600
                    OrbVisualMode.LISTENING -> 4200
                    OrbVisualMode.SPEAKING -> 5000
                    OrbVisualMode.IDLE -> 11000
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )

    val breathScale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    OrbVisualMode.LISTENING -> 650
                    OrbVisualMode.PROCESSING -> 900
                    OrbVisualMode.SPEAKING -> 750
                    OrbVisualMode.IDLE -> 2600
                },
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath_scale",
    )

    val smoothAudioLevel by animateFloatAsState(
        targetValue = if (mode == OrbVisualMode.LISTENING) audioLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.65f),
        label = "audio_level",
    )

    val activeAccent = when (mode) {
        OrbVisualMode.IDLE -> primaryColor
        OrbVisualMode.LISTENING -> primaryColor
        OrbVisualMode.PROCESSING -> tertiaryColor
        OrbVisualMode.SPEAKING -> secondaryColor
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = activeAccent),
                onClick = onClick,
            )
            .testTag(testTagName),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val minDim = minOf(this.size.width, this.size.height)
            val baseRadius = minDim * 0.28f
            val voiceBoost = smoothAudioLevel * minDim * 0.12f

            // Outer atmospheric radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = if (mode == OrbVisualMode.IDLE) 0.24f else 0.42f),
                        primaryColor.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = minDim * 0.50f * breathScale,
                ),
                radius = minDim * 0.50f,
                center = center,
            )

            // Reactive voice amplitude ring when listening or speaking
            if (mode == OrbVisualMode.LISTENING || mode == OrbVisualMode.SPEAKING) {
                val pulseRadius = baseRadius + (minDim * 0.11f * breathScale) + voiceBoost
                drawCircle(
                    color = activeAccent.copy(alpha = 0.35f),
                    radius = pulseRadius.coerceAtMost(minDim * 0.48f),
                    center = center,
                    style = Stroke(width = minDim * 0.015f),
                )
            }

            // Three luminous interlocking orbital rings (echoing Aether icon geometry)
            val ringWidth = minDim * 0.72f
            val ringHeight = minDim * 0.42f
            val ringTopLeft = Offset(center.x - ringWidth / 2f, center.y - ringHeight / 2f)
            val ringStroke = (minDim * 0.018f).coerceAtLeast(2f)

            rotate(degrees = orbitAngle, pivot = center) {
                drawOval(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.15f),
                            activeAccent.copy(alpha = 0.92f),
                            primaryColor.copy(alpha = 0.2f),
                        ),
                        center = center,
                    ),
                    topLeft = ringTopLeft,
                    size = Size(ringWidth, ringHeight),
                    style = Stroke(width = ringStroke, cap = StrokeCap.Round),
                )
            }

            rotate(degrees = -orbitAngle * 0.8f + 60f, pivot = center) {
                drawOval(
                    color = primaryColor.copy(alpha = 0.45f),
                    topLeft = ringTopLeft,
                    size = Size(ringWidth, ringHeight),
                    style = Stroke(width = ringStroke * 0.85f),
                )
            }

            rotate(degrees = orbitAngle * 0.5f + 120f, pivot = center) {
                drawOval(
                    color = activeAccent.copy(alpha = 0.32f),
                    topLeft = ringTopLeft,
                    size = Size(ringWidth, ringHeight),
                    style = Stroke(width = ringStroke * 0.75f),
                )
            }

            // Luminous inner core sphere
            val coreRadius = (baseRadius * breathScale + voiceBoost * 0.35f)
                .coerceAtMost(minDim * 0.34f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent,
                        primaryColor.copy(alpha = 0.85f),
                        surfaceColor,
                    ),
                    center = Offset(center.x - coreRadius * 0.2f, center.y - coreRadius * 0.2f),
                    radius = coreRadius * 1.4f,
                ),
                radius = coreRadius,
                center = center,
            )
        }

        val icon = when (mode) {
            OrbVisualMode.IDLE -> Icons.Rounded.Mic
            OrbVisualMode.LISTENING -> Icons.Rounded.GraphicEq
            OrbVisualMode.PROCESSING -> Icons.Rounded.AutoAwesome
            OrbVisualMode.SPEAKING -> Icons.Rounded.VolumeUp
        }

        Icon(
            imageVector = icon,
            contentDescription = stringResource(R.string.cd_voice_orb),
            tint = onPrimary,
            modifier = Modifier.size(size * 0.27f),
        )
    }
}
