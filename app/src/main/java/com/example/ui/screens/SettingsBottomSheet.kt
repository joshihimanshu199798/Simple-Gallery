package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.GridDensity
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.data.formatBytes
import com.example.ui.components.MinimalDivider
import com.example.ui.components.minimalPhotoScrim
import com.example.ui.theme.MinimalTheme
import com.example.ui.theme.MinimalThemeSpec
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    activeTheme: MinimalThemeSpec,
    themeMode: ThemeMode,
    gridDensity: GridDensity,
    useRoundedThumbnails: Boolean,
    groupByRelativeDate: Boolean,
    hideScreenshotsFromMainFeed: Boolean,
    aiAutoTagOnImport: Boolean,
    aiMoveIntoCategoryAlbums: Boolean,
    faceClusteringEnabled: Boolean,
    vaultBiometricEnabled: Boolean,
    totalPhotosCount: Int,
    totalLibraryBytes: Long,
    previewPhotos: List<PhotoEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectGridDensity: (GridDensity) -> Unit,
    onToggleRoundedThumbnails: () -> Unit,
    onToggleGroupByDate: () -> Unit,
    onToggleHideScreenshots: () -> Unit,
    onOpenFreeAiModels: () -> Unit,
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
    val systemDark = isSystemInDarkTheme()
    val previewPaths = remember(previewPhotos) {
        previewPhotos.take(6).map { it.filePath }
    }
    var previewTabIndex by remember { mutableIntStateOf(0) } // 0 = Photos, 1 = Albums, 2 = Memories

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
            verticalArrangement = Arrangement.spacedBy(20.dp)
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
                        fontWeight = FontWeight.SemiBold,
                        color = activeTheme.textPrimary
                    )
                    Text(
                        text = "${MinimalTheme.THEME_NAME} • ${themeMode.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeTheme.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close settings",
                        tint = activeTheme.textSecondary
                    )
                }
            }

            // 1. APPEARANCE — SINGLE MINIMAL THEME + LIVE PREVIEW
            SettingsSection(title = "Appearance", activeTheme = activeTheme) {
                // Appearance mode switcher (Minimal Light / Minimal Dark / Follow System)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(activeTheme.surfaceVariant)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = themeMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) activeTheme.primaryAccent else Color.Transparent
                                )
                                .clickable { onSelectThemeMode(mode) }
                                .testTag("settings_theme_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = when (mode) {
                                    ThemeMode.LIGHT -> "Light"
                                    ThemeMode.DARK -> "Dark"
                                    ThemeMode.SYSTEM -> "System"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Live Minimal Theme Preview header + mini screen switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Preview",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = activeTheme.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Photos", "Albums", "Memories").forEachIndexed { idx, label ->
                            val selected = previewTabIndex == idx
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) activeTheme.textPrimary else activeTheme.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (selected) activeTheme.surfaceVariant else Color.Transparent
                                    )
                                    .clickable { previewTabIndex = idx }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("theme_preview_tab_${label.lowercase()}")
                            )
                        }
                    }
                }

                // Real Light & Dark Minimal previews side-by-side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MinimalLivePreviewCard(
                        title = "Minimal Light",
                        spec = MinimalTheme.Light,
                        isSelected = themeMode == ThemeMode.LIGHT ||
                            (themeMode == ThemeMode.SYSTEM && !systemDark),
                        isSystemMatched = themeMode == ThemeMode.SYSTEM && !systemDark,
                        previewTabIndex = previewTabIndex,
                        photoPaths = previewPaths,
                        activeTheme = activeTheme,
                        onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_preview_light")
                    )
                    MinimalLivePreviewCard(
                        title = "Minimal Dark",
                        spec = MinimalTheme.Dark,
                        isSelected = themeMode == ThemeMode.DARK ||
                            (themeMode == ThemeMode.SYSTEM && systemDark),
                        isSystemMatched = themeMode == ThemeMode.SYSTEM && systemDark,
                        previewTabIndex = previewTabIndex,
                        photoPaths = previewPaths,
                        activeTheme = activeTheme,
                        onClick = { onSelectThemeMode(ThemeMode.DARK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_preview_dark")
                    )
                }

                Text(
                    text = if (themeMode == ThemeMode.SYSTEM) {
                        "Following system appearance (${if (systemDark) "Dark" else "Light"} active)."
                    } else {
                        "Tap a preview above to switch instantly between Minimal Light and Minimal Dark."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            }

            MinimalDivider(activeTheme)

            // 2. GALLERY LAYOUT
            SettingsSection(title = "Layout", activeTheme = activeTheme) {
                Text(
                    text = "Photo Grid Columns",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = activeTheme.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GridDensity.entries.forEach { density ->
                        val selected = gridDensity == density
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(8.dp))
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
                    subtitle = if (useRoundedThumbnails) "Subtle rounded corners" else "Edge-to-edge square tiles",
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

            MinimalDivider(activeTheme)

            // 3. PRIVACY & SECURITY (Vault + Recycle Bin direct access)
            SettingsSection(title = "Privacy & Recovery", activeTheme = activeTheme) {
                SettingsRowAction(
                    title = "Private Vault",
                    subtitle = "PIN protected local photo locker",
                    icon = Icons.Default.Lock,
                    activeTheme = activeTheme,
                    testTag = "settings_open_vault",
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
                    icon = Icons.Default.DeleteOutline,
                    activeTheme = activeTheme,
                    testTag = "settings_open_recycle_bin",
                    onClick = {
                        onDismiss()
                        onOpenRecycleBin()
                    }
                )
            }

            MinimalDivider(activeTheme)

            // 4. AUTOMATIC ON-DEVICE INTELLIGENCE (Quiet & Concise)
            SettingsSection(title = "Automatic Organization", activeTheme = activeTheme) {
                Text(
                    text = "Free on-device indexing runs quietly in the background to improve search, Memories, and People — nothing leaves your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
                SettingsToggleRow(
                    title = "People Grouping",
                    subtitle = "Group recurring people automatically",
                    checked = faceClusteringEnabled,
                    onCheckedChange = { onToggleFaceClustering() },
                    activeTheme = activeTheme,
                    testTag = "settings_face_clustering_toggle"
                )
                SettingsToggleRow(
                    title = "Auto-Tag New Imports",
                    subtitle = "Label new camera shots and downloads",
                    checked = aiAutoTagOnImport,
                    onCheckedChange = { onToggleAiAutoTagOnImport() },
                    activeTheme = activeTheme,
                    testTag = "settings_auto_tag_toggle"
                )
                SettingsToggleRow(
                    title = "Sort into Category Albums",
                    subtitle = "Organize tagged photos into Albums",
                    checked = aiMoveIntoCategoryAlbums,
                    onCheckedChange = { onToggleAiMoveIntoCategoryAlbums() },
                    activeTheme = activeTheme,
                    testTag = "settings_auto_move_toggle"
                )
                SettingsRowAction(
                    title = "Optional Offline Packs",
                    subtitle = "Manage free LiteRT & ONNX recognition packs",
                    activeTheme = activeTheme,
                    testTag = "settings_open_ai_models",
                    onClick = {
                        onDismiss()
                        onOpenFreeAiModels()
                    }
                )
            }

            MinimalDivider(activeTheme)

            // 5. STORAGE & MEDIA
            SettingsSection(title = "Storage & Media", activeTheme = activeTheme) {
                Text(
                    text = "$totalPhotosCount items • ${formatBytes(totalLibraryBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncDeviceGallery,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_rescan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rescan", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onClearThumbnailCache,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_clear_cache_button")
                    ) {
                        Text("Clear Cache", maxLines = 1)
                    }
                }
            }

            MinimalDivider(activeTheme)

            // 6. ABOUT
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Simple Gallery",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = "Minimal Theme • Local-first Android gallery built with Kotlin, Jetpack Compose, Room, and MediaStore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            }
        }
    }
}

