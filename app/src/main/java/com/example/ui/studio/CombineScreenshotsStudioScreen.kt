package com.example.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.data.PrefetchGridThumbnails
import com.example.ui.components.SplitComparisonSlider
import com.example.ui.theme.CompleteUiThemeSpec
import kotlin.math.roundToInt

private enum class CombineSourceFilter {
    SCREENSHOTS,
    ALL_PHOTOS
}

private enum class PreviewDisplayMode {
    COMBINED,
    COMPARE_SPLIT
}

private fun PhotoEntity.isScreenshotCandidate(): Boolean {
    return albumName.contains("screenshot", ignoreCase = true) ||
        title.contains("screenshot", ignoreCase = true) ||
        filePath.contains("screenshot", ignoreCase = true) ||
        tags.contains("screenshot", ignoreCase = true)
}

/**
 * Sole core Studio workflow: Combine Screenshots.
 *
 * Features:
 * - Defaults to the Screenshots feed with instant switch to All Photos or Device Photo Picker.
 * - Multi-select 2+ screenshots with numbered order badges, move up/down reorder, and per-item remove.
 * - Live off-main-thread stitched preview + zero-freeze touch Before/After Split Comparison toggle.
 * - Layout mode toggle (Vertical Stitch, Horizontal Stitch, Grid), spacing slider, and alignment options.
 * - Virtualized 3-column thumbnail grid with small 200px thumbnails and overscan prefetching.
 */
