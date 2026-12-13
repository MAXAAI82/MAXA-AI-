package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AdminSettings
import com.example.data.local.ApiKeyEntity
import com.example.model.ApiKeyStatus
import com.example.model.GeminiModelOption
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SkyHighlight
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AdminLoginDialog(
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitPassword: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Glass3DDialog(
        onDismissRequest = onDismiss,
        accentColor = if (errorMessage != null) StatusRose else CyanBright
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3D Glossy Glowing Lock Orb Badge
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(14.dp, CircleShape, ambientColor = CyanBright, spotColor = CyanBright)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF213C6B), Color(0xFF10203E))
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        brush = Brush.verticalGradient(
                            listOf(CyanBright.copy(alpha = 0.85f), ElectricBlue.copy(alpha = 0.35f))
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = CyanBright,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = stringResource(R.string.admin_login_title),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.admin_login_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(2.dp))

            // 3D Recessed Glowing Password Input
            Glass3DRecessedInput(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                label = stringResource(R.string.admin_password_label),
                placeholder = "Enter admin passcode",
                isError = errorMessage != null,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onSubmitPassword(password) }
                ),
                trailingContent = {
                    Tactile3DOrbButton(
                        onClick = { passwordVisible = !passwordVisible },
                        size = 36.dp,
                        topColor = Glass3DPresets.actionTop,
                        bottomColor = Glass3DPresets.actionBottom,
                        bevelHighlightColor = SkyHighlight.copy(alpha = 0.35f),
                        glowColor = ElectricBlue,
                        glowElevation = 4.dp
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = "Toggle password visibility",
                            tint = CyanBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                modifier = Modifier.testTag("admin_password_input")
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRose,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_login_error_text")
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Tactile3DPillButton(
                    onClick = onDismiss,
                    style = Glass3DButtonStyle.ObsidianGlass,
                    cornerRadius = 18.dp,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                }

                Tactile3DPillButton(
                    onClick = { onSubmitPassword(password) },
                    enabled = password.isNotEmpty(),
                    style = Glass3DButtonStyle.PrimaryCyan,
                    cornerRadius = 18.dp,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_unlock_button")
                ) {
                    Text(
                        text = stringResource(R.string.admin_unlock),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminControlCenterScreen(
    isCloudSyncActive: Boolean,
    apiKeys: List<ApiKeyEntity>,
    adminSettings: AdminSettings,
    isTestingAll: Boolean,
    testingKeyIds: Set<String>,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onAddSingleKey: (String) -> Unit,
    onAddBulkKeys: (String) -> Unit,
    onToggleKeyActive: (String, Boolean) -> Unit,
    onDeleteKey: (String) -> Unit,
    onTestSingleKey: (ApiKeyEntity) -> Unit,
    onTestAllKeys: () -> Unit,
    onSaveControls: (modelId: String, systemPrompt: String) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedAddTab by remember { mutableIntStateOf(0) } // 0 = Single, 1 = Bulk
    var singleKeyInput by remember { mutableStateOf("") }
    var bulkKeysInput by remember { mutableStateOf("") }
    val revealedKeyIds = remember { mutableStateMapOf<String, Boolean>() }

    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var draftModelId by remember(adminSettings.selectedModel) {
        mutableStateOf(adminSettings.selectedModel)
    }
    var draftSystemPrompt by remember(adminSettings.customSystemPrompt) {
        mutableStateOf(adminSettings.customSystemPrompt)
    }

    LaunchedEffect(adminSettings) {
        draftModelId = adminSettings.selectedModel
        draftSystemPrompt = adminSettings.customSystemPrompt
    }

    val activeCount = apiKeys.count { it.isActive }
    val totalUses = apiKeys.sumOf { it.usageCount }
    val totalErrors = apiKeys.sumOf { it.errorCount }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E1526),
                        ObsidianBg,
                        ObsidianBg
                    )
                )
            )
            .imePadding()
            .testTag("admin_control_center")
    ) {
        // 3D Floating Glassmorphic Admin Command Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Glass3DSurface(
                shape = RoundedCornerShape(24.dp),
                cornerRadius = 24.dp,
                backgroundBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A263D).copy(alpha = 0.94f),
                        ObsidianSurface.copy(alpha = 0.95f),
                        Color(0xFF0C1220)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    colors = listOf(
                        CyanBright.copy(alpha = 0.60f),
                        ElectricBlue.copy(alpha = 0.25f),
                        Color(0xFF070C17)
                    )
                ),
                shadowElevation = 14.dp,
                shadowColor = ElectricBlue,
                topSheenAlpha = 0.14f,
                innerShadowAlpha = 0.34f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Tactile3DOrbButton(
                        onClick = onBack,
                        size = 40.dp,
                        topColor = Glass3DPresets.actionTop,
                        bottomColor = Glass3DPresets.actionBottom,
                        bevelHighlightColor = CyanBright.copy(alpha = 0.48f),
                        glowColor = ElectricBlue,
                        glowElevation = 6.dp,
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Chat",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .shadow(6.dp, CircleShape, ambientColor = CyanBright, spotColor = CyanBright)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(ElectricBlue.copy(alpha = 0.35f), Color(0xFF0F203D))
                                )
                            )
                            .border(1.dp, CyanBright.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = CyanBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = stringResource(R.string.admin_panel_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Tactile3DPillButton(
                        onClick = onLogout,
                        style = Glass3DButtonStyle.RoseDanger,
                        cornerRadius = 18.dp,
                        minHeight = 38.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        modifier = Modifier.testTag("admin_logout_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = stringResource(R.string.admin_logout),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.admin_logout),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Scrollable 3D Glassmorphic Admin Command Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 860.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 3D Pool Stats & Rotation Telemetry Card
                item {
                    AdminPoolSummaryCard(
                        isCloudSyncActive = isCloudSyncActive,
                        totalKeys = apiKeys.size,
                        activeKeys = activeCount,
                        totalUses = totalUses,
                        totalErrors = totalErrors,
                        isTestingAll = isTestingAll,
                        onTestAllKeys = onTestAllKeys
                    )
                }

                // 3D Glass Card: Add Gemini API Keys (Single + Bulk Paste)
                item {
                    Glass3DCard(
                        cornerRadius = 20.dp,
                        accentColor = CyanBright,
                        elevated = false
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF1D355C), Color(0xFF101D34))
                                            )
                                        )
                                        .border(1.dp, CyanBright.copy(alpha = 0.55f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Key,
                                        contentDescription = null,
                                        tint = CyanBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "Add Gemini API Keys",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }

                            // 3D Recessed Segmented Tab Row: Single Key vs Bulk Paste
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF060A13), Color(0xFF0C1424))
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Brush.verticalGradient(
                                            listOf(Color.Black.copy(alpha = 0.6f), SkyHighlight.copy(alpha = 0.22f))
                                        ),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        stringResource(R.string.admin_single_key_tab),
                                        stringResource(R.string.admin_bulk_paste_tab)
                                    ).forEachIndexed { idx, label ->
                                        val selected = selectedAddTab == idx
                                        if (selected) {
                                            Tactile3DPillButton(
                                                onClick = { selectedAddTab = idx },
                                                style = if (idx == 0) Glass3DButtonStyle.PrimaryCyan else Glass3DButtonStyle.AccentAqua,
                                                cornerRadius = 12.dp,
                                                minHeight = 40.dp,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_add_tab_$idx")
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (idx == 0) Color.White else Color(0xFF04141D),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { selectedAddTab = idx }
                                                    .testTag("admin_add_tab_$idx"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (selectedAddTab == 0) {
                                // 3D Recessed Single API Key Input
                                Glass3DRecessedInput(
                                    value = singleKeyInput,
                                    onValueChange = { singleKeyInput = it },
                                    singleLine = true,
                                    placeholder = stringResource(R.string.admin_add_key_hint),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = TextPrimary
                                    ),
                                    modifier = Modifier.testTag("admin_single_key_input")
                                )

                                Tactile3DPillButton(
                                    onClick = {
                                        onAddSingleKey(singleKeyInput)
                                        singleKeyInput = ""
                                    },
                                    enabled = singleKeyInput.isNotBlank(),
                                    style = Glass3DButtonStyle.PrimaryCyan,
                                    cornerRadius = 18.dp,
                                    minHeight = 50.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_add_single_key_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.admin_add_key_button),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                // 3D Recessed Bulk Paste Multi-line Keys Input
                                Glass3DRecessedInput(
                                    value = bulkKeysInput,
                                    onValueChange = { bulkKeysInput = it },
                                    singleLine = false,
                                    minLines = 4,
                                    maxLines = 8,
                                    placeholder = stringResource(R.string.admin_bulk_paste_hint),
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = TextPrimary
                                    ),
                                    modifier = Modifier.testTag("admin_bulk_keys_input")
                                )

                                Tactile3DPillButton(
                                    onClick = {
                                        onAddBulkKeys(bulkKeysInput)
                                        bulkKeysInput = ""
                                    },
                                    enabled = bulkKeysInput.isNotBlank(),
                                    style = Glass3DButtonStyle.AccentAqua,
                                    cornerRadius = 18.dp,
                                    minHeight = 50.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_bulk_import_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color(0xFF04141D),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.admin_bulk_import_button),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFF04141D),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Saved API Keys Section Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${stringResource(R.string.admin_saved_keys_title)} (${apiKeys.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Glass3DSurface(
                            shape = RoundedCornerShape(12.dp),
                            cornerRadius = 12.dp,
                            backgroundBrush = Brush.verticalGradient(
                                listOf(
                                    (if (activeCount > 0) StatusEmerald else StatusAmber).copy(alpha = 0.22f),
                                    Color(0xFF0D1524)
                                )
                            ),
                            borderBrush = Brush.verticalGradient(
                                listOf(
                                    (if (activeCount > 0) StatusEmerald else StatusAmber).copy(alpha = 0.65f),
                                    Color(0xFF09101C)
                                )
                            ),
                            shadowElevation = 4.dp,
                            shadowColor = if (activeCount > 0) StatusEmerald else StatusAmber,
                            topSheenAlpha = 0.10f,
                            innerShadowAlpha = 0.24f
                        ) {
                            Text(
                                text = "$activeCount active",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (activeCount > 0) StatusEmerald else StatusAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (apiKeys.isEmpty()) {
                    item {
                        Glass3DCard(
                            cornerRadius = 16.dp,
                            accentColor = ElectricBlue,
                            shadowElevation = 6.dp
                        ) {
                            Text(
                                text = stringResource(R.string.admin_no_keys_saved),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    items(apiKeys, key = { it.id }) { keyItem ->
                        ApiKeyRowCard(
                            apiKey = keyItem,
                            isRevealed = revealedKeyIds[keyItem.id] == true,
                            isTesting = keyItem.id in testingKeyIds,
                            onToggleReveal = {
                                revealedKeyIds[keyItem.id] = !(revealedKeyIds[keyItem.id] ?: false)
                            },
                            onToggleActive = { active -> onToggleKeyActive(keyItem.id, active) },
                            onTestClick = { onTestSingleKey(keyItem) },
                            onDeleteClick = { onDeleteKey(keyItem.id) }
                        )
                    }
                }

                // 3D Glass Card: Admin AI Controls (Model Selector + Custom System Prompt)
                item {
                    Glass3DCard(
                        cornerRadius = 20.dp,
                        accentColor = CyanBright,
                        elevated = false
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.admin_controls_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )

                            // 3D Recessed Model Selector Dropdown
                            val currentModelOption = GeminiModelOption.fromId(draftModelId)
                            ExposedDropdownMenuBox(
                                expanded = modelDropdownExpanded,
                                onExpandedChange = { modelDropdownExpanded = !modelDropdownExpanded },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val dropdownBorderColor by animateColorAsState(
                                    targetValue = if (modelDropdownExpanded) CyanBright else SkyHighlight.copy(alpha = 0.35f),
                                    animationSpec = tween(200),
                                    label = "model_dropdown_border"
                                )

                                Column(
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                        .testTag("admin_model_dropdown"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.admin_model_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (modelDropdownExpanded) CyanBright else TextMuted,
                                        modifier = Modifier.padding(start = 2.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFF060A13), Color(0xFF0B1323), Color(0xFF10192D))
                                                )
                                            )
                                            .border(
                                                width = if (modelDropdownExpanded) 1.3.dp else 1.dp,
                                                brush = Brush.verticalGradient(
                                                    listOf(
                                                        dropdownBorderColor,
                                                        ElectricBlue.copy(alpha = 0.35f),
                                                        Color(0xFF18253E)
                                                    )
                                                ),
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .drawWithContent {
                                                drawContent()
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                                                        startY = 0f,
                                                        endY = 10.dp.toPx()
                                                    ),
                                                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 13.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = currentModelOption.label,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    color = CyanBright
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = currentModelOption.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextMuted
                                                )
                                            }
                                            Icon(
                                                imageVector = if (modelDropdownExpanded) {
                                                    Icons.Rounded.KeyboardArrowUp
                                                } else {
                                                    Icons.Rounded.KeyboardArrowDown
                                                },
                                                contentDescription = "Select model",
                                                tint = CyanBright,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                ExposedDropdownMenu(
                                    expanded = modelDropdownExpanded,
                                    onDismissRequest = { modelDropdownExpanded = false },
                                    containerColor = ObsidianSurfaceElevated
                                ) {
                                    GeminiModelOption.entries.forEach { option ->
                                        val isCurrent = option.modelId == draftModelId
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = option.label,
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        color = if (isCurrent) CyanBright else TextPrimary
                                                    )
                                                    Text(
                                                        text = option.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextMuted
                                                    )
                                                }
                                            },
                                            onClick = {
                                                draftModelId = option.modelId
                                                modelDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            // 3D Recessed Multi-line Custom System Prompt Editor
                            Glass3DRecessedInput(
                                value = draftSystemPrompt,
                                onValueChange = { draftSystemPrompt = it },
                                singleLine = false,
                                minLines = 4,
                                maxLines = 8,
                                label = stringResource(R.string.admin_system_prompt_label),
                                placeholder = stringResource(R.string.admin_system_prompt_hint),
                                modifier = Modifier.testTag("admin_system_prompt_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Tactile3DPillButton(
                                    onClick = {
                                        draftSystemPrompt = AdminSettings.DEFAULT_SYSTEM_PROMPT
                                    },
                                    style = Glass3DButtonStyle.ObsidianGlass,
                                    cornerRadius = 18.dp,
                                    minHeight = 50.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("admin_reset_prompt_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.admin_reset_prompt),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary
                                    )
                                }

                                Tactile3DPillButton(
                                    onClick = {
                                        onSaveControls(draftModelId, draftSystemPrompt)
                                    },
                                    style = Glass3DButtonStyle.PrimaryCyan,
                                    cornerRadius = 18.dp,
                                    minHeight = 50.dp,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_save_controls_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Save,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.admin_save_controls),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(18.dp)) }
            }
        }
    }
}

@Composable
private fun AdminPoolSummaryCard(
    isCloudSyncActive: Boolean,
    totalKeys: Int,
    activeKeys: Int,
    totalUses: Int,
    totalErrors: Int,
    isTestingAll: Boolean,
    onTestAllKeys: () -> Unit
) {
    val syncAccent = if (isCloudSyncActive) StatusEmerald else StatusAmber

    Glass3DCard(
        cornerRadius = 20.dp,
        accentColor = CyanBright,
        elevated = true,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            // 3D Beveled Cloud / Local Sync Status Pill
            Glass3DSurface(
                shape = RoundedCornerShape(12.dp),
                cornerRadius = 12.dp,
                backgroundBrush = Brush.horizontalGradient(
                    listOf(
                        syncAccent.copy(alpha = 0.24f),
                        Color(0xFF0E1627)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        syncAccent.copy(alpha = 0.72f),
                        syncAccent.copy(alpha = 0.25f)
                    )
                ),
                shadowElevation = 6.dp,
                shadowColor = syncAccent,
                topSheenAlpha = 0.14f,
                innerShadowAlpha = 0.25f
            ) {
                Text(
                    text = stringResource(
                        if (isCloudSyncActive) R.string.admin_cloud_sync_active else R.string.admin_local_mode_badge
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = syncAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = CyanBright,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.admin_rotation_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatChip(
                    label = "Active Keys",
                    value = "$activeKeys / $totalKeys",
                    accent = if (activeKeys > 0) StatusEmerald else StatusAmber,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Requests",
                    value = "$totalUses",
                    accent = CyanBright,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Errors",
                    value = "$totalErrors",
                    accent = if (totalErrors > 0) StatusRose else TextSecondary,
                    modifier = Modifier.weight(1f)
                )
            }

            Tactile3DPillButton(
                onClick = onTestAllKeys,
                enabled = totalKeys > 0 && !isTestingAll,
                style = Glass3DButtonStyle.PrimaryCyan,
                cornerRadius = 18.dp,
                minHeight = 50.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_test_all_keys_button")
            ) {
                if (isTestingAll) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.admin_testing_keys),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.admin_test_keys),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070C17),
                        Color(0xFF0D1526),
                        Color(0xFF121D33)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.42f),
                        Color(0xFF1A2742).copy(alpha = 0.4f)
                    )
                ),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ApiKeyRowCard(
    apiKey: ApiKeyEntity,
    isRevealed: Boolean,
    isTesting: Boolean,
    onToggleReveal: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onTestClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val status = apiKey.parsedStatus
    val statusColor = when {
        !apiKey.isActive -> StatusSlate
        status == ApiKeyStatus.WORKING -> StatusEmerald
        status == ApiKeyStatus.RATE_LIMITED -> StatusAmber
        status == ApiKeyStatus.INVALID -> StatusRose
        else -> StatusSlate
    }

    Glass3DCard(
        cornerRadius = 18.dp,
        accentColor = if (apiKey.isActive) ElectricBlueBright else StatusSlate,
        elevated = apiKey.isActive,
        shadowElevation = if (apiKey.isActive) 10.dp else 5.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("api_key_card_${apiKey.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Masked/Revealed Key + 3D Eye Orb + Custom 3D Glowing Toggle Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isRevealed) apiKey.keyValue else apiKey.maskedKey(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp
                    ),
                    color = if (apiKey.isActive) TextPrimary else TextMuted,
                    maxLines = if (isRevealed) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Tactile3DOrbButton(
                    onClick = onToggleReveal,
                    size = 38.dp,
                    topColor = Glass3DPresets.actionTop,
                    bottomColor = Glass3DPresets.actionBottom,
                    bevelHighlightColor = SkyHighlight.copy(alpha = 0.4f),
                    glowColor = ElectricBlue,
                    glowElevation = 5.dp,
                    modifier = Modifier.testTag("toggle_reveal_key_${apiKey.id}")
                ) {
                    Icon(
                        imageVector = if (isRevealed) {
                            Icons.Outlined.VisibilityOff
                        } else {
                            Icons.Outlined.Visibility
                        },
                        contentDescription = if (isRevealed) "Hide key" else "Show key",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Glass3DToggleSwitch(
                    checked = apiKey.isActive,
                    onCheckedChange = onToggleActive,
                    modifier = Modifier.testTag("toggle_active_key_${apiKey.id}")
                )
            }

            // Middle Row: 3D Status Pill + Usage/Error Counters + Quick Test Orb + Delete Orb
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Glass3DSurface(
                        shape = RoundedCornerShape(10.dp),
                        cornerRadius = 10.dp,
                        backgroundBrush = Brush.verticalGradient(
                            listOf(statusColor.copy(alpha = 0.24f), Color(0xFF0C1220))
                        ),
                        borderBrush = Brush.verticalGradient(
                            listOf(statusColor.copy(alpha = 0.65f), statusColor.copy(alpha = 0.22f))
                        ),
                        shadowElevation = 4.dp,
                        shadowColor = statusColor,
                        topSheenAlpha = 0.12f,
                        innerShadowAlpha = 0.25f
                    ) {
                        Text(
                            text = if (!apiKey.isActive) "Disabled" else status.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }

                    Text(
                        text = "${apiKey.usageCount} uses • ${apiKey.errorCount} errs",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isTesting) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = CyanBright,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Tactile3DOrbButton(
                            onClick = onTestClick,
                            size = 38.dp,
                            topColor = Glass3DPresets.actionActiveTop,
                            bottomColor = Glass3DPresets.actionActiveBottom,
                            bevelHighlightColor = CyanBright.copy(alpha = 0.65f),
                            glowColor = CyanBright,
                            glowElevation = 6.dp,
                            modifier = Modifier.testTag("test_single_key_${apiKey.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Test this API key",
                                tint = CyanBright,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Tactile3DOrbButton(
                        onClick = onDeleteClick,
                        size = 38.dp,
                        topColor = Color(0xFF421722),
                        bottomColor = Color(0xFF230C12),
                        bevelHighlightColor = StatusRose.copy(alpha = 0.62f),
                        glowColor = StatusRose,
                        glowElevation = 6.dp,
                        modifier = Modifier.testTag("delete_key_${apiKey.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete API key",
                            tint = StatusRose,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!apiKey.lastError.isNullOrBlank()) {
                Text(
                    text = apiKey.lastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
