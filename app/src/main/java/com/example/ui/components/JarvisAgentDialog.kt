package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.agent.AgentStateHub
import com.example.agent.VoiceAgentService
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SkyHighlight
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * 3D Floating Glassmorphic Jarvis System Agent Command Hub & Permission Setup Guide.
 *
 * Manages:
 * 1. Background VoiceAgentService + Draggable 3D Mini-Orb (`SYSTEM_ALERT_WINDOW`)
 * 2. Live Screen Vision (`MediaProjection` screen capture consent)
 * 3. Hands-Free Automated UI Control (`NexusAccessibilityService` setup guide)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisAgentDialog(
    onDismiss: () -> Unit,
    onPostNotice: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isServiceRunning by AgentStateHub.isServiceRunning.collectAsStateWithLifecycle()
    val isOverlayVisible by AgentStateHub.isOverlayVisible.collectAsStateWithLifecycle()
    val isScreenVisionReady by AgentStateHub.isScreenVisionReady.collectAsStateWithLifecycle()
    val isAccessibilityConnected by AgentStateHub.isAccessibilityConnected.collectAsStateWithLifecycle()
    val lastActionSummary by AgentStateHub.lastActionSummary.collectAsStateWithLifecycle()

    var hasOverlayPerm by remember { mutableStateOf(AgentStateHub.canDrawOverlays(context)) }
    var hasMicPerm by remember { mutableStateOf(AgentStateHub.hasRecordAudioPermission(context)) }
    var hasNotifPerm by remember { mutableStateOf(AgentStateHub.hasNotificationPermission(context)) }
    var accessibilityEnabled by remember {
        mutableStateOf(AgentStateHub.isAccessibilityEnabled(context))
    }

    // Re-check overlay & accessibility status whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = AgentStateHub.canDrawOverlays(context)
                hasMicPerm = AgentStateHub.hasRecordAudioPermission(context)
                hasNotifPerm = AgentStateHub.hasNotificationPermission(context)
                accessibilityEnabled = AgentStateHub.isAccessibilityEnabled(context)
                if (hasOverlayPerm && AgentStateHub.isServiceRunning.value) {
                    val refreshIntent = Intent(context, VoiceAgentService::class.java).apply {
                        action = VoiceAgentService.ACTION_REFRESH_OVERLAY
                    }
                    context.startService(refreshIntent)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPerm = results[Manifest.permission.RECORD_AUDIO] ?: AgentStateHub.hasRecordAudioPermission(context)
        hasNotifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            results[Manifest.permission.POST_NOTIFICATIONS] ?: AgentStateHub.hasNotificationPermission(context)
        } else {
            true
        }
        if (hasMicPerm) {
            VoiceAgentService.startService(context)
            onPostNotice("Jarvis Background Voice Agent launched.")
        } else {
            onPostNotice("Microphone permission is required for background voice assistance.")
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            VoiceAgentService.enableScreenVision(context, result.resultCode, data)
            onPostNotice("Live Screen Vision enabled! Ask about your screen anytime.")
        } else {
            onPostNotice("Screen share permission was cancelled.")
        }
    }

    fun launchBackgroundAgent() {
        val needed = buildList {
            if (!AgentStateHub.hasRecordAudioPermission(context)) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !AgentStateHub.hasNotificationPermission(context)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isNotEmpty()) {
            runtimePermissionsLauncher.launch(needed.toTypedArray())
        } else {
            VoiceAgentService.startService(context)
            onPostNotice("Jarvis Background Voice Agent is active.")
        }
    }

    val isAccessibilityLive = isAccessibilityConnected || accessibilityEnabled

    Glass3DDialog(
        onDismissRequest = onDismiss,
        accentColor = CyanBright,
        modifier = Modifier.testTag("jarvis_agent_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(10.dp, CircleShape, ambientColor = CyanBright, spotColor = CyanBright)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(listOf(Color(0xFF214175), Color(0xFF0E1D3B)))
                            )
                            .border(1.2.dp, CyanBright.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = CyanBright,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.jarvis_hub_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.jarvis_hub_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Tactile3DOrbButton(
                    onClick = onDismiss,
                    size = 38.dp,
                    topColor = Glass3DPresets.actionTop,
                    bottomColor = Glass3DPresets.actionBottom,
                    bevelHighlightColor = SkyHighlight.copy(alpha = 0.45f),
                    glowColor = ElectricBlue,
                    glowElevation = 6.dp,
                    modifier = Modifier.testTag("jarvis_dialog_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Background Voice Service + Draggable 3D Mini-Orb Card
                JarvisFeatureCard(
                    icon = Icons.Outlined.Layers,
                    title = stringResource(R.string.jarvis_bg_voice_title),
                    description = stringResource(R.string.jarvis_bg_voice_desc),
                    isActive = isServiceRunning && (hasOverlayPerm || isOverlayVisible),
                    statusText = when {
                        isServiceRunning && isOverlayVisible -> "ORB LIVE"
                        isServiceRunning -> "RUNNING"
                        else -> stringResource(R.string.jarvis_status_inactive)
                    }
                ) {
                    if (!hasOverlayPerm) {
                        Tactile3DPillButton(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            },
                            style = Glass3DButtonStyle.ObsidianGlass,
                            cornerRadius = 16.dp,
                            minHeight = 44.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("jarvis_grant_overlay_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = CyanBright,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.jarvis_overlay_grant),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Tactile3DPillButton(
                        onClick = {
                            if (isServiceRunning) {
                                VoiceAgentService.stopService(context)
                                onPostNotice("Background Jarvis Agent stopped.")
                            } else {
                                launchBackgroundAgent()
                            }
                        },
                        style = if (isServiceRunning) Glass3DButtonStyle.RoseDanger else Glass3DButtonStyle.PrimaryCyan,
                        cornerRadius = 16.dp,
                        minHeight = 46.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("jarvis_toggle_service_button")
                    ) {
                        Icon(
                            imageVector = if (isServiceRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isServiceRunning) R.string.jarvis_stop_agent else R.string.jarvis_start_agent
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 2. Live Screen Vision (MediaProjection) Card
                JarvisFeatureCard(
                    icon = Icons.Outlined.RemoveRedEye,
                    title = stringResource(R.string.jarvis_screen_vision_title),
                    description = stringResource(R.string.jarvis_screen_vision_desc),
                    isActive = isScreenVisionReady,
                    statusText = if (isScreenVisionReady) {
                        stringResource(R.string.jarvis_status_active)
                    } else {
                        stringResource(R.string.jarvis_status_inactive)
                    }
                ) {
                    Tactile3DPillButton(
                        onClick = {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                        },
                        style = if (isScreenVisionReady) Glass3DButtonStyle.ObsidianGlass else Glass3DButtonStyle.AccentAqua,
                        cornerRadius = 16.dp,
                        minHeight = 46.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("jarvis_enable_screen_vision_button")
                    ) {
                        Icon(
                            imageVector = if (isScreenVisionReady) Icons.Rounded.CheckCircle else Icons.Outlined.RemoveRedEye,
                            contentDescription = null,
                            tint = if (isScreenVisionReady) StatusEmerald else Color(0xFF04141D),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isScreenVisionReady) R.string.jarvis_screen_vision_active else R.string.jarvis_enable_screen_vision
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isScreenVisionReady) StatusEmerald else Color(0xFF04141D),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 3. Hands-Free Automated UI Control (AccessibilityService Setup Guide Card)
                JarvisFeatureCard(
                    icon = Icons.Outlined.AccessibilityNew,
                    title = stringResource(R.string.jarvis_accessibility_title),
                    description = stringResource(R.string.jarvis_accessibility_desc),
                    isActive = isAccessibilityLive,
                    statusText = if (isAccessibilityLive) {
                        stringResource(R.string.jarvis_status_active)
                    } else {
                        stringResource(R.string.jarvis_status_inactive)
                    }
                ) {
                    Text(
                        text = "Step 1: Open Settings  •  Step 2: Installed Apps → MAXA AI System Agent → Turn ON",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanBright.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(10.dp))
                    Tactile3DPillButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            } catch (_: Exception) {
                                onPostNotice("Could not open Accessibility Settings.")
                            }
                        },
                        style = if (isAccessibilityLive) Glass3DButtonStyle.ObsidianGlass else Glass3DButtonStyle.PrimaryCyan,
                        cornerRadius = 16.dp,
                        minHeight = 46.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("jarvis_open_accessibility_button")
                    ) {
                        Icon(
                            imageVector = if (isAccessibilityLive) Icons.Rounded.CheckCircle else Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = if (isAccessibilityLive) StatusEmerald else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isAccessibilityLive) R.string.jarvis_accessibility_connected else R.string.jarvis_open_accessibility
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isAccessibilityLive) StatusEmerald else Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 4. Supported Hands-Free Voice Commands Cheat Sheet
                Glass3DCard(
                    cornerRadius = 16.dp,
                    accentColor = ElectricBlue,
                    shadowElevation = 6.dp,
                    contentPadding = PaddingValues(13.dp)
                ) {
                    Text(
                        text = "Try Hands-Free Jarvis Commands",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "\"Play Kesariya on YouTube\"",
                            "\"Meri screen par kya hai?\"",
                            "\"Yeh solve karo\"",
                            "\"Scroll down\"",
                            "\"Click on Subscribe\"",
                            "\"Open WhatsApp\"",
                            "\"Go back\""
                        ).forEach { sample ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0A111F))
                                    .border(0.8.dp, CyanBright.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanBright
                                )
                            }
                        }
                    }
                    if (lastActionSummary.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Last action: $lastActionSummary",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusEmerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisFeatureCard(
    icon: ImageVector,
    title: String,
    description: String,
    isActive: Boolean,
    statusText: String,
    actionContent: @Composable () -> Unit
) {
    val accent = if (isActive) StatusEmerald else CyanBright
    val badgeColor = if (isActive) StatusEmerald else StatusAmber

    Glass3DCard(
        cornerRadius = 18.dp,
        accentColor = accent,
        elevated = isActive,
        shadowElevation = if (isActive) 10.dp else 6.dp,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .border(0.9.dp, badgeColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(12.dp))
        actionContent()
    }
}
