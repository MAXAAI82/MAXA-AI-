package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SkyHighlight
import com.example.ui.theme.StatusRose
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

/**
 * Tactile 3D glossy circular button with beveled specular highlight,
 * layered depth gradient, ambient glow shadow, and spring press-down physics.
 */
@Composable
fun Tactile3DOrbButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    topColor: Color = Color(0xFF1F2E4A),
    bottomColor: Color = Color(0xFF111A2E),
    bevelHighlightColor: Color = Color.White.copy(alpha = 0.42f),
    rimBottomColor: Color = Color(0xFF0A1120),
    glowColor: Color = ElectricBlue,
    glowElevation: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "tactile_3d_scale"
    )
    val pressOffsetY by animateDpAsState(
        targetValue = if (isPressed && enabled) 1.5.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tactile_3d_offset"
    )
    val animatedShadow by animateDpAsState(
        targetValue = when {
            !enabled -> 1.dp
            isPressed -> (glowElevation * 0.35f).coerceAtLeast(1.dp)
            else -> glowElevation
        },
        label = "tactile_3d_shadow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size.coerceAtLeast(44.dp))
            .offset(y = pressOffsetY)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = if (enabled) 1f else 0.55f
            }
            .shadow(
                elevation = animatedShadow,
                shape = CircleShape,
                ambientColor = glowColor.copy(alpha = 0.7f),
                spotColor = glowColor.copy(alpha = 0.85f)
            )
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(topColor, bottomColor)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        bevelHighlightColor,
                        bevelHighlightColor.copy(alpha = 0.16f),
                        rimBottomColor
                    )
                ),
                shape = CircleShape
            )
            .drawWithContent {
                drawContent()
                val sheenWidth = this.size.width * 0.66f
                val sheenHeight = this.size.height * 0.34f
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isPressed) 0.12f else 0.24f),
                            Color.Transparent
                        ),
                        startY = 1.dp.toPx(),
                        endY = sheenHeight + 2.dp.toPx()
                    ),
                    topLeft = Offset((this.size.width - sheenWidth) * 0.5f, 1.5.dp.toPx()),
                    size = Size(sheenWidth, sheenHeight)
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        content = content
    )
}

/**
 * Reusable 3D Glassmorphic Container surface with layered gradient depth,
 * top-edge frosted glass specular highlight, soft inner bottom shadow, and elevated drop shadow.
 */
@Composable
fun Glass3DSurface(
    shape: Shape,
    cornerRadius: Dp,
    backgroundBrush: Brush,
    borderBrush: Brush,
    shadowElevation: Dp,
    shadowColor: Color,
    modifier: Modifier = Modifier,
    topSheenAlpha: Float = 0.14f,
    innerShadowAlpha: Float = 0.36f,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = shadowColor.copy(alpha = 0.65f),
                spotColor = shadowColor.copy(alpha = 0.85f)
            )
            .clip(shape)
            .background(backgroundBrush)
            .border(
                width = borderWidth,
                brush = borderBrush,
                shape = shape
            )
            .drawWithContent {
                drawContent()
                val radiusPx = cornerRadius.toPx()
                // Soft top-edge glass specular sheen
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = topSheenAlpha),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = (size.height * 0.28f).coerceAtMost(26.dp.toPx())
                    ),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
                // Soft inner bottom depth shadow for realistic thick glass feel
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = innerShadowAlpha)
                        ),
                        startY = (size.height - 16.dp.toPx()).coerceAtLeast(0f),
                        endY = size.height
                    ),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            },
        content = content
    )
}

/**
 * Visual presets for [Tactile3DPillButton] ensuring consistent 3D glassmorphic controls across the app.
 */
enum class Glass3DButtonStyle {
    PrimaryCyan,
    AccentAqua,
    PearlGlass,
    ObsidianGlass,
    RoseDanger
}

/**
 * Tactile 3D glossy pill / capsule button with layered gradient dome, beveled top specular highlight,
 * inner depth shadow, ambient glow drop shadow, and spring press-down physics.
 */
