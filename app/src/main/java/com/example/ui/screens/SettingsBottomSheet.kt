package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.GridDensity
import com.example.data.formatBytes
import com.example.ui.theme.AccentPaletteCatalog
import com.example.ui.theme.CompleteUiThemeSpec
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    activeTheme: CompleteUiThemeSpec,
    themeMode: ThemeMode,
    selectedAccentId: String?,
    gridDensity: GridDensity,
    useRoundedThumbnails: Boolean,
    groupByRelativeDate: Boolean,
    hideScreenshotsFromMainFeed: Boolean,
    aiAutoTagOnImport: Boolean,
    aiMoveIntoCategoryAlbums: Boolean,
    cloudAiConsentEnabled: Boolean,
    faceClusteringEnabled: Boolean,
    vaultBiometricEnabled: Boolean,
    totalPhotosCount: Int,
    totalLibraryBytes: Long,
    onDismiss: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (String?) -> Unit,
    onOpenThemeCatalog: () -> Unit,
    onSelectGridDensity: (GridDensity) -> Unit,
    onToggleRoundedThumbnails: () -> Unit,
    onToggleGroupByDate: () -> Unit,
    onToggleHideScreenshots: () -> Unit,
    onToggleCloudAiConsent: () -> Unit,
    onToggleAiAutoTagOnImport: () -> Unit,
    onToggleAiMoveIntoCategoryAlbums: () -> Unit,
    onToggleFaceClustering: () -> Unit,
    onToggleVaultBiometric: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onClearThumbnailCache: () -> Unit,
    onSyncDeviceGallery: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = activeTheme.surface,
        contentColor = activeTheme.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .testTag("settings_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = activeTheme.textPrimary
                    )
                    Text(
                        text = "Personalize Simple Gallery",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeTheme.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close settings",
                        tint = activeTheme.textSecondary
                    )
                }
            }

            // 1. APPEARANCE
            SettingsSectionCard(
                title = "Appearance",
                icon = Icons.Default.Palette,
                activeTheme = activeTheme
            ) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = activeTheme.textPrimary
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                            selected = themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Accent Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = activeTheme.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccentPaletteCatalog.swatches.forEach { swatch ->
                        val isSelected = selectedAccentId == swatch.id
                        val color = if (activeTheme.isLight) swatch.lightAccent else swatch.darkAccent
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectAccent(if (isSelected) null else swatch.id) }
                                .testTag("accent_swatch_${swatch.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .then(
                                        if (isSelected) Modifier.border(2.5.dp, activeTheme.textPrimary, CircleShape)
                                        else Modifier
                                    )
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = swatch.label,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsRowAction(
                    title = "Explore Theme Catalog",
                    subtitle = activeTheme.name,
                    activeTheme = activeTheme,
                    onClick = {
                        onDismiss()
                        onOpenThemeCatalog()
                    }
                )
            }

            // 2. GALLERY LAYOUT
            SettingsSectionCard(
                title = "Gallery Layout",
                icon = Icons.Default.GridView,
                activeTheme = activeTheme
            ) {
                Text(
                    text = "Grid Density",
                    style = MaterialTheme.typography.labelLarge,
                    color = activeTheme.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GridDensity.entries.forEach { density ->
                        val selected = gridDensity == density
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectGridDensity(density) }
                                .testTag("settings_grid_${density.columns}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (density == GridDensity.LIST) "List" else "${density.columns}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                )
                            }
                        }
                    }
                }

                SettingsToggleRow(
                    title = "Rounded Thumbnails",
                    subtitle = if (useRoundedThumbnails) "Soft rounded corners" else "Crisp square gallery tiles",
                    checked = useRoundedThumbnails,
                    onCheckedChange = { onToggleRoundedThumbnails() },
                    activeTheme = activeTheme,
                    testTag = "settings_rounded_thumbnails_toggle"
                )
                SettingsToggleRow(
                    title = "Group Photos by Date",
                    subtitle = "Today, Yesterday, This Week & months",
                    checked = groupByRelativeDate,
                    onCheckedChange = { onToggleGroupByDate() },
                    activeTheme = activeTheme,
                    testTag = "settings_group_date_toggle"
                )
                SettingsToggleRow(
                    title = "Hide Screenshots from Feed",
                    subtitle = "Keep screenshots inside their album",
                    checked = hideScreenshotsFromMainFeed,
                    onCheckedChange = { onToggleHideScreenshots() },
                    activeTheme = activeTheme,
                    testTag = "settings_hide_screenshots_toggle"
                )
            }

            // 3. AI & SMART SEARCH
            SettingsSectionCard(
                title = "AI & Smart Search",
                icon = Icons.Default.AutoAwesome,
                activeTheme = activeTheme
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = activeTheme.primaryAccent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Natural-language search runs locally on your device. Cloud AI is strictly optional and off unless you enable it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeTheme.textPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                SettingsToggleRow(
                    title = "Optional Cloud Gemini AI",
                    subtitle = if (cloudAiConsentEnabled) "Enabled for manual AI analysis" else "Local-only mode active",
                    checked = cloudAiConsentEnabled,
                    onCheckedChange = { onToggleCloudAiConsent() },
                    activeTheme = activeTheme,
                    testTag = "settings_cloud_ai_toggle"
                )
                SettingsToggleRow(
                    title = "Auto-Tag New Imports",
                    subtitle = "Tag new camera shots and imports automatically",
                    checked = aiAutoTagOnImport,
                    onCheckedChange = { onToggleAiAutoTagOnImport() },
                    activeTheme = activeTheme,
                    testTag = "settings_auto_tag_toggle"
                )
                SettingsToggleRow(
                    title = "Move into Category Albums",
                    subtitle = "Sort tagged items into Food, Travel, Portraits…",
                    checked = aiMoveIntoCategoryAlbums,
                    onCheckedChange = { onToggleAiMoveIntoCategoryAlbums() },
                    activeTheme = activeTheme,
                    testTag = "settings_auto_move_toggle"
                )
                SettingsToggleRow(
                    title = "People & Pets Grouping",
                    subtitle = "On-device face clustering inside Memories",
                    checked = faceClusteringEnabled,
                    onCheckedChange = { onToggleFaceClustering() },
                    activeTheme = activeTheme,
                    testTag = "settings_face_clustering_toggle"
                )
            }

            // 4. PRIVACY & SECURITY
            SettingsSectionCard(
                title = "Privacy & Security",
                icon = Icons.Default.Security,
                activeTheme = activeTheme
            ) {
                SettingsRowAction(
                    title = "Private Photo Vault",
                    subtitle = "PIN protected with salted local hashing",
                    icon = Icons.Default.Lock,
                    activeTheme = activeTheme,
                    onClick = {
                        onDismiss()
                        onOpenVault()
                    }
                )
                SettingsToggleRow(
                    title = "Quick Unlock for Vault",
                    subtitle = "Allow one-tap unlock inside the app",
                    checked = vaultBiometricEnabled,
                    onCheckedChange = { onToggleVaultBiometric() },
                    activeTheme = activeTheme,
                    testTag = "settings_vault_quick_unlock_toggle"
                )
                SettingsRowAction(
                    title = "Recycle Bin",
                    subtitle = "Recover recently deleted items",
                    icon = Icons.Default.DeleteSweep,
                    activeTheme = activeTheme,
                    onClick = {
                        onDismiss()
                        onOpenRecycleBin()
                    }
                )
            }

            // 5. STORAGE & CACHE
            SettingsSectionCard(
                title = "Storage & Performance",
                icon = Icons.Default.Refresh,
                activeTheme = activeTheme
            ) {
                Text(
                    text = "$totalPhotosCount items indexed • ${formatBytes(totalLibraryBytes)} total footprint",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncDeviceGallery,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_rescan_button")
                    ) {
                        Text("Rescan Media")
                    }
                    OutlinedButton(
                        onClick = onClearThumbnailCache,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_clear_cache_button")
                    ) {
                        Text("Clear Cache")
                    }
                }
            }

            // 6. ABOUT
            SettingsSectionCard(
                title = "About",
                icon = Icons.Default.Info,
                activeTheme = activeTheme
            ) {
                Text(
                    text = "Simple Gallery • Native Android Edition",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = "Photos stay on your device by default. Built with Kotlin, Jetpack Compose, Material 3, Room, and MediaStore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    activeTheme: CompleteUiThemeSpec,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = activeTheme.backgroundSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, activeTheme.borderStroke, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = activeTheme.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = activeTheme.textPrimary
                )
            }
            HorizontalDivider(color = activeTheme.borderStroke.copy(alpha = 0.6f))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeTheme: CompleteUiThemeSpec,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = activeTheme.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = activeTheme.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsRowAction(
    title: String,
    subtitle: String,
    activeTheme: CompleteUiThemeSpec,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = activeTheme.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary,
                    maxLines = 1
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = activeTheme.textSecondary
        )
    }
}
