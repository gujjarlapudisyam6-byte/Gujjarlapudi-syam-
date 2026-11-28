package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ReactorState
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudBorderCyan
import com.example.ui.theme.HudDeepSpace
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.ReactorCyanBright
import com.example.ui.theme.ReactorDeepBlue
import com.example.ui.theme.ReactorElectricBlue
import com.example.ui.theme.ReactorPlasmaIce
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun Modifier.hudBackdrop(): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF071B2E),
                HudDeepSpace,
                HudObsidian,
            ),
            center = Offset(size.width * 0.5f, size.height * 0.24f),
            radius = size.maxDimension * 0.85f,
        )
    )
    val gridStep = 44.dp.toPx()
    val gridColor = ReactorCyan.copy(alpha = 0.045f)
    var x = 0f
    while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += gridStep
    }
    var y = 0f
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += gridStep
    }
}

fun Modifier.hudBracketBorder(
    borderColor: Color = HudBorderCyan,
    accentColor: Color = ReactorCyan,
    cornerLength: Dp = 12.dp,
): Modifier = this.drawBehind {
    val c = cornerLength.toPx()
    val stroke = 1.dp.toPx()
    val accentStroke = 2.dp.toPx()
    drawRoundRect(
        color = borderColor.copy(alpha = 0.55f),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
        style = Stroke(width = stroke),
    )
    // Top-left bracket
    drawLine(accentColor, Offset(0f, c), Offset(0f, 0f), accentStroke)
    drawLine(accentColor, Offset(0f, 0f), Offset(c, 0f), accentStroke)
    // Top-right bracket
    drawLine(accentColor, Offset(size.width - c, 0f), Offset(size.width, 0f), accentStroke)
    drawLine(accentColor, Offset(size.width, 0f), Offset(size.width, c), accentStroke)
    // Bottom-left bracket
    drawLine(accentColor, Offset(0f, size.height - c), Offset(0f, size.height), accentStroke)
    drawLine(accentColor, Offset(0f, size.height), Offset(c, size.height), accentStroke)
    // Bottom-right bracket
    drawLine(accentColor, Offset(size.width - c, size.height), Offset(size.width, size.height), accentStroke)
    drawLine(accentColor, Offset(size.width, size.height - c), Offset(size.width, size.height), accentStroke)
}