@Composable
fun Tactile3DPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: Glass3DButtonStyle = Glass3DButtonStyle.PrimaryCyan,
    cornerRadius: Dp = 26.dp,
    minHeight: Dp = 48.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "pill_3d_scale"
    )
    val pressOffsetY by animateDpAsState(
        targetValue = if (isPressed && enabled) 2.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "pill_3d_offset"
    )

    val (bgColors, borderColors, glowColor, baseElevation, sheenAlpha, innerShadowAlpha) = when (style) {
        Glass3DButtonStyle.PrimaryCyan -> ButtonStyleTokens(
            bgColors = listOf(Color(0xFF4F9CFF), ElectricBlue, Color(0xFF0A85B5)),
            borderColors = listOf(
                Color.White.copy(alpha = 0.68f),
                CyanBright.copy(alpha = 0.42f),
                Color(0xFF073654)
            ),
            glowColor = CyanBright,
            elevation = 12.dp,
            sheenAlpha = 0.22f,
            innerShadowAlpha = 0.24f
        )

        Glass3DButtonStyle.AccentAqua -> ButtonStyleTokens(
            bgColors = listOf(CyanBright, ElectricCyan, Color(0xFF0E7490)),
            borderColors = listOf(
                Color.White.copy(alpha = 0.72f),
                SkyHighlight.copy(alpha = 0.45f),
                Color(0xFF083344)
            ),
            glowColor = ElectricCyan,
            elevation = 12.dp,
            sheenAlpha = 0.24f,
            innerShadowAlpha = 0.22f
        )

        Glass3DButtonStyle.PearlGlass -> ButtonStyleTokens(
            bgColors = listOf(Color(0xFFFFFFFF), Color(0xFFF1F7FF), Color(0xFFDCEAFF)),
            borderColors = listOf(
                Color.White,
                CyanBright.copy(alpha = 0.55f),
                Color(0xFF93C5FD).copy(alpha = 0.65f)
            ),
            glowColor = CyanBright,
            elevation = 14.dp,
            sheenAlpha = 0.35f,
            innerShadowAlpha = 0.12f
        )

        Glass3DButtonStyle.ObsidianGlass -> ButtonStyleTokens(
            bgColors = listOf(Color(0xFF1A2742), ObsidianSurfaceElevated, Color(0xFF0D1424)),
            borderColors = listOf(
                CyanBright.copy(alpha = 0.58f),
                ElectricBlue.copy(alpha = 0.28f),
                Color(0xFF070C18)
            ),
            glowColor = ElectricBlue,
            elevation = 10.dp,
            sheenAlpha = 0.14f,
            innerShadowAlpha = 0.38f
        )

        Glass3DButtonStyle.RoseDanger -> ButtonStyleTokens(
            bgColors = listOf(Color(0xFF5B1826), Color(0xFF3E101B), Color(0xFF280A12)),
            borderColors = listOf(
                StatusRose.copy(alpha = 0.80f),
                StatusRose.copy(alpha = 0.35f),
                Color(0xFF1F070E)
            ),
            glowColor = StatusRose,
            elevation = 10.dp,
            sheenAlpha = 0.16f,
            innerShadowAlpha = 0.36f
        )
    }

    val animatedElevation by animateDpAsState(
        targetValue = when {
            !enabled -> 2.dp
            isPressed -> (baseElevation * 0.35f).coerceAtLeast(2.dp)
            else -> baseElevation
        },
        label = "pill_3d_shadow"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .offset(y = pressOffsetY)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = if (enabled) 1f else 0.48f
            }
            .shadow(
                elevation = animatedElevation,
                shape = shape,
                ambientColor = glowColor.copy(alpha = 0.68f),
                spotColor = glowColor.copy(alpha = 0.85f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(bgColors))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(borderColors),
                shape = shape
            )
            .drawWithContent {
                drawContent()
                val rPx = cornerRadius.toPx()
                // Glossy top specular sheen strip
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isPressed) sheenAlpha * 0.55f else sheenAlpha),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.46f
                    ),
                    cornerRadius = CornerRadius(rPx, rPx)
                )
                // Inner bottom bevel shadow
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = innerShadowAlpha)
                        ),
                        startY = size.height * 0.65f,
                        endY = size.height
                    ),
                    cornerRadius = CornerRadius(rPx, rPx)
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

private data class ButtonStyleTokens(
    val bgColors: List<Color>,
    val borderColors: List<Color>,
    val glowColor: Color,
    val elevation: Dp,
    val sheenAlpha: Float,
    val innerShadowAlpha: Float
)

