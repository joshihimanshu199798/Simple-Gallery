package com.example.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PhotoEntity
import com.example.data.formatBytes
import com.example.ui.theme.CompleteUiThemeSpec

/**
 * Studio 2.0 — Smart Utilities, Storage Analyzer, EXIF Viewer, Private Vault & Recycle Bin.
 * Separated cleanly from the main Creative Lab Home so Studio stays uncluttered while
 * preserving every single utility feature.
 */
@Composable
fun SmartUtilitiesScreen(
    photos: List<PhotoEntity>,
    activeTheme: CompleteUiThemeSpec,
    vaultPhotosCount: Int,
    trashedPhotosCount: Int,
    onOpenCompression: (PhotoEntity?) -> Unit,
    onOpenBatchMode: (BatchActionMode) -> Unit,
    onOpenCombineScreenshots: () -> Unit,
    onOpenRawEditor: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenWatermark: () -> Unit,
    onOpenExifFrameStudio: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val totalBytes = remember(photos) { photos.sumOf { it.sizeBytes } }
    val largePhotos = remember(photos) {
        photos.filter { it.sizeBytes > 4_000_000L }.sortedByDescending { it.sizeBytes }
    }
    val duplicateCandidates = remember(photos) {
        photos.groupBy { p ->
            val clean = p.title.lowercase().replace(Regex("\\(\\d+\\)|_copy|_dup|-\\d+$"), "").trim()
            "${clean}_${p.width}x${p.height}"
        }.values.filter { it.size > 1 }.flatMap { it.drop(1) }
    }

    var showExifPicker by remember { mutableStateOf(false) }
    var inspectedPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(activeTheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("smart_utilities_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = activeTheme.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart Utilities",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = activeTheme.textPrimary
                )
                Text(
                    text = "Storage tools, converters, EXIF & recovery",
                    style = MaterialTheme.typography.labelSmall,
                    color = activeTheme.textSecondary
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Storage Analyzer Summary Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = activeTheme.surface,
                    border = BorderStroke(1.dp, activeTheme.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Storage Analyzer",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = activeTheme.primaryAccent
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatBlock("Library", formatBytes(totalBytes), activeTheme)
                            StatBlock("Items", "${photos.size}", activeTheme)
                            StatBlock("Large >4MB", "${largePhotos.size}", activeTheme)
                            StatBlock("Duplicates", "${duplicateCandidates.size}", activeTheme)
                        }
                    }
                }
            }

            item {
                SectionLabel("OPTIMIZATION & CONVERSION", activeTheme)
            }

            item {
                UtilityRowCard(
                    title = "Smart Image Compression",
                    subtitle = "Shrink heavy files with JPEG / WebP / PNG presets",
                    icon = Icons.Default.Tune,
                    activeTheme = activeTheme,
                    onClick = { onOpenCompression(largePhotos.firstOrNull() ?: photos.firstOrNull()) }
                )
            }
            item {
                UtilityRowCard(
                    title = "Batch Resize Studio",
                    subtitle = "Downscale multiple images while keeping originals safe",
                    icon = Icons.Default.Layers,
                    activeTheme = activeTheme,
                    onClick = { onOpenBatchMode(BatchActionMode.RESIZE_50) }
                )
            }
            item {
                UtilityRowCard(
                    title = "Batch Format Converter",
                    subtitle = "Convert sets to JPEG, WebP, or PNG",
                    icon = Icons.Default.Layers,
                    activeTheme = activeTheme,
                    onClick = { onOpenBatchMode(BatchActionMode.CONVERT_JPEG) }
                )
            }
            item {
                UtilityRowCard(
                    title = "Duplicate & Similar Finder",
                    subtitle = if (duplicateCandidates.isEmpty()) "No duplicate candidates detected" else "${duplicateCandidates.size} candidates (${formatBytes(duplicateCandidates.sumOf { it.sizeBytes })})",
                    icon = Icons.Default.Collections,
                    activeTheme = activeTheme,
                    onClick = { onOpenCompression(duplicateCandidates.firstOrNull() ?: photos.firstOrNull()) }
                )
            }
            item {
                UtilityRowCard(
                    title = "Large File Finder",
                    subtitle = if (largePhotos.isEmpty()) "No photos larger than 4 MB" else "${largePhotos.size} photos (${formatBytes(largePhotos.sumOf { it.sizeBytes })})",
                    icon = Icons.Default.Tune,
                    activeTheme = activeTheme,
                    onClick = { onOpenCompression(largePhotos.firstOrNull() ?: photos.firstOrNull()) }
                )
            }

            item {
                SectionLabel("SPECIALIST TOOLS", activeTheme)
            }

            item {
                UtilityRowCard(
                    title = "Screenshot Stitching",
                    subtitle = "Combine multiple vertical captures into one image",
                    icon = Icons.Default.Layers,
                    activeTheme = activeTheme,
                    onClick = onOpenCombineScreenshots
                )
            }
            item {
                UtilityRowCard(
                    title = "RAW Film Developer",
                    subtitle = "Kelvin white balance, EV & chroma denoise",
                    icon = Icons.Default.Palette,
                    activeTheme = activeTheme,
                    onClick = onOpenRawEditor
                )
            }
            item {
                UtilityRowCard(
                    title = "EXIF Viewer",
                    subtitle = "Inspect camera model, aperture, shutter, ISO & size",
                    icon = Icons.Default.Info,
                    activeTheme = activeTheme,
                    onClick = { showExifPicker = true }
                )
            }
            item {
                UtilityRowCard(
                    title = "EXIF Frame Print",
                    subtitle = "Add a museum border stamped with camera metadata",
                    icon = Icons.Default.Collections,
                    activeTheme = activeTheme,
                    onClick = onOpenExifFrameStudio
                )
            }
            item {
                UtilityRowCard(
                    title = "Side-by-Side Photo Compare",
                    subtitle = "Inspect two images together for sharpness & color",
                    icon = Icons.Default.Collections,
                    activeTheme = activeTheme,
                    onClick = onOpenCompare
                )
            }
            item {
                UtilityRowCard(
                    title = "Watermark Studio",
                    subtitle = "Protect images with custom text watermarks",
                    icon = Icons.Default.Palette,
                    activeTheme = activeTheme,
                    onClick = onOpenWatermark
                )
            }

            item {
                SectionLabel("PRIVACY & RECOVERY", activeTheme)
            }

            item {
                UtilityRowCard(
                    title = "Private PIN Vault",
                    subtitle = "$vaultPhotosCount protected photos • PBKDF2 secured",
                    icon = Icons.Default.Lock,
                    activeTheme = activeTheme,
                    onClick = onOpenVault
                )
            }
            item {
                UtilityRowCard(
                    title = "Recycle Bin & Recovery",
                    subtitle = "$trashedPhotosCount items waiting for restore or cleanup",
                    icon = Icons.Default.DeleteSweep,
                    activeTheme = activeTheme,
                    onClick = onOpenRecycleBin
                )
            }
        }
    }

    if (showExifPicker) {
        StudioPhotoPickerSheet(
            photos = photos,
            selectedIds = emptySet(),
            isMultiSelect = false,
            title = "Select Photo to Inspect EXIF",
            onDismiss = { showExifPicker = false },
            onSelectSinglePhoto = { chosen ->
                inspectedPhoto = chosen
                showExifPicker = false
            }
        )
    }

    inspectedPhoto?.let { p ->
        AlertDialog(
            onDismissRequest = { inspectedPhoto = null },
            containerColor = activeTheme.surface,
            title = { Text(p.title, fontWeight = FontWeight.Bold, color = activeTheme.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Camera: ${p.cameraModel}", style = MaterialTheme.typography.bodySmall, color = activeTheme.textPrimary)
                    Text("Exposure: ${p.exifSummary}", style = MaterialTheme.typography.bodySmall, color = activeTheme.textSecondary)
                    Text("Resolution: ${p.resolutionText} (${p.megapixels})", style = MaterialTheme.typography.bodySmall, color = activeTheme.textSecondary)
                    Text("Size: ${p.formattedSize} • ${p.mimeType}", style = MaterialTheme.typography.bodySmall, color = activeTheme.textSecondary)
                    Text("Captured: ${p.fullTimestampText}", style = MaterialTheme.typography.bodySmall, color = activeTheme.textSecondary)
                    Text("Album: ${p.albumName}", style = MaterialTheme.typography.bodySmall, color = activeTheme.textSecondary)
                    HorizontalDivider(color = activeTheme.borderStroke)
                    Text("Path: ${p.filePath}", style = MaterialTheme.typography.labelSmall, color = activeTheme.textSecondary)
                }
            },
            confirmButton = {
                Button(onClick = { inspectedPhoto = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun StatBlock(label: String, value: String, theme: CompleteUiThemeSpec) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = theme.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun SectionLabel(text: String, theme: CompleteUiThemeSpec) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = theme.primaryAccent,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun UtilityRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    activeTheme: CompleteUiThemeSpec,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = activeTheme.surface,
        border = BorderStroke(1.dp, activeTheme.borderStroke),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(activeTheme.primaryAccent.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = activeTheme.primaryAccent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = activeTheme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = activeTheme.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
