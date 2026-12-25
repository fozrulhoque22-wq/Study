package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CompanionMood
import com.example.data.CompanionPersona
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated 2D anime companion hero card featuring:
 * - Idle breathing float + subtle scale pulse
 * - Periodic soft blinking eyelids synced on a natural timer
 * - Lip / mouth talking motion synced to TTS speaking & microphone RMS
 * - Mood-colored glowing halo rings, floating sparkles, and live audio waveform bars
 */
@Composable
fun AikoHeroView(
    companionName: String,
    userNickname: String,
    persona: CompanionPersona,
    mood: CompanionMood,
    isSpeaking: Boolean,
    isListening: Boolean,
    voiceRms: Float,
    lastSubtitle: String,
    tasksSummary: String,
    onQuickGreet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "aiko_hero_loop")

    // Idle breathing motion
    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "breath_phase",
    )

    // Talking / lip-sync oscillator
    val talkPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "talk_phase",
    )

    // Ambient halo orbit
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )

    // Natural periodic blink controller
    var blinkTarget by remember { mutableFloatStateOf(0f) }
    val blinkAmount by animateFloatAsState(
        targetValue = blinkTarget,
        animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing),
        label = "blink_amount",
    )
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(3200L, 5000L))
            blinkTarget = 1f
            delay(130L)
            blinkTarget = 0f
            if (Random.nextFloat() < 0.22f) {
                delay(180L)
                blinkTarget = 1f
                delay(110L)
                blinkTarget = 0f
            }
        }
    }

    val accentColor by animateColorAsState(
        targetValue = when (mood) {
            CompanionMood.SPEAKING -> MaterialTheme.colorScheme.secondary
            CompanionMood.LISTENING -> MaterialTheme.colorScheme.primary
            CompanionMood.THINKING -> Color(0xFFC084FC)
            CompanionMood.OFFLINE -> MaterialTheme.colorScheme.outline
            CompanionMood.IDLE -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(350),
        label = "mood_accent",
    )

    val liveEnergy by animateFloatAsState(
        targetValue = when {
            isSpeaking -> (0.55f + 0.45f * abs(sin(talkPhase))).coerceIn(0f, 1f)
            isListening -> voiceRms.coerceIn(0.18f, 1f)
            mood == CompanionMood.THINKING -> (0.28f + 0.22f * abs(sin(breathPhase * 2f))).coerceIn(0f, 1f)
            else -> 0.08f
        },
        animationSpec = tween(80),
        label = "live_energy",
    )

    val breathOffsetY = sin(breathPhase) * 3.5f
    val breathScale = 1f + sin(breathPhase) * 0.015f + (if (isSpeaking) liveEnergy * 0.012f else 0f)
    val portraitPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_aiko_portrait) else null

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = 0.45f),
                shape = RoundedCornerShape(26.dp),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(264.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF0E1630),
                        0.6f to Color(0xFF0B1020),
                        1f to MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                ),
        ) {
            // Subtle radial glow behind Aiko
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.27f, size.height * 0.48f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.26f + liveEnergy * 0.16f),
                            Color(0xFF7C3AED).copy(alpha = 0.09f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.height * 0.65f,
                    ),
                    radius = size.height * 0.65f,
                    center = center,
                )

                // Ambient floating sparkles on the right & around portrait
                val sparkleColor = accentColor.copy(alpha = 0.55f)
                for (i in 0..7) {
                    val angle = ((orbitAngle + i * 45f) * PI / 180.0).toFloat()
                    val radiusX = size.width * (0.19f + (i % 3) * 0.045f)
                    val radiusY = size.height * (0.31f + (i % 2) * 0.09f)
                    val px = center.x + cos(angle) * radiusX
                    val py = center.y + sin(angle) * radiusY
                    val r = 2.2f + (i % 3) * 1.1f + liveEnergy * 1.4f
                    drawCircle(color = sparkleColor, radius = r, center = Offset(px, py))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Animated 2D Anime Portrait Frame
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    // Mood Halo Ring
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ringCenter = Offset(size.width * 0.5f, size.height * 0.5f)
                        val baseR = size.width * 0.48f
                        drawCircle(
                            color = accentColor.copy(alpha = 0.22f + liveEnergy * 0.30f),
                            radius = baseR + liveEnergy * 7f,
                            center = ringCenter,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawArc(
                            color = accentColor,
                            startAngle = orbitAngle,
                            sweepAngle = 86f + liveEnergy * 60f,
                            useCenter = false,
                            topLeft = Offset(ringCenter.x - baseR - 4f, ringCenter.y - baseR - 4f),
                            size = Size((baseR + 4f) * 2f, (baseR + 4f) * 2f),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Breathing + Blinking + Talking Portrait
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = 1.dp,
                                color = accentColor.copy(alpha = 0.38f),
                                shape = RoundedCornerShape(22.dp),
                            )
                            .graphicsLayer {
                                translationY = breathOffsetY.dp.toPx()
                                scaleX = breathScale
                                scaleY = breathScale
                            },
                    ) {
                        AsyncImage(
                            model = R.drawable.img_aiko_portrait,
                            contentDescription = "$companionName animated anime companion portrait",
                            placeholder = portraitPainter,
                            error = portraitPainter,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Soft bottom vignette for natural portrait blending
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color(0xCC0B1020),
                                    ),
                                ),
                        )

                        // Blink eyelids & lip-sync talking overlay
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Subtle eyelid blink
                            if (blinkAmount > 0.04f) {
                                val lidColor = Color(0xFFEBD0C4).copy(alpha = (blinkAmount * 0.90f).coerceIn(0f, 0.92f))
                                val lashColor = Color(0xFF1F233A).copy(alpha = blinkAmount.coerceIn(0f, 1f))
                                val eyeW = size.width * 0.115f
                                val eyeH = size.height * 0.056f * blinkAmount
                                val eyeY = size.height * 0.376f
                                val leftX = size.width * 0.335f
                                val rightX = size.width * 0.555f

                                // Left lid
                                drawRoundRect(
                                    color = lidColor,
                                    topLeft = Offset(leftX, eyeY),
                                    size = Size(eyeW, eyeH),
                                    cornerRadius = CornerRadius(eyeW * 0.4f, eyeH * 0.6f),
                                )
                                // Right lid
                                drawRoundRect(
                                    color = lidColor,
                                    topLeft = Offset(rightX, eyeY),
                                    size = Size(eyeW, eyeH),
                                    cornerRadius = CornerRadius(eyeW * 0.4f, eyeH * 0.6f),
                                )
                                if (blinkAmount > 0.5f) {
                                    val lashY = eyeY + eyeH * 0.78f
                                    drawPath(
                                        path = Path().apply {
                                            moveTo(leftX, lashY)
                                            quadraticTo(leftX + eyeW * 0.5f, lashY + 3.dp.toPx(), leftX + eyeW, lashY)
                                        },
                                        color = lashColor,
                                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                                    )
                                    drawPath(
                                        path = Path().apply {
                                            moveTo(rightX, lashY)
                                            quadraticTo(rightX + eyeW * 0.5f, lashY + 3.dp.toPx(), rightX + eyeW, lashY)
                                        },
                                        color = lashColor,
                                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                                    )
                                }
                            }

                            // Talking lip/mouth reactivity when TTS is speaking
                            if (isSpeaking) {
                                val mouthOpen = (0.25f + 0.75f * abs(sin(talkPhase * 1.15f))) * liveEnergy
                                val mouthW = size.width * (0.068f + mouthOpen * 0.024f)
                                val mouthH = size.height * (0.012f + mouthOpen * 0.032f)
                                val cx = size.width * 0.50f
                                val cy = size.height * 0.494f
                                drawOval(
                                    color = Color(0xFFB55A6C).copy(alpha = 0.85f),
                                    topLeft = Offset(cx - mouthW / 2f, cy - mouthH / 2f),
                                    size = Size(mouthW, mouthH),
                                )
                                drawOval(
                                    color = Color(0xFFF399A8).copy(alpha = 0.65f),
                                    topLeft = Offset(cx - mouthW * 0.34f, cy - mouthH * 0.1f),
                                    size = Size(mouthW * 0.68f, mouthH * 0.55f),
                                )
                            }
                        }

                        // Compact reactive waveform inside portrait footer
                        AudioWaveBarStrip(
                            active = isSpeaking || isListening || mood == CompanionMood.THINKING,
                            energy = liveEnergy,
                            phase = if (isSpeaking) talkPhase else breathPhase * 2f,
                            color = accentColor,
                            barCount = 9,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                                .height(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Companion Persona & Status Column
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill(label = mood.label.uppercase(), color = accentColor)
                        }

                        Text(
                            text = companionName,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${persona.label} • For $userNickname",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = lastSubtitle.ifBlank {
                                "Namaste $userNickname! Main ready hoon — study, code ya voice command bolo."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tasksSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onQuickGreet,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f))
                                .testTag("aiko_quick_greet_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Hear $companionName greeting",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AudioWaveBarStrip(
    active: Boolean,
    energy: Float,
    phase: Float,
    color: Color,
    barCount: Int = 9,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val count = barCount.coerceAtLeast(3)
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val midY = size.height / 2f
        val maxHalf = size.height * 0.48f

        for (i in 0 until count) {
            val centerBias = 1f - abs(i - (count - 1) / 2f) / ((count / 2f).coerceAtLeast(1f))
            val wave = if (active) {
                (0.22f + 0.78f * abs(sin(phase + i * 0.72f))) * (0.45f + centerBias * 0.55f) * energy.coerceIn(0.25f, 1f)
            } else {
                0.16f + 0.08f * centerBias
            }
            val halfH = (maxHalf * wave).coerceAtLeast(2.dp.toPx())
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = color.copy(alpha = if (active) 0.88f else 0.38f),
                topLeft = Offset(x, midY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun AikoMiniAvatar(
    mood: CompanionMood,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier,
) {
    val accent = when (mood) {
        CompanionMood.SPEAKING -> MaterialTheme.colorScheme.secondary
        CompanionMood.LISTENING -> MaterialTheme.colorScheme.primary
        CompanionMood.THINKING -> Color(0xFFC084FC)
        CompanionMood.OFFLINE -> MaterialTheme.colorScheme.outline
        CompanionMood.IDLE -> MaterialTheme.colorScheme.primary
    }
    val portraitPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_aiko_portrait) else null

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.5.dp, accent.copy(alpha = 0.75f), CircleShape),
    ) {
        AsyncImage(
            model = R.drawable.img_aiko_portrait,
            contentDescription = "Aiko avatar",
            placeholder = portraitPainter,
            error = portraitPainter,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