/**
 * Standard 3D Obsidian Frosted Glass Card with cyan/blue or semantic accent specular rim.
 */
@Composable
fun Glass3DCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    accentColor: Color = CyanBright,
    elevated: Boolean = false,
    shadowElevation: Dp = if (elevated) 14.dp else 10.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = if (elevated) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1A253B).copy(alpha = 0.96f),
                ObsidianSurface.copy(alpha = 0.96f),
                Color(0xFF0C1220)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF151F33).copy(alpha = 0.95f),
                ObsidianSurface.copy(alpha = 0.96f),
                Color(0xFF0B111E)
            )
        )
    }

    Glass3DSurface(
        shape = shape,
        cornerRadius = cornerRadius,
        backgroundBrush = bgBrush,
        borderBrush = Brush.verticalGradient(
            colors = listOf(
                accentColor.copy(alpha = if (elevated) 0.56f else 0.36f),
                ElectricBlue.copy(alpha = 0.18f),
                Color(0xFF080D18)
            )
        ),
        shadowElevation = shadowElevation,
        shadowColor = if (elevated) accentColor else Color(0xFF040915),
        topSheenAlpha = if (elevated) 0.14f else 0.10f,
        innerShadowAlpha = 0.36f,
        borderWidth = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * 3D Recessed Glass Input Field with deep inset shadow and active neon cyan rim glow on focus.
 */
@Composable
fun Glass3DRecessedInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    readOnly: Boolean = false,
    isError: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingContent: (@Composable () -> Unit)? = null,
    forceHighlight: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val isActive = isFocused || forceHighlight

    val rimGlowAlpha by animateFloatAsState(
        targetValue = when {
            isError -> 0.85f
            isActive -> 0.88f
            else -> 0.24f
        },
        animationSpec = tween(200),
        label = "recessed_rim_alpha"
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isActive || isError) 0.22f else 0f,
        animationSpec = tween(220),
        label = "recessed_halo_alpha"
    )
    val activeAccent by animateColorAsState(
        targetValue = when {
            isError -> StatusRose
            isActive -> CyanBright
            else -> SkyHighlight
        },
        animationSpec = tween(200),
        label = "recessed_accent"
    )

    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    isError -> StatusRose
                    isActive -> CyanBright
                    else -> TextMuted
                },
                modifier = Modifier.padding(start = 2.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (haloAlpha > 0.01f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    activeAccent.copy(alpha = haloAlpha),
                                    ElectricBlue.copy(alpha = haloAlpha),
                                    activeAccent.copy(alpha = haloAlpha)
                                )
                            ),
                            topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                            size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                        )
                    }
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF060A13),
                            Color(0xFF0A111F),
                            Color(0xFF0E1627)
                        )
                    )
                )
                .border(
                    width = if (isActive || isError) 1.3.dp else 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            activeAccent.copy(alpha = rimGlowAlpha),
                            ElectricBlue.copy(alpha = rimGlowAlpha * 0.55f),
                            Color(0xFF1F2F4D).copy(alpha = 0.65f)
                        )
                    ),
                    shape = shape
                )
                .drawWithContent {
                    drawContent()
                    // Inner top recessed depth shadow
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.52f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = 12.dp.toPx()
                        ),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .padding(start = 14.dp, end = if (trailingContent != null) 6.dp else 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp)
                ) {
                    if (value.isEmpty() && !placeholder.isNullOrBlank()) {
                        Text(
                            text = placeholder,
                            style = textStyle.copy(color = TextMuted)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        readOnly = readOnly,
                        singleLine = singleLine,
                        minLines = minLines,
                        maxLines = maxLines,
                        textStyle = textStyle,
                        cursorBrush = SolidColor(CyanBright),
                        visualTransformation = visualTransformation,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isFocused = it.isFocused }
                    )
                }
                if (trailingContent != null) {
                    Spacer(Modifier.width(6.dp))
                    trailingContent()
                }
            }
        }
    }
}

/**
 * Custom 3D Glassmorphic Toggle Switch with recessed glass track and glowing 3D spherical knob.
 */
