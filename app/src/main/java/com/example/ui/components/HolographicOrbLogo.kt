package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SkyHighlight
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive real-time states for the central 3D Holographic AI Orb.
 */
enum class OrbVoiceState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

/**
 * Glossy, multi-layered 3D holographic AI orb centerpiece for Nexus AI.
 *
 * Features:
 * - Deep off-center radial glass sphere gradients with internal holographic aurora plasma
 * - Bright glowing electric-blue & cyan energy core with smooth breathing pulse
 * - Realistic glass specular highlights and bottom-right Fresnel caustic rim bounce
 * - Dual counter-rotating 3D tilted orbital rings (back-half occluded behind sphere,
 *   front-half glowing across the front) with smooth velocity ramping for Thinking state
 * - Voice-reactive Live Voice Mode states:
 *   - LISTENING: pulsing cyan/emerald energy waves reacting to live mic audioLevel
 *   - THINKING: fast-spinning high-energy 3D orbital rings & neural core pulse
 *   - SPEAKING: smooth organic audio-reactive voice ripple halo while AI talks back
 * - Interactive tap bounce + expanding holographic shockwave ripple, preserving the
 *   5-tap secret Admin Panel trigger cleanly without dropping rapid taps
 */
@Composable
fun HolographicOrbLogo(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    orbDiameter: Dp = 176.dp,
    voiceState: OrbVoiceState = OrbVoiceState.IDLE,
    audioLevel: Float = 0f
) {
    val coroutineScope = rememberCoroutineScope()
    val logoDescription = stringResource(R.string.app_name)

    // Smoothly expand orb slightly when Live Voice Mode is active
    val modeScale by animateFloatAsState(
        targetValue = when (voiceState) {
            OrbVoiceState.IDLE -> 1.0f
            OrbVoiceState.LISTENING -> 1.09f
            OrbVoiceState.THINKING -> 1.06f
            OrbVoiceState.SPEAKING -> 1.11f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "orb_mode_scale"
    )

    // Smooth audio level interpolation for fluid mic/voice ripples
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "orb_audio_level"
    )

    // Smooth orbital ring velocity multiplier (fast spin in THINKING!)
    val ringSpeedMultiplier by animateFloatAsState(
        targetValue = when (voiceState) {
            OrbVoiceState.IDLE -> 1.0f
            OrbVoiceState.LISTENING -> 1.55f
            OrbVoiceState.THINKING -> 5.0f
            OrbVoiceState.SPEAKING -> 2.1f
        },
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "orb_ring_speed"
    )

    // State-reactive primary & secondary accent colors
    val primaryAccent by animateColorAsState(
        targetValue = when (voiceState) {
            OrbVoiceState.LISTENING -> StatusEmerald
            OrbVoiceState.THINKING -> CyanBright
            OrbVoiceState.SPEAKING -> CyanBright
            OrbVoiceState.IDLE -> CyanBright
        },
        animationSpec = tween(durationMillis = 360),
        label = "orb_primary_accent"
    )

    val secondaryAccent by animateColorAsState(
        targetValue = when (voiceState) {
            OrbVoiceState.LISTENING -> ElectricCyan
            OrbVoiceState.THINKING -> ElectricBlueBright
            OrbVoiceState.SPEAKING -> ElectricBlue
            OrbVoiceState.IDLE -> ElectricBlue
        },
        animationSpec = tween(durationMillis = 360),
        label = "orb_secondary_accent"
    )

    val coreGlowTint by animateColorAsState(
        targetValue = when (voiceState) {
            OrbVoiceState.LISTENING -> Color(0xFF6EE7B7)
            OrbVoiceState.THINKING -> Color(0xFFB4F8FF)
            OrbVoiceState.SPEAKING -> Color(0xFF7DD3FC)
            OrbVoiceState.IDLE -> Color(0xFFB4F8FF)
        },
        animationSpec = tween(durationMillis = 360),
        label = "orb_core_tint"
    )

    // Continuous frame-clock angles so orbital rings accelerate/decelerate seamlessly without snapping
    var orbit1Deg by remember { mutableFloatStateOf(0f) }
    var orbit2Deg by remember { mutableFloatStateOf(180f) }
    var swirlDeg by remember { mutableFloatStateOf(0f) }
    var wavePhase by remember { mutableFloatStateOf(0f) }

    // Keep latest speed multiplier visible to the frame loop without restarting the coroutine
    var currentSpeed by remember { mutableFloatStateOf(1f) }
    currentSpeed = ringSpeedMultiplier

    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speed = currentSpeed
                    orbit1Deg = (orbit1Deg + dt * 48f * speed) % 360f
                    orbit2Deg = (orbit2Deg - dt * 32f * speed + 360f) % 360f
                    swirlDeg = (swirlDeg + dt * 24f * (0.6f + speed * 0.4f)) % 360f
                    wavePhase = (wavePhase + dt * 1.15f) % 1000f
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    // Continuous ambient levitation, breathing, and pulse
    val infiniteTransition = rememberInfiniteTransition(label = "holographic_orb")

    val floatFactor by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_float"
    )

    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    val corePulse by infiniteTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_core_pulse"
    )

    // Interactive tap feedback states (non-blocking for rapid 5-tap trigger)
    val tapBounce = remember { Animatable(1f) }
    val tapRipple = remember { Animatable(1f) }
    val tapFlash = remember { Animatable(0f) }

    val canvasWidth = orbDiameter * 1.72f
    val canvasHeight = orbDiameter * 1.66f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = canvasWidth, height = canvasHeight)
            .semantics { contentDescription = logoDescription }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = {
                    onTap()
                    coroutineScope.launch {
                        tapBounce.snapTo(0.92f)
                        tapBounce.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                    coroutineScope.launch {
                        tapRipple.snapTo(0f)
                        tapRipple.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                        )
                    }
                    coroutineScope.launch {
                        tapFlash.snapTo(1f)
                        tapFlash.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                        )
                    }
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = min(size.width, size.height)

            // Subtle real-time voice breath modulation during Listening & Speaking
            val speakingCadence = if (voiceState == OrbVoiceState.SPEAKING) {
                val w1 = sin(wavePhase * 7.2f)
                val w2 = sin(wavePhase * 11.7f + 1.1f) * 0.5f
                val w3 = cos(wavePhase * 4.3f) * 0.35f
                ((w1 + w2 + w3) * 0.5f + 0.5f).coerceIn(0f, 1f)
            } else {
                0f
            }

            val voiceRadiusBoost = when (voiceState) {
                OrbVoiceState.LISTENING -> smoothedAudio * 0.055f
                OrbVoiceState.SPEAKING -> speakingCadence * 0.052f
                OrbVoiceState.THINKING -> (corePulse - 1f) * 0.03f
                OrbVoiceState.IDLE -> 0f
            }

            val baseRadius = (minDim * 0.296f) * modeScale * breathScale * tapBounce.value * (1f + voiceRadiusBoost)
            val floatAmplitude = if (voiceState == OrbVoiceState.IDLE) 0.024f else 0.014f
            val floatOffsetPx = floatFactor * (minDim * floatAmplitude)
            val center = Offset(size.width * 0.5f, size.height * 0.48f + floatOffsetPx)

            val flash = tapFlash.value
            val rippleProgress = tapRipple.value

            // 1. Soft Ambient Ground Shadow underneath the levitating orb
            val shadowScale = 1f - (floatFactor * 0.07f)
            val shadowWidth = baseRadius * 1.65f * shadowScale
            val shadowHeight = baseRadius * 0.27f * shadowScale
            val shadowCenter = Offset(size.width * 0.5f, size.height * 0.48f + baseRadius * 1.32f)
            drawOval(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryAccent.copy(alpha = 0.25f + flash * 0.12f),
                        0.45f to Color(0xFF040916).copy(alpha = 0.58f),
                        1.0f to Color.Transparent
                    ),
                    center = shadowCenter,
                    radius = shadowWidth * 0.55f
                ),
                topLeft = Offset(shadowCenter.x - shadowWidth * 0.5f, shadowCenter.y - shadowHeight * 0.5f),
                size = Size(shadowWidth, shadowHeight)
            )

            // 2. Wide Ambient Holographic Halo Glow behind the orb
            val voiceHaloBoost = when (voiceState) {
                OrbVoiceState.LISTENING -> 0.18f + smoothedAudio * 0.28f
                OrbVoiceState.SPEAKING -> 0.16f + speakingCadence * 0.30f
                OrbVoiceState.THINKING -> 0.14f
                OrbVoiceState.IDLE -> 0f
            }
            val haloRadius = baseRadius * (1.62f + (corePulse - 1f) * 0.24f + flash * 0.15f + voiceHaloBoost)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryAccent.copy(alpha = (0.44f + flash * 0.2f + voiceHaloBoost * 0.3f).coerceAtMost(0.75f)),
                        0.38f to secondaryAccent.copy(alpha = 0.28f + flash * 0.14f),
                        0.72f to ElectricBlueDeep.copy(alpha = 0.10f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = center
            )

            // 2b. LISTENING: Pulsing Cyan/Green Expanding Energy Waves reacting to user voice
            if (voiceState == OrbVoiceState.LISTENING) {
                val waveCount = 3
                for (i in 0 until waveCount) {
                    val t = (wavePhase * 0.62f + i.toFloat() / waveCount) % 1f
                    val fade = (1f - t) * (1f - t)
                    val audioReach = 0.42f + smoothedAudio * 0.26f
                    val waveRadius = baseRadius * (1.02f + t * audioReach)
                    val waveColor = if (i % 2 == 0) StatusEmerald else CyanBright
                    drawCircle(
                        color = waveColor.copy(alpha = fade * (0.42f + smoothedAudio * 0.45f)),
                        radius = waveRadius,
                        center = center,
                        style = Stroke(width = (3.0.dp.toPx() * (1f - t * 0.55f) * (1f + smoothedAudio * 0.5f)))
                    )
                }
            }

            // 2c. SPEAKING: Smooth Audio-Reactive Voice Ripple Glow Rings
            if (voiceState == OrbVoiceState.SPEAKING) {
                val rippleCount = 3
                for (i in 0 until rippleCount) {
                    val t = (wavePhase * 0.85f + i.toFloat() / rippleCount) % 1f
                    val fade = (1f - t) * (1f - t)
                    val rippleRadius = baseRadius * (1.03f + t * (0.36f + speakingCadence * 0.26f))
                    val strokeColor = if (i % 2 == 0) CyanBright else SkyHighlight
                    drawCircle(
                        color = strokeColor.copy(alpha = fade * (0.34f + speakingCadence * 0.44f)),
                        radius = rippleRadius,
                        center = center,
                        style = Stroke(width = (3.2.dp.toPx() * (1f - t * 0.5f)))
                    )
                }
                // Soft inner voice glow aura hugging the sphere edge
                val speakingGlowR = baseRadius * (1.16f + speakingCadence * 0.16f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.68f to Color.Transparent,
                            0.88f to CyanBright.copy(alpha = 0.24f + speakingCadence * 0.26f),
                            1.0f to Color.Transparent
                        ),
                        center = center,
                        radius = speakingGlowR
                    ),
                    radius = speakingGlowR,
                    center = center
                )
            }

            // Orbital ring geometry definitions
            val ring1TiltDeg = -23f
            val ring1Rx = baseRadius * 1.36f
            val ring1Ry = baseRadius * 0.37f

            val ring2TiltDeg = 27f
            val ring2Rx = baseRadius * 1.23f
            val ring2Ry = baseRadius * 0.33f

            val thinkingBoost = if (voiceState == OrbVoiceState.THINKING) 0.28f else 0f

            // 3. BACK-HALF of Tilted 3D Orbital Rings (occluded behind the sphere)
            drawOrbitalRingHalf(
                center = center,
                rx = ring1Rx,
                ry = ring1Ry,
                tiltDeg = ring1TiltDeg,
                particleAngleDeg = orbit1Deg,
                isFrontHalf = false,
                primaryColor = primaryAccent,
                glowColor = secondaryAccent,
                flashBoost = flash + thinkingBoost
            )
            drawOrbitalRingHalf(
                center = center,
                rx = ring2Rx,
                ry = ring2Ry,
                tiltDeg = ring2TiltDeg,
                particleAngleDeg = orbit2Deg,
                isFrontHalf = false,
                primaryColor = if (voiceState == OrbVoiceState.LISTENING) CyanBright else SkyHighlight,
                glowColor = if (voiceState == OrbVoiceState.LISTENING) StatusEmerald else ElectricCyan,
                flashBoost = flash + thinkingBoost
            )

            // 4. MULTI-LAYERED GLOSSY 3D HOLOGRAPHIC SPHERE BODY
            val spherePath = Path().apply {
                addOval(
                    Rect(
                        left = center.x - baseRadius,
                        top = center.y - baseRadius,
                        right = center.x + baseRadius,
                        bottom = center.y + baseRadius
                    )
                )
            }

            clipPath(spherePath) {
                // 4a. Deep 3D Glass Sphere Base Shading (off-center light source top-left)
                val sphereLightCenter = Offset(
                    center.x - baseRadius * 0.28f,
                    center.y - baseRadius * 0.32f
                )
                val topLightColor = if (voiceState == OrbVoiceState.LISTENING) {
                    Color(0xFF5EEAD4)
                } else {
                    Color(0xFF67E8F9)
                }
                val midBodyColor = if (voiceState == OrbVoiceState.LISTENING) {
                    Color(0xFF0EA5E9)
                } else {
                    ElectricBlue
                }
                val deepBodyColor = if (voiceState == OrbVoiceState.LISTENING) {
                    Color(0xFF064E3B)
                } else {
                    Color(0xFF0E2C75)
                }

                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to topLightColor,
                            0.22f to midBodyColor,
                            0.52f to deepBodyColor,
                            0.80f to Color(0xFF081433),
                            1.00f to Color(0xFF030714)
                        ),
                        center = sphereLightCenter,
                        radius = baseRadius * 1.48f
                    ),
                    radius = baseRadius,
                    center = center
                )

                // 4b. Internal Rotating Holographic Energy Filaments / Aurora Swirl
                withTransform({
                    rotate(degrees = swirlDeg, pivot = center)
                }) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                primaryAccent.copy(alpha = 0.44f + flash * 0.2f),
                                ElectricBlueBright.copy(alpha = 0.26f),
                                Color.Transparent,
                                secondaryAccent.copy(alpha = 0.38f),
                                Color.Transparent
                            ),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(center.x - baseRadius * 0.72f, center.y - baseRadius * 0.72f),
                        size = Size(baseRadius * 1.44f, baseRadius * 1.44f),
                        style = Stroke(width = baseRadius * 0.16f, cap = StrokeCap.Round)
                    )
                }

                // Counter-rotating fine inner energy lattice
                withTransform({
                    rotate(degrees = -swirlDeg * 1.45f, pivot = center)
                }) {
                    drawOval(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                primaryAccent.copy(alpha = 0.48f),
                                Color.Transparent,
                                ElectricBlueBright.copy(alpha = 0.36f)
                            ),
                            start = Offset(center.x - baseRadius * 0.7f, center.y - baseRadius * 0.3f),
                            end = Offset(center.x + baseRadius * 0.7f, center.y + baseRadius * 0.3f)
                        ),
                        topLeft = Offset(center.x - baseRadius * 0.76f, center.y - baseRadius * 0.30f),
                        size = Size(baseRadius * 1.52f, baseRadius * 0.60f),
                        style = Stroke(width = baseRadius * 0.025f)
                    )
                }

                // 4c. Bright Glowing Energy Core (reacts to mic volume & speech cadence)
                val coreCenter = Offset(center.x, center.y - baseRadius * 0.02f)
                val coreVoiceBoost = when (voiceState) {
                    OrbVoiceState.LISTENING -> smoothedAudio * 0.22f
                    OrbVoiceState.SPEAKING -> speakingCadence * 0.24f
                    OrbVoiceState.THINKING -> 0.14f
                    OrbVoiceState.IDLE -> 0f
                }
                val coreOuterRadius = baseRadius * (0.64f * corePulse + flash * 0.14f + coreVoiceBoost)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color.White.copy(alpha = (0.94f + flash * 0.06f).coerceAtMost(1f)),
                            0.20f to coreGlowTint.copy(alpha = 0.90f),
                            0.45f to primaryAccent.copy(alpha = (0.58f + flash * 0.18f + coreVoiceBoost * 0.5f).coerceAtMost(0.95f)),
                            0.74f to secondaryAccent.copy(alpha = 0.24f),
                            1.00f to Color.Transparent
                        ),
                        center = coreCenter,
                        radius = coreOuterRadius
                    ),
                    radius = coreOuterRadius,
                    center = coreCenter,
                    blendMode = BlendMode.Screen
                )

                // Crisp luminous inner core halo ring
                val innerHaloRadius = baseRadius * (0.37f + (corePulse - 1f) * 0.08f + flash * 0.05f + coreVoiceBoost * 0.28f)
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.70f),
                            primaryAccent.copy(alpha = 0.36f),
                            ElectricBlueBright.copy(alpha = 0.58f),
                            Color.White.copy(alpha = 0.70f)
                        ),
                        center = coreCenter
                    ),
                    radius = innerHaloRadius,
                    center = coreCenter,
                    style = Stroke(width = baseRadius * 0.024f)
                )

                // 4d. Bottom-Right Fresnel Refracted Caustic Bounce Glow
                val causticCenter = Offset(
                    center.x + baseRadius * 0.36f,
                    center.y + baseRadius * 0.44f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to primaryAccent.copy(alpha = 0.56f + flash * 0.16f),
                            0.45f to secondaryAccent.copy(alpha = 0.24f),
                            1.00f to Color.Transparent
                        ),
                        center = causticCenter,
                        radius = baseRadius * 0.66f
                    ),
                    radius = baseRadius * 0.66f,
                    center = causticCenter,
                    blendMode = BlendMode.Screen
                )

                // 4e. Deep Inner Vignette along shaded limb for thick-glass depth
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.62f to Color.Transparent,
                            0.88f to Color(0xFF040B1D).copy(alpha = 0.44f),
                            1.00f to Color(0xFF020612).copy(alpha = 0.72f)
                        ),
                        center = center,
                        radius = baseRadius
                    ),
                    radius = baseRadius,
                    center = center
                )

                // 4f. Realistic Glossy Glass Specular Highlights (Top-Left Curved Crescent)
                withTransform({
                    rotate(degrees = -34f, pivot = Offset(center.x - baseRadius * 0.30f, center.y - baseRadius * 0.40f))
                }) {
                    val specWidth = baseRadius * 0.86f
                    val specHeight = baseRadius * 0.40f
                    val specTopLeft = Offset(
                        center.x - baseRadius * 0.30f - specWidth * 0.5f,
                        center.y - baseRadius * 0.44f - specHeight * 0.5f
                    )
                    drawOval(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.78f + flash * 0.16f).coerceAtMost(0.95f)),
                                Color(0xFFD8FAFF).copy(alpha = 0.30f),
                                Color.Transparent
                            ),
                            start = Offset(specTopLeft.x + specWidth * 0.5f, specTopLeft.y),
                            end = Offset(specTopLeft.x + specWidth * 0.5f, specTopLeft.y + specHeight)
                        ),
                        topLeft = specTopLeft,
                        size = Size(specWidth, specHeight)
                    )
                }

                // Crisp secondary pinpoint specular reflection
                withTransform({
                    rotate(degrees = -32f, pivot = Offset(center.x - baseRadius * 0.46f, center.y - baseRadius * 0.47f))
                }) {
                    drawOval(
                        color = Color.White.copy(alpha = 0.86f),
                        topLeft = Offset(center.x - baseRadius * 0.54f, center.y - baseRadius * 0.52f),
                        size = Size(baseRadius * 0.18f, baseRadius * 0.085f)
                    )
                }
            }

            // 5. Crisp Luminous Glass Rim Stroke (Fresnel Edge)
            drawCircle(
                brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to secondaryAccent.copy(alpha = 0.68f),
                        0.18f to primaryAccent.copy(alpha = 0.90f),
                        0.38f to ElectricBlueDeep.copy(alpha = 0.32f),
                        0.60f to Color.White.copy(alpha = 0.84f),
                        0.76f to SkyHighlight.copy(alpha = 0.62f),
                        1.00f to secondaryAccent.copy(alpha = 0.68f)
                    ),
                    center = center
                ),
                radius = baseRadius - 0.8.dp.toPx(),
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )

            // 6. FRONT-HALF of Tilted 3D Orbital Rings (sweeping across the front of the sphere)
            drawOrbitalRingHalf(
                center = center,
                rx = ring2Rx,
                ry = ring2Ry,
                tiltDeg = ring2TiltDeg,
                particleAngleDeg = orbit2Deg,
                isFrontHalf = true,
                primaryColor = if (voiceState == OrbVoiceState.LISTENING) CyanBright else SkyHighlight,
                glowColor = if (voiceState == OrbVoiceState.LISTENING) StatusEmerald else ElectricCyan,
                flashBoost = flash + thinkingBoost
            )
            drawOrbitalRingHalf(
                center = center,
                rx = ring1Rx,
                ry = ring1Ry,
                tiltDeg = ring1TiltDeg,
                particleAngleDeg = orbit1Deg,
                isFrontHalf = true,
                primaryColor = primaryAccent,
                glowColor = secondaryAccent,
                flashBoost = flash + thinkingBoost
            )

            // 7. Interactive Tap Pulse Shockwave Rings
            if (rippleProgress < 0.99f) {
                val fade = (1f - rippleProgress) * (1f - rippleProgress)
                val primaryWaveRadius = baseRadius * (0.98f + rippleProgress * 0.52f)
                drawCircle(
                    color = primaryAccent.copy(alpha = fade * 0.72f),
                    radius = primaryWaveRadius,
                    center = center,
                    style = Stroke(width = (3.4.dp.toPx() * (1f - rippleProgress * 0.65f)).coerceAtLeast(0.8f))
                )
                val secondaryWaveRadius = baseRadius * (0.84f + rippleProgress * 0.40f)
                drawCircle(
                    color = ElectricBlueBright.copy(alpha = fade * 0.46f),
                    radius = secondaryWaveRadius,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
    }
}