@Composable
fun CombineScreenshotsStudioScreen(
    photos: List<PhotoEntity>,
    activeTheme: CompleteUiThemeSpec,
    preselectedPhotoId: Long? = null,
    isExporting: Boolean = false,
    onConsumePreselectedPhoto: () -> Unit = {},
    onPickFromDevice: () -> Unit,
    onSaveCombinedCopy: (
        selectedPhotos: List<PhotoEntity>,
        config: StitchConfig
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gridState = rememberLazyGridState()

    val nonVideoPhotos = remember(photos) {
        photos.filter { !it.isVideo }
    }
    val screenshots = remember(nonVideoPhotos) {
        nonVideoPhotos.filter { it.isScreenshotCandidate() }
    }

    var sourceFilter by remember(screenshots.isEmpty()) {
        mutableStateOf(
            if (screenshots.isNotEmpty()) CombineSourceFilter.SCREENSHOTS
            else CombineSourceFilter.ALL_PHOTOS
        )
    }

    val displayedPhotos = remember(sourceFilter, screenshots, nonVideoPhotos) {
        when (sourceFilter) {
            CombineSourceFilter.SCREENSHOTS -> screenshots
            CombineSourceFilter.ALL_PHOTOS -> nonVideoPhotos
        }
    }

    // Ordered list of selected photo IDs for stitching
    val selectedIds = remember { mutableStateListOf<Long>() }

    // Honor any photo routed from Photos/Lightbox into Combine Screenshots
    LaunchedEffect(preselectedPhotoId) {
        if (preselectedPhotoId != null) {
            if (!selectedIds.contains(preselectedPhotoId)) {
                selectedIds.add(0, preselectedPhotoId)
            }
            val targetPhoto = nonVideoPhotos.firstOrNull { it.id == preselectedPhotoId }
            if (targetPhoto != null && !targetPhoto.isScreenshotCandidate()) {
                sourceFilter = CombineSourceFilter.ALL_PHOTOS
            }
            onConsumePreselectedPhoto()
        }
    }

    // Remove deleted IDs automatically if library changes
    LaunchedEffect(nonVideoPhotos) {
        val validIds = nonVideoPhotos.map { it.id }.toHashSet()
        selectedIds.removeAll { it !in validIds }
    }

    val selectedPhotos = remember(selectedIds.toList(), nonVideoPhotos) {
        val lookup = nonVideoPhotos.associateBy { it.id }
        selectedIds.mapNotNull { lookup[it] }
    }

    var layoutMode by remember { mutableStateOf(StitchLayoutMode.VERTICAL) }
    var spacingPx by remember { mutableIntStateOf(12) }
    var alignment by remember { mutableStateOf(StitchAlignment.FIT) }
    var previewDisplayMode by remember { mutableStateOf(PreviewDisplayMode.COMBINED) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }

    val stitchConfig = remember(layoutMode, spacingPx, alignment) {
        StitchConfig(
            layoutMode = layoutMode,
            spacingPx = spacingPx,
            alignment = alignment,
            backgroundColorInt = 0xFF0E0E10.toInt()
        )
    }

    // Off-main-thread live preview rendering
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingPreview by remember { mutableStateOf(false) }

    val selectedPathsKey = remember(selectedPhotos) {
        selectedPhotos.map { it.filePath }
    }

    LaunchedEffect(selectedPathsKey, stitchConfig) {
        if (selectedPathsKey.size < 2) {
            previewBitmap = null
            isRenderingPreview = false
            return@LaunchedEffect
        }
        isRenderingPreview = true
        val rendered = ScreenshotStitchEngine.renderPreviewBitmap(
            context = context,
            photoPaths = selectedPathsKey,
            config = stitchConfig
        )
        previewBitmap = rendered
        isRenderingPreview = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap = null
        }
    }

    // Overscan prefetching for the 3-column thumbnail grid (cancels out-of-view requests)
    val displayedPaths = remember(displayedPhotos) { displayedPhotos.map { it.filePath } }
    val headerSpanItemCount = if (selectedPhotos.isNotEmpty()) 5 else 4
    PrefetchGridThumbnails(
        gridState = gridState,
        photoPaths = displayedPaths,
        thumbSizePx = 200,
        headerItemOffset = headerSpanItemCount,
        overscanCount = 18
    )

    val cardBg = activeTheme.surface
    val borderCol = activeTheme.borderStroke
    val accent = activeTheme.primaryAccent
    val emerald = Color(0xFF22C55E)

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        activeTheme.background,
                        activeTheme.backgroundSecondary
                    )
                )
            )
            .navigationBarsPadding()
            .testTag("combine_screenshots_studio_screen"),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 6.dp,
            bottom = 148.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Top Studio Header + Save Copy CTA
        item(key = "studio_combine_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Combine Screenshots",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = activeTheme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = emerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, emerald.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(emerald)
                                )
                                Text(
                                    text = "Ready",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = emerald
                                )
                            }
                        }
                    }

                    Text(
                        text = "${screenshots.size} Screenshots · ${selectedPhotos.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = activeTheme.textSecondary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        if (selectedPhotos.size >= 2 && !isExporting) {
                            onSaveCombinedCopy(selectedPhotos, stitchConfig)
                        }
                    },
                    enabled = selectedPhotos.size >= 2 && !isExporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.White,
                        disabledContainerColor = activeTheme.surfaceVariant,
                        disabledContentColor = activeTheme.textSecondary.copy(alpha = 0.55f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("combine_save_copy_button")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Saving…",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Save Copy",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // 2. Live Preview & Touch-Safe Split Comparison Card
        item(key = "studio_combine_preview", span = { GridItemSpan(maxLineSpan) }) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderCol),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("combine_live_preview_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Live Preview",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = activeTheme.textPrimary
                            )
                            if (selectedPhotos.size >= 2) {
                                Text(
                                    text = "· ${layoutMode.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.textSecondary
                                )
                            }
                        }

                        if (selectedPhotos.size >= 2) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PreviewModeChip(
                                    label = "Preview",
                                    selected = previewDisplayMode == PreviewDisplayMode.COMBINED,
                                    accent = accent,
                                    surfaceVariant = activeTheme.surfaceVariant,
                                    textPrimary = activeTheme.textPrimary,
                                    textSecondary = activeTheme.textSecondary,
                                    onClick = { previewDisplayMode = PreviewDisplayMode.COMBINED },
                                    tag = "combine_mode_preview_chip"
                                )
                                PreviewModeChip(
                                    label = "Compare",
                                    selected = previewDisplayMode == PreviewDisplayMode.COMPARE_SPLIT,
                                    accent = accent,
                                    surfaceVariant = activeTheme.surfaceVariant,
                                    textPrimary = activeTheme.textPrimary,
                                    textSecondary = activeTheme.textSecondary,
                                    onClick = { previewDisplayMode = PreviewDisplayMode.COMPARE_SPLIT },
                                    tag = "combine_mode_compare_chip"
                                )
                            }
                        }
                    }

                    if (selectedPhotos.size < 2) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(activeTheme.background)
                                .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = if (selectedPhotos.isEmpty()) {
                                        "Select 2 or more screenshots below"
                                    } else {
                                        "1 selected — tap at least 1 more to stitch"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = activeTheme.textPrimary
                                )
                                Text(
                                    text = "Stitch vertically, horizontally, or in a grid and save a crisp copy",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.textSecondary
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(activeTheme.background)
                                .border(1.dp, borderCol, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = previewBitmap
                            if (bmp != null && !bmp.isRecycled) {
                                if (previewDisplayMode == PreviewDisplayMode.COMPARE_SPLIT) {
                                    val firstShot = selectedPhotos.first()
                                    val firstShotReq = remember(firstShot.id, firstShot.filePath) {
                                        PhotoImageProcessor.buildPreviewRequest(context, firstShot.filePath, 1080)
                                    }
                                    SplitComparisonSlider(
                                        splitFraction = splitFraction,
                                        onSplitFractionChange = { splitFraction = it },
                                        leftLabel = "ORIGINAL #1",
                                        rightLabel = "COMBINED",
                                        accentColor = accent,
                                        modifier = Modifier.fillMaxSize(),
                                        leftContent = {
                                            AsyncImage(
                                                model = firstShotReq,
                                                contentDescription = "Original first screenshot",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(activeTheme.background)
                                            )
                                        },
                                        rightContent = {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Combined screenshot preview",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(activeTheme.background)
                                            )
                                        }
                                    )
                                } else {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Live combined screenshot preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp)
                                    )
                                }
                            } else {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            if (isRenderingPreview && bmp != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xCC0E0E10),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = accent,
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Updating…",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Selected Order Queue (Move Up / Down / Remove per item)
        if (selectedPhotos.isNotEmpty()) {
            item(key = "studio_combine_queue", span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("combine_selected_queue_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Selected Order (${selectedPhotos.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = activeTheme.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = activeTheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { selectedIds.clear() }
                                    .testTag("combine_clear_selection_button")
                            ) {
                                Text(
                                    text = "Clear All",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = activeTheme.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        selectedPhotos.forEachIndexed { index, item ->
                            val thumbReq = remember(item.id, item.filePath) {
                                PhotoImageProcessor.buildThumbnailRequest(context, item.filePath, 160, 160)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = activeTheme.background,
                                border = BorderStroke(1.dp, borderCol),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("combine_queue_item_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = accent,
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.sp
                                                ),
                                                color = Color.White
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(activeTheme.surfaceVariant)
                                    ) {
                                        AsyncImage(
                                            model = thumbReq,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = activeTheme.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.resolutionText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = activeTheme.textSecondary,
                                            maxLines = 1
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val moved = selectedIds.removeAt(index)
                                                selectedIds.add(index - 1, moved)
                                            }
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("combine_move_up_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Move up",
                                            tint = if (index > 0) activeTheme.textPrimary else activeTheme.textSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (index < selectedIds.lastIndex) {
                                                val moved = selectedIds.removeAt(index)
                                                selectedIds.add(index + 1, moved)
                                            }
                                        },
                                        enabled = index < selectedIds.lastIndex,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("combine_move_down_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Move down",
                                            tint = if (index < selectedIds.lastIndex) activeTheme.textPrimary else activeTheme.textSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { selectedIds.remove(item.id) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("combine_remove_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove screenshot",
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Layout, Spacing & Alignment Controls Card
        item(key = "studio_combine_controls", span = { GridItemSpan(maxLineSpan) }) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderCol),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("combine_controls_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Layout mode toggle
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Layout Mode",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = activeTheme.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StitchLayoutMode.entries.forEach { mode ->
                                val isSelected = layoutMode == mode
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) accent else activeTheme.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) accent else borderCol
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { layoutMode = mode }
                                        .testTag("combine_layout_${mode.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = when (mode) {
                                                StitchLayoutMode.VERTICAL -> "Vertical"
                                                StitchLayoutMode.HORIZONTAL -> "Horizontal"
                                                StitchLayoutMode.GRID -> "Grid"
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                            ),
                                            color = if (isSelected) Color.White else activeTheme.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Spacing / Gap Slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Spacing / Gap",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = activeTheme.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${spacingPx}px",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accent
                                )
                                if (spacingPx != 12) {
                                    IconButton(
                                        onClick = { spacingPx = 12 },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Reset spacing",
                                            tint = activeTheme.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Slider(
                            value = spacingPx.toFloat(),
                            onValueChange = { spacingPx = it.roundToInt() },
                            valueRange = 0f..48f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = activeTheme.surfaceVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("combine_spacing_slider")
                        )
                    }

                    // Alignment Option
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Alignment",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = activeTheme.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StitchAlignment.entries.forEach { alignOpt ->
                                val isSelected = alignment == alignOpt
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) accent.copy(alpha = 0.22f) else activeTheme.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) accent else borderCol
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { alignment = alignOpt }
                                        .testTag("combine_align_${alignOpt.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = alignOpt.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) accent else activeTheme.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Source Picker Header (Screenshots default | All Photos | Device Picker)
        item(key = "studio_combine_picker_header", span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Screenshots",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = activeTheme.textPrimary
                    )
                    OutlinedButton(
                        onClick = onPickFromDevice,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, borderCol),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("combine_pick_device_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Device",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = activeTheme.textPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceFilterTabChip(
                        label = "Screenshots (${screenshots.size})",
                        selected = sourceFilter == CombineSourceFilter.SCREENSHOTS,
                        accent = accent,
                        surfaceVariant = activeTheme.surfaceVariant,
                        borderCol = borderCol,
                        textPrimary = activeTheme.textPrimary,
                        textSecondary = activeTheme.textSecondary,
                        onClick = { sourceFilter = CombineSourceFilter.SCREENSHOTS },
                        tag = "combine_filter_screenshots",
                        modifier = Modifier.weight(1f)
                    )
                    SourceFilterTabChip(
                        label = "All Photos (${nonVideoPhotos.size})",
                        selected = sourceFilter == CombineSourceFilter.ALL_PHOTOS,
                        accent = accent,
                        surfaceVariant = activeTheme.surfaceVariant,
                        borderCol = borderCol,
                        textPrimary = activeTheme.textPrimary,
                        textSecondary = activeTheme.textSecondary,
                        onClick = { sourceFilter = CombineSourceFilter.ALL_PHOTOS },
                        tag = "combine_filter_all_photos",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Empty state for Screenshots tab
        if (displayedPhotos.isEmpty()) {
            item(key = "studio_combine_empty", span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (sourceFilter == CombineSourceFilter.SCREENSHOTS) {
                                "No screenshots found yet"
                            } else {
                                "No photos available yet"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = activeTheme.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sourceFilter == CombineSourceFilter.SCREENSHOTS && nonVideoPhotos.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { sourceFilter = CombineSourceFilter.ALL_PHOTOS },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, borderCol)
                                ) {
                                    Text("Browse All Photos", color = activeTheme.textPrimary)
                                }
                            }
                            Button(
                                onClick = onPickFromDevice,
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Pick from Device", color = Color.White)
                            }
                        }
                    }
                }
            }
        } else {
            // 6. Fast Virtualized 3-Column Multi-Select Grid (200px thumbnails + fixed 1:1 placeholder)
            items(
                items = displayedPhotos,
                key = { it.id },
                contentType = { "combine_thumb_tile" }
            ) { photo ->
                val selectionIndex = selectedIds.indexOf(photo.id)
                val isSelected = selectionIndex >= 0
                val thumbRequest = remember(photo.id, photo.filePath) {
                    PhotoImageProcessor.buildThumbnailRequest(context, photo.filePath, 200, 200)
                }
                var decodeFailed by remember(photo.id, photo.filePath) { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(activeTheme.surfaceVariant)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) accent else borderCol,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            if (isSelected) {
                                selectedIds.remove(photo.id)
                            } else {
                                selectedIds.add(photo.id)
                            }
                        }
                        .testTag("combine_grid_item_${photo.id}")
                ) {
                    if (photo.filePath.isNotBlank() && !decodeFailed) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = photo.title,
                            contentScale = ContentScale.Crop,
                            onError = { decodeFailed = true },
                            onSuccess = { decodeFailed = false },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = "Preview unavailable",
                                tint = activeTheme.textSecondary.copy(alpha = 0.65f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(accent.copy(alpha = 0.16f))
                        )
                    }

                    // Order selection badge (top-end)
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) accent else Color(0x990E0E10),
                        border = BorderStroke(
                            1.5.dp,
                            if (isSelected) Color.White else Color.White.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSelected) {
                                Text(
                                    text = "${selectionIndex + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewModeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    surfaceVariant: Color,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) accent else surfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = if (selected) Color.White else textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SourceFilterTabChip(
    label: String,
    selected: Boolean,
    accent: Color,
    surfaceVariant: Color,
    borderCol: Color,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else surfaceVariant,
        border = BorderStroke(1.dp, if (selected) accent else borderCol),
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accent else textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
