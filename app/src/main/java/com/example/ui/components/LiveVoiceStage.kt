package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voice.VoiceInputLanguage

/**
 * Full-screen interactive Live Voice AI Stage (Gemini Live / ChatGPT Voice style).
 *
 * Connected directly to [com.example.agent.VoiceAgentService] so switching to YouTube,
 * WhatsApp, or the Home screen seamlessly activates the draggable 3D floating mini-orb
 * and keeps MAXA AI listening, talking, and executing commands in the background.
 */
@Composable
fun LiveVoiceStage(
    voiceState: OrbVoiceState,
    audioLevel: Float,
    userTranscript: String,
    aiSubtitle: String,
    selectedLanguage: VoiceInputLanguage,
    hasOverlayPermission: Boolean,
    isBackgroundServiceActive: Boolean,
    onSelectLanguage: (VoiceInputLanguage) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOrbTapped: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) {
        onEndCall()
    }

    val stateAccent by animateColorAsState(
        targetValue = when (voiceState) {
            OrbVoiceState.LISTENING -> StatusEmerald
            OrbVoiceState.THINKING -> ElectricBlue
            OrbVoiceState.SPEAKING -> CyanBright
            OrbVoiceState.IDLE -> CyanBright
        },
        animationSpec = tween(durationMillis = 320),
        label = "live_voice_state_accent"
    )

    val stateLabel = when (voiceState) {
        OrbVoiceState.LISTENING -> stringResource(R.string.live_voice_state_listening)
        OrbVoiceState.THINKING -> stringResource(R.string.live_voice_state_thinking)
        OrbVoiceState.SPEAKING -> stringResource(R.string.live_voice_state_speaking)
        OrbVoiceState.IDLE -> stringResource(R.string.live_voice_state_listening)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("live_voice_stage")
    ) {
        val viewportHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Controls: Language selector pills + Background Floating 3D Orb Status/Enable Pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VoiceInputLanguage.entries.forEach { lang ->
                        val isSelected = lang == selectedLanguage
                        Tactile3DPillButton(
                            onClick = { onSelectLanguage(lang) },
                            style = if (isSelected) Glass3DButtonStyle.PrimaryCyan else Glass3DButtonStyle.ObsidianGlass,
                            cornerRadius = 20.dp,
                            minHeight = 36.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("live_voice_lang_${lang.name.lowercase()}")
                        ) {
                            Text(
                                text = lang.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) Color.White else TextSecondary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                if (hasOverlayPermission && isBackgroundServiceActive) {
                    Glass3DSurface(
                        shape = RoundedCornerShape(18.dp),
                        cornerRadius = 18.dp,
                        backgroundBrush = Brush.verticalGradient(
                            listOf(Color(0xFF0E2924), Color(0xFF0A1B19))
                        ),
                        borderBrush = Brush.verticalGradient(
                            listOf(StatusEmerald.copy(alpha = 0.65f), StatusEmerald.copy(alpha = 0.22f))
                        ),
                        shadowElevation = 6.dp,
                        shadowColor = StatusEmerald,
                        modifier = Modifier.testTag("live_voice_bg_orb_ready_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = StatusEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Floating 3D Orb Ready • Switch apps anytime",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusEmerald,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else if (!hasOverlayPermission) {
                    Tactile3DPillButton(
                        onClick = onRequestOverlayPermission,
                        style = Glass3DButtonStyle.ObsidianGlass,
                        cornerRadius = 18.dp,
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("live_voice_enable_floating_orb_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = CyanBright,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Enable Floating 3D Orb Over Apps",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Centerpiece: Expanded Voice-Reactive 3D Holographic Orb + 3D State Pill + Captions
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                HolographicOrbLogo(
                    onTap = onOrbTapped,
                    orbDiameter = 192.dp,
                    voiceState = voiceState,
                    audioLevel = audioLevel,
                    modifier = Modifier.testTag("live_voice_orb")
                )

                Spacer(Modifier.height(14.dp))

                // 3D Floating Live Voice State Status Pill
                Glass3DSurface(
                    shape = RoundedCornerShape(24.dp),
                    cornerRadius = 24.dp,
                    backgroundBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A263D).copy(alpha = 0.92f),
                            ObsidianSurface.copy(alpha = 0.94f),
                            Color(0xFF0B111E)
                        )
                    ),
                    borderBrush = Brush.verticalGradient(
                        colors = listOf(
                            stateAccent.copy(alpha = 0.78f),
                            stateAccent.copy(alpha = 0.28f),
                            Color(0xFF070C17)
                        )
                    ),
                    shadowElevation = 12.dp,
                    shadowColor = stateAccent,
                    topSheenAlpha = 0.16f,
                    innerShadowAlpha = 0.34f,
                    modifier = Modifier.testTag("live_voice_state_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = when (voiceState) {
                                OrbVoiceState.LISTENING -> Icons.Rounded.Mic
                                OrbVoiceState.THINKING -> Icons.Rounded.AutoAwesome
                                OrbVoiceState.SPEAKING -> Icons.Rounded.GraphicEq
                                OrbVoiceState.IDLE -> Icons.Rounded.Mic
                            },
                            contentDescription = null,
                            tint = stateAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Smooth live conversational caption (user words or AI spoken reply)
                val captionText = when (voiceState) {
                    OrbVoiceState.SPEAKING -> aiSubtitle.ifBlank { userTranscript }
                    OrbVoiceState.THINKING -> userTranscript.ifBlank { aiSubtitle }
                    else -> userTranscript
                }

                AnimatedContent(
                    targetState = captionText,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                    label = "live_voice_caption"
                ) { caption ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 440.dp)
                            .heightIn(min = 52.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (caption.isNotBlank()) {
                            Text(
                                text = caption,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (voiceState == OrbVoiceState.SPEAKING) TextPrimary else TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        } else if (voiceState == OrbVoiceState.SPEAKING) {
                            Text(
                                text = stringResource(R.string.live_voice_tap_to_interrupt),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                text = "Speak naturally in Hindi, Hinglish, or English",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Bottom Tactile 3D "End Call / Exit Voice" Pill Button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                if (voiceState == OrbVoiceState.SPEAKING) {
                    Text(
                        text = stringResource(R.string.live_voice_tap_to_interrupt),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                Tactile3DPillButton(
                    onClick = onEndCall,
                    style = Glass3DButtonStyle.RoseDanger,
                    cornerRadius = 28.dp,
                    minHeight = 56.dp,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("end_live_voice_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .shadow(6.dp, CircleShape, ambientColor = StatusRose, spotColor = StatusRose)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(listOf(Color(0xFFF87171), Color(0xFFDC2626)))
                            )
                            .border(0.8.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = stringResource(R.string.action_end_voice_call),
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.action_end_voice_call),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