/**
 * Draws either the occluded back-half (180°..360°) or luminous front-half (0°..180°)
 * of a tilted 3D elliptical orbital ring along with its orbiting starlight energy nodes.
 */
private fun DrawScope.drawOrbitalRingHalf(
    center: Offset,
    rx: Float,
    ry: Float,
    tiltDeg: Float,
    particleAngleDeg: Float,
    isFrontHalf: Boolean,
    primaryColor: Color,
    glowColor: Color,
    flashBoost: Float
) {
    val startAngle = if (isFrontHalf) 0f else 180f
    val sweepAngle = 180f
    val topLeft = Offset(center.x - rx, center.y - ry)
    val arcSize = Size(rx * 2f, ry * 2f)

    val glowAlpha = (if (isFrontHalf) 0.42f + flashBoost * 0.22f else 0.16f + flashBoost * 0.08f).coerceAtMost(0.9f)
    val coreAlpha = if (isFrontHalf) 0.94f else 0.36f
    val glowStroke = if (isFrontHalf) 7.5.dp.toPx() else 4.5.dp.toPx()
    val coreStroke = if (isFrontHalf) 2.1.dp.toPx() else 1.2.dp.toPx()

    withTransform({
        rotate(degrees = tiltDeg, pivot = center)
    }) {
        // Wide soft neon glow stroke
        drawArc(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    glowColor.copy(alpha = glowAlpha * 0.35f),
                    primaryColor.copy(alpha = glowAlpha),
                    Color.White.copy(alpha = if (isFrontHalf) glowAlpha * 0.72f else glowAlpha * 0.25f),
                    primaryColor.copy(alpha = glowAlpha),
                    glowColor.copy(alpha = glowAlpha * 0.35f)
                ),
                startX = center.x - rx,
                endX = center.x + rx
            ),
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = glowStroke, cap = StrokeCap.Round)
        )

        // Crisp luminous core filament
        drawArc(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    primaryColor.copy(alpha = coreAlpha * 0.4f),
                    Color.White.copy(alpha = coreAlpha),
                    primaryColor.copy(alpha = coreAlpha),
                    primaryColor.copy(alpha = coreAlpha * 0.4f)
                ),
                startX = center.x - rx,
                endX = center.x + rx
            ),
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = coreStroke, cap = StrokeCap.Round)
        )

        // Orbiting glowing energy nodes (2 opposing particles per ring)
        val angles = listOf(particleAngleDeg, (particleAngleDeg + 180f) % 360f)
        angles.forEachIndexed { idx, deg ->
            val rad = deg * (PI / 180.0)
            val sinVal = sin(rad).toFloat()
            val nodeOnFront = sinVal >= 0f
            if (nodeOnFront == isFrontHalf) {
                val px = center.x + cos(rad).toFloat() * rx
                val py = center.y + sinVal * ry
                val nodeCenter = Offset(px, py)
                val baseNodeSize = if (idx == 0) 4.4.dp.toPx() else 2.8.dp.toPx()
                val depthScale = if (isFrontHalf) 1.0f + sinVal * 0.25f else 0.72f
                val nodeRadius = baseNodeSize * depthScale
                val nodeAlpha = if (isFrontHalf) 0.96f else 0.42f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = nodeAlpha),
                            primaryColor.copy(alpha = nodeAlpha * 0.75f),
                            Color.Transparent
                        ),
                        center = nodeCenter,
                        radius = nodeRadius * 3.0f
                    ),
                    radius = nodeRadius * 3.0f,
                    center = nodeCenter
                )
                drawCircle(
                    color = Color.White.copy(alpha = nodeAlpha),
                    radius = nodeRadius * 0.7f,
                    center = nodeCenter
                )
            }
        }
    }
}
