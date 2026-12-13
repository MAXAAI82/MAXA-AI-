package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ChatSessionEntity
import com.example.data.remote.AuthUserInfo
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ObsidianSidebarBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SkyHighlight
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SidebarContent(
    currentUser: AuthUserInfo,
    sessions: List<ChatSessionEntity>,
    activeSessionId: String?,
    memoryCount: Int,
    onNewChat: () -> Unit,
    onSelectSession: (ChatSessionEntity) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onLogoTapped: () -> Unit,
    onManageMemoryClick: () -> Unit,
    onLogoutOrSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sessionToRename by remember { mutableStateOf<ChatSessionEntity?>(null) }
    val drawerShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(308.dp)
            .shadow(
                elevation = 24.dp,
                shape = drawerShape,
                ambientColor = ElectricBlue.copy(alpha = 0.55f),
                spotColor = CyanBright.copy(alpha = 0.55f)
            )
            .clip(drawerShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        ObsidianSidebarBg,
                        Color(0xFF131B2E),
                        Color(0xFF0C1220)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 1600f)
                )
            )
            .drawWithContent {
                drawContent()
                // Glowing cyan right-edge border highlight + soft inner edge glow
                val glowWidth = 18.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            CyanBright.copy(alpha = 0.08f)
                        ),
                        startX = size.width - glowWidth,
                        endX = size.width
                    ),
                    topLeft = Offset(size.width - glowWidth, 0f),
                    size = Size(glowWidth, size.height)
                )
                val borderWidth = 1.6.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            CyanBright.copy(alpha = 0.72f),
                            ElectricBlueBright.copy(alpha = 0.45f),
                            CyanBright.copy(alpha = 0.62f),
                            ElectricBlue.copy(alpha = 0.25f)
                        )
                    ),
                    topLeft = Offset(size.width - borderWidth, 0f),
                    size = Size(borderWidth, size.height)
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            // 3D Glass Brand Header inside Sidebar (supports hidden 5-tap trigger)
            Glass3DSurface(
                shape = RoundedCornerShape(16.dp),
                cornerRadius = 16.dp,
                backgroundBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A253C).copy(alpha = 0.86f),
                        ObsidianSurface.copy(alpha = 0.90f),
                        Color(0xFF0C1322)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    colors = listOf(
                        CyanBright.copy(alpha = 0.44f),
                        ElectricBlue.copy(alpha = 0.20f),
                        Color(0xFF080D18)
                    )
                ),
                shadowElevation = 8.dp,
                shadowColor = ElectricBlue,
                topSheenAlpha = 0.12f,
                innerShadowAlpha = 0.30f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onLogoTapped)
                    .testTag("sidebar_brand_header")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_nexus_orb_icon_1797105460788),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .shadow(6.dp, CircleShape, ambientColor = CyanBright, spotColor = CyanBright)
                            .clip(CircleShape)
                            .border(
                                1.2.dp,
                                Brush.verticalGradient(listOf(CyanBright.copy(alpha = 0.85f), ElectricBlue)),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "All-in-One Workspace",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanBright.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tactile 3D Glossy Cyan/Electric-Blue "+ New Chat" Dome Button
            Tactile3DPillButton(
                onClick = onNewChat,
                style = Glass3DButtonStyle.PrimaryCyan,
                cornerRadius = 18.dp,
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.action_new_chat),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_new_chat),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(16.dp))

            // Scrollable 3D Glass Tile Chat History List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                item(key = "section_chat_history") {
                    Text(
                        text = stringResource(R.string.section_chat_history),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (sessions.isEmpty()) {
                    item(key = "empty_history") {
                        Glass3DCard(
                            cornerRadius = 14.dp,
                            accentColor = ElectricBlue,
                            shadowElevation = 4.dp,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.empty_chat_history),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                } else {
                    items(sessions, key = { it.id }) { session ->
                        ChatHistoryItemRow(
                            session = session,
                            isSelected = session.id == activeSessionId,
                            onSelect = { onSelectSession(session) },
                            onRenameClick = { sessionToRename = session },
                            onDeleteClick = { onDeleteSession(session.id) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 3D Glass Manage Personal Memory Tile Button
            Tactile3DPillButton(
                onClick = onManageMemoryClick,
                style = Glass3DButtonStyle.ObsidianGlass,
                cornerRadius = 16.dp,
                minHeight = 46.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sidebar_manage_memory_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = stringResource(R.string.action_manage_memory),
                            tint = CyanBright,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_manage_memory),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(CyanBright.copy(alpha = 0.16f))
                            .border(0.8.dp, CyanBright.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = memoryCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 3D Elevated Glass User Profile / Logout Card
            SidebarUserProfileFooter(
                currentUser = currentUser,
                onLogoutOrSignInClick = onLogoutOrSignInClick
            )
        }
    }

    // 3D Glass Rename Chat Dialog
    sessionToRename?.let { target ->
        RenameChatDialog(
            initialTitle = target.title,
            onDismiss = { sessionToRename = null },
            onConfirm = { newTitle ->
                onRenameSession(target.id, newTitle)
                sessionToRename = null
            }
        )
    }
}

@Composable
private fun SidebarUserProfileFooter(
    currentUser: AuthUserInfo,
    onLogoutOrSignInClick: () -> Unit
) {
    val accentColor = if (currentUser.isGuest) ElectricBlue else CyanBright

    Glass3DSurface(
        shape = RoundedCornerShape(18.dp),
        cornerRadius = 18.dp,
        backgroundBrush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1A263D).copy(alpha = 0.94f),
                ObsidianSurface.copy(alpha = 0.96f),
                Color(0xFF0B111E)
            )
        ),
        borderBrush = Brush.verticalGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.56f),
                ElectricBlue.copy(alpha = 0.22f),
                Color(0xFF070C17)
            )
        ),
        shadowElevation = 12.dp,
        shadowColor = accentColor,
        topSheenAlpha = 0.14f,
        innerShadowAlpha = 0.36f,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sidebar_user_profile_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(
                        elevation = 6.dp,
                        shape = CircleShape,
                        ambientColor = accentColor,
                        spotColor = accentColor
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            if (currentUser.isGuest) {
                                listOf(Color(0xFF202D46), ObsidianSurfaceElevated)
                            } else {
                                listOf(ElectricBlue.copy(alpha = 0.42f), Color(0xFF102446))
                            }
                        )
                    )
                    .border(
                        1.2.dp,
                        Brush.verticalGradient(
                            listOf(
                                if (currentUser.isGuest) SkyHighlight.copy(alpha = 0.42f) else CyanBright.copy(alpha = 0.8f),
                                ElectricBlue.copy(alpha = 0.3f)
                            )
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!currentUser.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = currentUser.photoUrl,
                        contentDescription = currentUser.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                    )
                } else if (currentUser.isGuest) {
                    Icon(
                        imageVector = Icons.Rounded.PersonOutline,
                        contentDescription = currentUser.displayName,
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = currentUser.initials,
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanBright,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentUser.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!currentUser.isGuest) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = StatusEmerald,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = if (currentUser.isGuest) {
                            stringResource(R.string.profile_guest_badge)
                        } else {
                            stringResource(R.string.profile_cloud_sync_badge)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (currentUser.isGuest) TextMuted else StatusEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Tactile3DOrbButton(
                onClick = onLogoutOrSignInClick,
                size = 40.dp,
                topColor = if (currentUser.isGuest) Glass3DPresets.actionActiveTop else Color(0xFF421722),
                bottomColor = if (currentUser.isGuest) Glass3DPresets.actionActiveBottom else Color(0xFF230C12),
                bevelHighlightColor = if (currentUser.isGuest) CyanBright.copy(alpha = 0.65f) else StatusRose.copy(alpha = 0.65f),
                glowColor = if (currentUser.isGuest) CyanBright else StatusRose,
                glowElevation = 7.dp,
                modifier = Modifier.testTag(
                    if (currentUser.isGuest) "sidebar_sign_in_button" else "sidebar_logout_button"
                )
            ) {
                Icon(
                    imageVector = if (currentUser.isGuest) {
                        Icons.AutoMirrored.Rounded.Login
                    } else {
                        Icons.AutoMirrored.Rounded.Logout
                    },
                    contentDescription = stringResource(
                        if (currentUser.isGuest) R.string.action_sign_in else R.string.action_logout
                    ),
                    tint = if (currentUser.isGuest) CyanBright else StatusRose,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatHistoryItemRow(
    session: ChatSessionEntity,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "history_tile_scale"
    )
    val tileElevation by animateDpAsState(
        targetValue = when {
            isPressed -> 2.dp
            isSelected -> 10.dp
            else -> 4.dp
        },
        label = "history_tile_elevation"
    )

    Glass3DSurface(
        shape = RoundedCornerShape(14.dp),
        cornerRadius = 14.dp,
        backgroundBrush = if (isSelected) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF1B3358),
                    Color(0xFF142442),
                    Color(0xFF0E192F)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF162034).copy(alpha = 0.80f),
                    Color(0xFF101829).copy(alpha = 0.85f),
                    Color(0xFF0B111E).copy(alpha = 0.90f)
                )
            )
        },
        borderBrush = Brush.verticalGradient(
            colors = if (isSelected) {
                listOf(
                    CyanBright.copy(alpha = 0.72f),
                    ElectricBlueBright.copy(alpha = 0.36f),
                    Color(0xFF0C1A35)
                )
            } else {
                listOf(
                    SkyHighlight.copy(alpha = 0.22f),
                    ElectricBlue.copy(alpha = 0.10f),
                    Color(0xFF070B15)
                )
            }
        ),
        shadowElevation = tileElevation,
        shadowColor = if (isSelected) CyanBright else Color(0xFF040915),
        topSheenAlpha = if (isSelected) 0.16f else 0.08f,
        innerShadowAlpha = 0.30f,
        borderWidth = if (isSelected) 1.1.dp else 0.9.dp,
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = if (isPressed) 1.dp else 0.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onSelect
            )
            .testTag("chat_history_item_${session.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = null,
                tint = if (isSelected) CyanBright else TextMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = session.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected) TextPrimary else TextSecondary,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("chat_menu_button_${session.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Chat options",
                        tint = if (isSelected) CyanBright.copy(alpha = 0.85f) else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = ObsidianSurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_rename),
                                color = TextPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = CyanBright,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRenameClick()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = StatusRose
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = StatusRose,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameChatDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var titleText by remember(initialTitle) { mutableStateOf(initialTitle) }

    Glass3DDialog(
        onDismissRequest = onDismiss,
        accentColor = CyanBright
    ) {
        Text(
            text = stringResource(R.string.dialog_rename_chat_title),
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )
        Spacer(Modifier.height(14.dp))
        Glass3DRecessedInput(
            value = titleText,
            onValueChange = { titleText = it },
            singleLine = true,
            label = stringResource(R.string.dialog_rename_chat_hint),
            placeholder = stringResource(R.string.dialog_rename_chat_hint),
            modifier = Modifier.testTag("rename_chat_input")
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Tactile3DPillButton(
                onClick = onDismiss,
                style = Glass3DButtonStyle.ObsidianGlass,
                cornerRadius = 18.dp,
                minHeight = 46.dp,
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
                onClick = { onConfirm(titleText) },
                enabled = titleText.isNotBlank(),
                style = Glass3DButtonStyle.PrimaryCyan,
                cornerRadius = 18.dp,
                minHeight = 46.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("confirm_rename_button")
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
