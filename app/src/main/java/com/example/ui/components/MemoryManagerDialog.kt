package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.UserMemoryItem
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * 3D Floating Glassmorphic "Manage Memory" Dialog for MAXA AI.
 * Displays all saved personal facts (name, preferences, goals, facts), allows manually adding
 * a new memory, deleting individual items, or clearing all remembered facts.
 */
@Composable
fun MemoryManagerDialog(
    memories: List<UserMemoryItem>,
    isCloudSyncActive: Boolean,
    onAddMemory: (category: String, fact: String) -> Unit,
    onDeleteMemory: (memoryId: String) -> Unit,
    onClearAllMemories: () -> Unit,
    onDismiss: () -> Unit
) {
    var newFactText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("fact") }
    var confirmClearAll by remember { mutableStateOf(false) }

    val categories = listOf(
        "name" to "Name",
        "preference" to "Preference",
        "goal" to "Goal",
        "fact" to "Fact"
    )

    Glass3DDialog(
        onDismissRequest = onDismiss,
        accentColor = CyanBright,
        modifier = Modifier.testTag("manage_memory_dialog")
    ) {
        // Header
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
                        .size(38.dp)
                        .background(
                            CyanBright.copy(alpha = 0.16f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = CyanBright,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.memory_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isCloudSyncActive) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = StatusEmerald,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = if (isCloudSyncActive) {
                                "Synced to your account • ${memories.size} saved"
                            } else {
                                "Saved locally • ${memories.size} saved"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isCloudSyncActive) StatusEmerald else TextMuted
                        )
                    }
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_memory_dialog_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                    tint = TextSecondary
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.memory_dialog_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(Modifier.height(12.dp))

        // Category pills for manually adding a memory
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { (key, label) ->
                val active = selectedCategory == key
                Tactile3DPillButton(
                    onClick = { selectedCategory = key },
                    style = if (active) Glass3DButtonStyle.PrimaryCyan else Glass3DButtonStyle.ObsidianGlass,
                    cornerRadius = 14.dp,
                    minHeight = 32.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    modifier = Modifier.testTag("memory_category_$key")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) Color.White else TextSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Add custom memory input + button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Glass3DRecessedInput(
                value = newFactText,
                onValueChange = { if (it.length <= 240) newFactText = it },
                singleLine = true,
                placeholder = stringResource(R.string.memory_add_hint),
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_memory_input")
            )
            Tactile3DOrbButton(
                onClick = {
                    val trimmed = newFactText.trim()
                    if (trimmed.isNotEmpty()) {
                        onAddMemory(selectedCategory, trimmed)
                        newFactText = ""
                    }
                },
                enabled = newFactText.isNotBlank(),
                size = 46.dp,
                topColor = if (newFactText.isNotBlank()) Glass3DPresets.sendTop else Glass3DPresets.sendDisabledTop,
                bottomColor = if (newFactText.isNotBlank()) Glass3DPresets.sendBottom else Glass3DPresets.sendDisabledBottom,
                bevelHighlightColor = CyanBright.copy(alpha = 0.65f),
                glowColor = CyanBright,
                glowElevation = 7.dp,
                modifier = Modifier.testTag("add_memory_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.memory_add_action),
                    tint = if (newFactText.isNotBlank()) Color.White else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Saved memories list
        if (memories.isEmpty()) {
            Glass3DCard(
                cornerRadius = 16.dp,
                accentColor = ElectricBlue,
                shadowElevation = 4.dp,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CyanBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.memory_empty_state),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(memories, key = { it.id }) { item ->
                    MemoryItemCard(
                        item = item,
                        onDelete = { onDeleteMemory(item.id) }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Footer actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (memories.isNotEmpty()) {
                Tactile3DPillButton(
                    onClick = {
                        if (confirmClearAll) {
                            confirmClearAll = false
                            onClearAllMemories()
                        } else {
                            confirmClearAll = true
                        }
                    },
                    style = Glass3DButtonStyle.RoseDanger,
                    cornerRadius = 16.dp,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("clear_all_memory_button")
                ) {
                    Text(
                        text = if (confirmClearAll) "Tap Again to Clear" else stringResource(R.string.memory_clear_all),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Tactile3DPillButton(
                onClick = onDismiss,
                style = Glass3DButtonStyle.ObsidianGlass,
                cornerRadius = 16.dp,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyanBright
                )
            }
        }
    }
}

@Composable
private fun MemoryItemCard(
    item: UserMemoryItem,
    onDelete: () -> Unit
) {
    val (badgeLabel, badgeColor) = when (item.category.lowercase()) {
        "name" -> "NAME" to CyanBright
        "preference" -> "PREF" to StatusEmerald
        "goal" -> "GOAL" to StatusAmber
        else -> "FACT" to ElectricBlue
    }

    Glass3DCard(
        cornerRadius = 14.dp,
        accentColor = badgeColor,
        shadowElevation = 4.dp,
        contentPadding = PaddingValues(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("memory_item_${item.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = item.fact,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("delete_memory_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = StatusRose.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