@Composable
private fun MinimalLivePreviewCard(
    title: String,
    spec: MinimalThemeSpec,
    isSelected: Boolean,
    isSystemMatched: Boolean,
    previewTabIndex: Int,
    photoPaths: List<String>,
    activeTheme: MinimalThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(spec.background)
                .border(
                    width = if (isSelected) 1.5.dp else 0.6.dp,
                    color = if (isSelected) activeTheme.primaryAccent else activeTheme.borderStroke,
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
            ) {
                // Mini Header
                Text(
                    text = when (previewTabIndex) {
                        1 -> "Albums"
                        2 -> "Memories"
                        else -> "Photos"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = spec.textPrimary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(6.dp))

                // Mini Screen Body
                when (previewTabIndex) {
                    1 -> {
                        // Albums minimal vertical rows preview
                        val labels = listOf("Camera" to "248", "Travel" to "64", "Favorites" to "19")
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            labels.forEachIndexed { i, (name, count) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PreviewThumb(
                                        path = photoPaths.getOrNull(i),
                                        spec = spec,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = spec.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = count,
                                            fontSize = 7.sp,
                                            color = spec.textSecondary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(spec.textSecondary.copy(alpha = 0.45f))
                                    )
                                }
                                if (i < labels.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(spec.borderStroke)
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        // Memories calm storytelling preview
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                            ) {
                                PreviewThumb(
                                    path = photoPaths.getOrNull(0),
                                    spec = spec,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(minimalPhotoScrim())
                                )
                                Text(
                                    text = "On This Day",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(5.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                repeat(3) { i ->
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(spec.placeholder)
                                    ) {
                                        val p = photoPaths.getOrNull(i + 1)
                                        if (p != null) {
                                            val req = remember(p) {
                                                PhotoImageProcessor.buildThumbnailRequest(context, p, 96, 96)
                                            }
                                            AsyncImage(
                                                model = req,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // Photos minimal 3-column borderless grid preview
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Today",
                                fontSize = 7.5.sp,
                                color = spec.textSecondary
                            )
                            repeat(2) { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    repeat(3) { col ->
                                        val idx = row * 3 + col
                                        PreviewThumb(
                                            path = photoPaths.getOrNull(idx),
                                            spec = spec,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                // Mini bottom nav bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(spec.borderStroke)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("Photos", "Albums", "Mem.").forEachIndexed { idx, label ->
                        Text(
                            text = label,
                            fontSize = 6.5.sp,
                            fontWeight = if (idx == previewTabIndex) FontWeight.Bold else FontWeight.Normal,
                            color = if (idx == previewTabIndex) spec.textPrimary else spec.textSecondary
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isSelected) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(activeTheme.primaryAccent)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = activeTheme.onPrimaryAccent,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Text(
                text = if (isSystemMatched) "$title • Auto" else title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) activeTheme.textPrimary else activeTheme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PreviewThumb(
    path: String?,
    spec: MinimalThemeSpec,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(modifier = modifier.background(spec.placeholder)) {
        if (!path.isNullOrBlank()) {
            val req = remember(path) {
                PhotoImageProcessor.buildThumbnailRequest(context, path, 160, 160)
            }
            AsyncImage(
                model = req,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    activeTheme: MinimalThemeSpec,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = activeTheme.textPrimary
        )
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeTheme: MinimalThemeSpec,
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
                fontWeight = FontWeight.Normal,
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
            colors = SwitchDefaults.colors(
                checkedThumbColor = activeTheme.onPrimaryAccent,
                checkedTrackColor = activeTheme.primaryAccent,
                uncheckedThumbColor = activeTheme.textSecondary,
                uncheckedTrackColor = activeTheme.surfaceVariant,
                uncheckedBorderColor = activeTheme.borderStroke
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsRowAction(
    title: String,
    subtitle: String,
    activeTheme: MinimalThemeSpec,
    testTag: String,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp)
            .testTag(testTag),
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
                    tint = activeTheme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Normal,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = activeTheme.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}