@Composable
fun ArcReactorCore(
    state: ReactorState,
    amplitude: Float,
    modifier: Modifier = Modifier,
    size: Dp = 192.dp,
    onClick: (() -> Unit)? = null,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "arc_reactor")
    val outerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    ReactorState.THINKING -> 2600
                    ReactorState.LISTENING -> 5200
                    ReactorState.SPEAKING -> 6400
                    ReactorState.IDLE -> 14000
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "outer_rot",
    )
    val innerRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    ReactorState.THINKING -> 1900
                    ReactorState.LISTENING -> 3800
                    ReactorState.SPEAKING -> 4600
                    ReactorState.IDLE -> 9500
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "inner_rot",
    )
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    ReactorState.SPEAKING -> 550
                    ReactorState.THINKING -> 700
                    ReactorState.LISTENING -> 850
                    ReactorState.IDLE -> 2200
                },
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )
    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "amp",
    )

    val primaryGlow = when (state) {
        ReactorState.THINKING -> HudAmber
        ReactorState.LISTENING -> ReactorCyanBright
        ReactorState.SPEAKING -> ReactorCyan
        ReactorState.IDLE -> ReactorCyan
    }
    val secondaryGlow = when (state) {
        ReactorState.THINKING -> ReactorCyan
        else -> ReactorElectricBlue
    }
    val interactionSource = remember { MutableInteractionSource() }
    val statusDesc = when (state) {
        ReactorState.IDLE -> "DHONI AI Arc Reactor online. Tap to speak."
        ReactorState.LISTENING -> "DHONI AI listening to your voice. Tap to stop."
        ReactorState.THINKING -> "DHONI AI processing request."
        ReactorState.SPEAKING -> "DHONI AI speaking. Tap to interrupt."
    }

    val clickableModifier = if (onClick != null) {
        Modifier
            .testTag("arc_reactor_button")
            .semantics { contentDescription = statusDesc }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, color = ReactorCyan),
                role = Role.Button,
                onClick = onClick,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(clickableModifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val energyBoost = 1f + smoothAmp * 0.22f

            // Ambient outer cyan halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = (0.34f * breathe).coerceAtMost(0.6f)),
                        secondaryGlow.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius * energyBoost.coerceAtMost(1.12f),
                ),
                radius = radius,
                center = center,
            )

            // Outer precision HUD tick ring
            rotate(degrees = outerRotation, pivot = center) {
                val tickOuter = radius * 0.94f
                val tickInner = radius * 0.87f
                for (i in 0 until 36) {
                    val angleRad = (i * 10.0) * PI / 180.0
                    val isMajor = i % 3 == 0
                    val startR = if (isMajor) tickInner - 4.dp.toPx() else tickInner
                    val start = Offset(
                        center.x + (startR * cos(angleRad)).toFloat(),
                        center.y + (startR * sin(angleRad)).toFloat(),
                    )
                    val end = Offset(
                        center.x + (tickOuter * cos(angleRad)).toFloat(),
                        center.y + (tickOuter * sin(angleRad)).toFloat(),
                    )
                    drawLine(
                        color = if (isMajor) primaryGlow.copy(alpha = 0.85f) else secondaryGlow.copy(alpha = 0.4f),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Segmented outer arc plates
                val arcRadius = radius * 0.78f
                val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                for (i in 0 until 4) {
                    drawArc(
                        color = primaryGlow.copy(alpha = 0.75f),
                        startAngle = i * 90f + 12f,
                        sweepAngle = 58f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            // Counter-rotating energy coils
            rotate(degrees = innerRotation, pivot = center) {
                val midRadius = radius * 0.62f
                val midTopLeft = Offset(center.x - midRadius, center.y - midRadius)
                val midSize = Size(midRadius * 2f, midRadius * 2f)
                for (i in 0 until 6) {
                    drawArc(
                        color = secondaryGlow.copy(alpha = 0.85f),
                        startAngle = i * 60f + 6f,
                        sweepAngle = 36f,
                        useCenter = false,
                        topLeft = midTopLeft,
                        size = midSize,
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Butt),
                    )
                }
                val fineRadius = radius * 0.50f
                drawCircle(
                    color = primaryGlow.copy(alpha = 0.5f),
                    radius = fineRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            // Luminous plasma halo ring framing the central DHONI AI emblem
            val coreRadius = radius * (0.44f * (0.97f + 0.04f * breathe) * (1f + smoothAmp * 0.08f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = 0.55f),
                        ReactorDeepBlue.copy(alpha = 0.35f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = coreRadius * 1.18f,
                ),
                radius = coreRadius * 1.18f,
                center = center,
            )
            drawCircle(
                color = ReactorPlasmaIce.copy(alpha = 0.85f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        val emblemSize = size * 0.44f
        Image(
            painter = painterResource(id = R.drawable.dhoni_ai_logo),
            contentDescription = "DHONI AI Emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(emblemSize)
                .clip(CircleShape)
                .border(1.5.dp, primaryGlow.copy(alpha = 0.85f), CircleShape),
        )
    }
}

@Composable
fun DhoniLogoEmblem(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = "DHONI AI Logo",
) {
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ReactorCyan.copy(alpha = 0.42f),
                            ReactorElectricBlue.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                    radius = this.size.minDimension * 0.62f,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.dhoni_ai_logo),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.5.dp, ReactorCyan.copy(alpha = 0.8f), CircleShape),
        )
    }
}

@Composable
fun VoiceWaveformHud(
    state: ReactorState,
    amplitude: Float,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waveform")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    ReactorState.LISTENING -> 900
                    ReactorState.SPEAKING -> 750
                    ReactorState.THINKING -> 1100
                    ReactorState.IDLE -> 3200
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    val smoothAmp by animateFloatAsState(
        targetValue = when (state) {
            ReactorState.LISTENING -> amplitude.coerceIn(0.25f, 1f)
            ReactorState.SPEAKING -> 0.72f
            ReactorState.THINKING -> 0.45f
            ReactorState.IDLE -> 0.14f
        },
        animationSpec = tween(durationMillis = 120),
        label = "wave_amp",
    )

    val barColor = when (state) {
        ReactorState.THINKING -> HudAmber
        ReactorState.LISTENING -> ReactorCyanBright
        else -> ReactorCyan
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .testTag("voice_waveform_hud"),
    ) {
        val barCount = 31
        val spacing = size.width / (barCount + 1)
        val centerY = size.height / 2f
        val maxHalfHeight = size.height * 0.44f

        // Center baseline telemetry laser
        drawLine(
            color = barColor.copy(alpha = 0.25f),
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 1.dp.toPx(),
        )

        for (i in 0 until barCount) {
            val x = spacing * (i + 1)
            val norm = (i.toFloat() / (barCount - 1)) * 2f - 1f
            val envelope = (1f - norm * norm * 0.72f).coerceIn(0.2f, 1f)
            val wave1 = sin(phase + i * 0.55f)
            val wave2 = cos(phase * 1.4f - i * 0.35f)
            val combined = ((wave1 * 0.6f + wave2 * 0.4f) * 0.5f + 0.5f)
            val barHalf = (maxHalfHeight * smoothAmp * envelope * (0.28f + 0.72f * combined))
                .coerceAtLeast(3.dp.toPx())

            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ReactorPlasmaIce.copy(alpha = 0.9f),
                        barColor,
                        ReactorElectricBlue.copy(alpha = 0.65f),
                    ),
                    startY = centerY - barHalf,
                    endY = centerY + barHalf,
                ),
                start = Offset(x, centerY - barHalf),
                end = Offset(x, centerY + barHalf),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