@Composable
fun Glass3DToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val knobOffsetX by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "switch_3d_knob_x"
    )
    val trackGlowAlpha by animateFloatAsState(
        targetValue = if (checked) 0.65f else 0.14f,
        animationSpec = tween(220),
        label = "switch_3d_glow"
    )
    val trackTop by animateColorAsState(
        targetValue = if (checked) Color(0xFF154E7A) else Color(0xFF0A101D),
        animationSpec = tween(220),
        label = "switch_track_top"
    )
    val trackBottom by animateColorAsState(
        targetValue = if (checked) Color(0xFF1D4ED8) else Color(0xFF111A2D),
        animationSpec = tween(220),
        label = "switch_track_bottom"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 54.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .height(28.dp)
                .shadow(
                    elevation = if (checked) 8.dp else 2.dp,
                    shape = CircleShape,
                    ambientColor = if (checked) CyanBright else Color.Black,
                    spotColor = if (checked) CyanBright else Color.Black
                )
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(trackTop, trackBottom)))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            if (checked) CyanBright.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                            if (checked) ElectricBlue.copy(alpha = 0.45f) else Color(0xFF060A12)
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            // 3D Glossy Glowing Knob
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = knobOffsetX)
                    .size(22.dp)
                    .shadow(
                        elevation = if (checked) 6.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = if (checked) CyanBright.copy(alpha = trackGlowAlpha) else Color.Black,
                        spotColor = if (checked) CyanBright.copy(alpha = trackGlowAlpha) else Color.Black
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (checked) {
                                listOf(Color.White, Color(0xFFD8F7FF), CyanBright)
                            } else {
                                listOf(Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF1E293B))
                            },
                            center = Offset(14f, 10f),
                            radius = 36f
                        )
                    )
                    .border(
                        width = 0.8.dp,
                        color = Color.White.copy(alpha = if (checked) 0.9f else 0.32f),
                        shape = CircleShape
                    )
            )
        }
    }
}

/**
 * Floating 3D Glassmorphic Modal Dialog matching the Nexus AI futuristic glass design language.
 */
@Composable
fun Glass3DDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = CyanBright,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Glass3DSurface(
                shape = RoundedCornerShape(24.dp),
                cornerRadius = 24.dp,
                backgroundBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF19243B).copy(alpha = 0.97f),
                        ObsidianSurface.copy(alpha = 0.98f),
                        Color(0xFF0A101D)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.68f),
                        ElectricBlue.copy(alpha = 0.28f),
                        Color(0xFF070C17)
                    )
                ),
                shadowElevation = 22.dp,
                shadowColor = accentColor,
                topSheenAlpha = 0.16f,
                innerShadowAlpha = 0.42f,
                borderWidth = 1.15.dp,
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * Floating 3D Glassmorphic Snackbar pill.
 */
@Composable
fun Glass3DSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier
) {
    Glass3DSurface(
        shape = RoundedCornerShape(18.dp),
        cornerRadius = 18.dp,
        backgroundBrush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF18243A).copy(alpha = 0.96f),
                ObsidianSurface.copy(alpha = 0.96f),
                Color(0xFF131D30).copy(alpha = 0.96f)
            )
        ),
        borderBrush = Brush.verticalGradient(
            colors = listOf(
                CyanBright.copy(alpha = 0.6f),
                ElectricBlue.copy(alpha = 0.25f),
                Color(0xFF080D18)
            )
        ),
        shadowElevation = 14.dp,
        shadowColor = ElectricBlue,
        topSheenAlpha = 0.14f,
        innerShadowAlpha = 0.34f,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(CyanBright)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = snackbarData.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Preset color sets for primary Send / Stop / Secondary glass orb buttons.
 */
object Glass3DPresets {
    val sendTop = ElectricBlueBright
    val sendBottom = Color(0xFF0891B2)
    val sendGlow = CyanBright

    val sendDisabledTop = ObsidianSurfaceElevated
    val sendDisabledBottom = Color(0xFF0E1627)

    val stopTop = Color(0xFFF87171)
    val stopBottom = Color(0xFFDC2626)
    val stopGlow = StatusRose

    val actionTop = Color(0xFF1C2942)
    val actionBottom = Color(0xFF10192B)
    val actionActiveTop = Color(0xFF183654)
    val actionActiveBottom = Color(0xFF0F233A)
    val actionGlow = ElectricBlue
    val actionCyanGlow = ElectricCyan
}
