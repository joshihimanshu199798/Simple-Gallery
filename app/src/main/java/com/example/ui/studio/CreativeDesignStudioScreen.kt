package com.example.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CreativeProjectTypes
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.ui.theme.CompleteUiThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DesignTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val aspectRatio: Float,
    val outWidth: Int,
    val outHeight: Int,
    val defaultHeadline: String,
    val defaultCaption: String,
    val defaultBgHex: String,
    val openCollageWorkspace: Boolean = false
) {
    COLLAGE_MAKER("collage_maker", "Collage Maker", "Multi-photo grids & bento", 1f, 1440, 1440, "", "", "#141418", openCollageWorkspace = true),
    FREESTYLE_COLLAGE("freestyle", "Freestyle Collage", "Layered scrapbook mat", 0.8f, 1200, 1500, "Weekend Notes", "Captured on film", "#F5F0E8"),
    GRID_COLLAGE("grid_collage", "Grid Collage", "Crisp balanced mosaic", 1f, 1440, 1440, "Collection", "Curated moments", "#111115", openCollageWorkspace = true),
    MAGAZINE_LAYOUT("magazine", "Magazine Layout", "Editorial cover typography", 0.75f, 1200, 1600, "ISSUE 01", "Light, shadow & stillness", "#FAF8F5"),
    INSTAGRAM_STORY("story", "Instagram Story", "9:16 full vertical canvas", 9f / 16f, 1080, 1920, "Golden Hour", "Tap to view story", "#18181D"),
    SOCIAL_POST("social_post", "Social Post", "4:5 feed-ready showcase", 4f / 5f, 1080, 1350, "Studio Cut", "Shot today", "#FFFFFF"),
    POSTER("poster", "Poster", "Bold gallery print frame", 2f / 3f, 1200, 1800, "EXHIBITION", "Limited archival edition", "#1A1625"),
    GREETING_CARD("greeting", "Greeting Card", "Warm keepsake message", 4f / 5f, 1200, 1500, "With Warmth", "Wishing you bright days ahead", "#F7EDE2"),
    BIRTHDAY_DESIGN("birthday", "Birthday Design", "Celebration card & badge", 4f / 5f, 1200, 1500, "Happy Birthday", "Here's to another great year", "#2B2152"),
    PHOTO_FRAMES("photo_frames", "Photo Frames", "Gallery mat & EXIF stamp", 4f / 5f, 1200, 1500, "", "", "#FAF8F5"),
    STICKER_STUDIO("stickers", "Sticker Studio", "Add playful stamps & tags", 1f, 1200, 1200, "VIBE", "Creative Lab edition", "#18181D"),
    TEXT_DESIGNER("text_designer", "Text Designer", "Editorial type on photo", 4f / 5f, 1200, 1500, "Create Daily", "Minimal typography poster", "#0F0F12"),
    WALLPAPER_MAKER("wallpaper", "Wallpaper Maker", "Crisp phone lock screen", 9f / 16f, 1080, 1920, "", "", "#0F0F12"),
    PHOTO_MOSAIC("mosaic", "Photo Mosaic", "Rhythmic multi-frame wall", 1f, 1440, 1440, "", "", "#141418", openCollageWorkspace = true),
    MOOD_BOARD("mood_board", "Mood Board", "Palette & visual curation", 4f / 5f, 1200, 1500, "MOOD BOARD", "Color • Light • Texture", "#ECE6DC"),
    PHOTO_BOOK("photo_book", "Photo Book", "Printable album spread", 4f / 3f, 1600, 1200, "Chapter One", "Memories from the archive", "#FAF8F5")
}

private val DESIGN_BG_SWATCHES = listOf(
    "#0F0F12", "#18181D", "#2B2152", "#6C4EFF",
    "#FAF8F5", "#F3ECE1", "#FFFFFF", "#2B3A35", "#5C3A2E"
)

private val DESIGN_STICKERS = listOf("✨", "★", "♡", "◉", "FILM", "NEW", "2026", "RAW")

private data class DesignSnapshot(
    val headline: String,
    val caption: String,
    val bgHex: String,
    val fontIndex: Int,
    val paddingRatio: Float,
    val cornerRadius: Float,
    val stampExif: Boolean,
    val stickerText: String
)

/**
 * Studio 2.0 — Create Design Studio.
 * Houses all 16 creative design templates with live canvas editing, typography,
 * background color swatches, EXIF stamps, stickers, undo/redo, and real bitmap export.
 */
@Composable
fun CreativeDesignStudioScreen(
    photos: List<PhotoEntity>,
    initialPhoto: PhotoEntity?,
    activeTheme: CompleteUiThemeSpec,
    onLaunchCollageWorkspace: () -> Unit,
    onPickFromDevice: () -> Unit,
    onSaveCreationBitmap: (
        bitmap: Bitmap,
        title: String,
        albumName: String,
        filePrefix: String,
        projectType: String,
        toolName: String,
        sourcePhotoPath: String,
        recipeJson: String,
        mimeType: String
    ) -> Unit,
    onWorkspaceActiveChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTemplate by remember { mutableStateOf<DesignTemplate?>(null) }
    var targetPhoto by remember(initialPhoto, photos) {
        mutableStateOf(initialPhoto ?: photos.firstOrNull { !it.isVideo })
    }
    var showPhotoPicker by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    var headline by remember(activeTemplate) { mutableStateOf(activeTemplate?.defaultHeadline.orEmpty()) }
    var caption by remember(activeTemplate) { mutableStateOf(activeTemplate?.defaultCaption.orEmpty()) }
    var bgHex by remember(activeTemplate) { mutableStateOf(activeTemplate?.defaultBgHex ?: "#18181D") }
    var fontIndex by remember { mutableIntStateOf(0) }
    var paddingRatio by remember { mutableFloatStateOf(0.08f) }
    var cornerRadiusDp by remember { mutableFloatStateOf(16f) }
    var stampExif by remember(activeTemplate) {
        mutableStateOf(activeTemplate == DesignTemplate.PHOTO_FRAMES)
    }
    var stickerText by remember { mutableStateOf("") }

    val undoStack = remember(activeTemplate) { mutableStateListOf<DesignSnapshot>() }
    val redoStack = remember(activeTemplate) { mutableStateListOf<DesignSnapshot>() }

    fun snapshot() = DesignSnapshot(headline, caption, bgHex, fontIndex, paddingRatio, cornerRadiusDp, stampExif, stickerText)
    fun pushUndo() {
        undoStack.add(snapshot())
        if (undoStack.size > 20) undoStack.removeAt(0)
        redoStack.clear()
    }
    fun applySnap(s: DesignSnapshot) {
        headline = s.headline
        caption = s.caption
        bgHex = s.bgHex
        fontIndex = s.fontIndex
        paddingRatio = s.paddingRatio
        cornerRadiusDp = s.cornerRadius
        stampExif = s.stampExif
        stickerText = s.stickerText
    }

    LaunchedEffect(activeTemplate) {
        onWorkspaceActiveChanged(activeTemplate != null)
    }

    BackHandler {
        if (activeTemplate != null) activeTemplate = null else onBack()
    }

    val bgColor = remember(bgHex) {
        runCatching { Color(android.graphics.Color.parseColor(bgHex)) }.getOrDefault(Color(0xFF18181D))
    }
    val isLightBg = remember(bgColor) {
        (bgColor.red * 0.299f + bgColor.green * 0.587f + bgColor.blue * 0.114f) > 0.6f
    }
    val inkColor = if (isLightBg) Color(0xFF17171B) else Color.White
    val chosenFontFamily = when (fontIndex) {
        1 -> FontFamily.Serif
        2 -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(activeTheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = { if (activeTemplate != null) activeTemplate = null else onBack() },
                    modifier = Modifier.testTag("create_design_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = activeTheme.textPrimary)
                }
                Column {
                    Text(
                        text = activeTemplate?.title ?: "Create Design",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = activeTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (activeTemplate != null) "Customize text, frame, stickers & export" else "16 editorial templates, collages & frames",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeTheme.textSecondary
                    )
                }
            }
            if (activeTemplate != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(snapshot())
                                applySnap(undoStack.removeAt(undoStack.lastIndex))
                            }
                        },
                        enabled = undoStack.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Undo",
                            tint = if (undoStack.isNotEmpty()) activeTheme.textPrimary else activeTheme.textSecondary.copy(alpha = 0.35f)
                        )
                    }
                    OutlinedButton(
                        onClick = { showPhotoPicker = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo")
                    }
                }
            }
        }

        AnimatedContent(
            targetState = activeTemplate,
            label = "create_design_transition"
        ) { template ->
            if (template == null) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(DesignTemplate.entries, key = { it.id }) { item ->
                        val cardColor = runCatching {
                            Color(android.graphics.Color.parseColor(item.defaultBgHex))
                        }.getOrDefault(activeTheme.surface)
                        val lightCard = (cardColor.red * 0.299f + cardColor.green * 0.587f + cardColor.blue * 0.114f) > 0.6f
                        val iconTint = if (lightCard) Color(0xFF1A1A1F) else Color.White

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = activeTheme.surface,
                            border = BorderStroke(1.dp, activeTheme.borderStroke),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable {
                                    if (item.openCollageWorkspace) {
                                        onLaunchCollageWorkspace()
                                    } else {
                                        activeTemplate = item
                                    }
                                }
                                .testTag("design_template_${item.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(cardColor, RoundedCornerShape(10.dp))
                                            .border(1.dp, activeTheme.borderStroke, RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                item.openCollageWorkspace -> Icons.Default.Collections
                                                item == DesignTemplate.STICKER_STUDIO -> Icons.Default.Brush
                                                else -> Icons.Default.Palette
                                            },
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = activeTheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "${item.outWidth}×${item.outHeight}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = activeTheme.textSecondary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = activeTheme.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Live Editable Design Canvas
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Preview Canvas
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = bgColor,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(template.aspectRatio.coerceIn(0.62f, 1.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding((paddingRatio * 220f).dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (headline.isNotBlank()) {
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = chosenFontFamily,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = inkColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(cornerRadiusDp.dp))
                                    .background(Color.Black.copy(alpha = 0.14f))
                                    .clickable { showPhotoPicker = true },
                                contentAlignment = Alignment.Center
                            ) {
                                val photo = targetPhoto
                                if (photo != null) {
                                    val req = remember(photo.id, photo.filePath) {
                                        PhotoImageProcessor.buildThumbnailRequest(context, photo.filePath, 900, 900)
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = photo.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text("Tap to choose photo", color = inkColor)
                                }

                                if (stickerText.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = activeTheme.primaryAccent,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = stickerText,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = activeTheme.onPrimaryAccent,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            val footerLine = buildString {
                                if (caption.isNotBlank()) append(caption)
                                if (stampExif && targetPhoto != null) {
                                    if (isNotEmpty()) append("\n")
                                    append("${targetPhoto!!.cameraModel}  •  ${targetPhoto!!.exifSummary}")
                                }
                            }
                            if (footerLine.isNotBlank()) {
                                Text(
                                    text = footerLine,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = if (stampExif) FontFamily.Monospace else chosenFontFamily,
                                        lineHeight = 16.sp
                                    ),
                                    color = inkColor.copy(alpha = 0.80f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            }
                        }
                    }

                    // Background Color Swatches
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(DESIGN_BG_SWATCHES) { hex ->
                            val swColor = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Black)
                            val selected = bgHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(swColor)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) activeTheme.primaryAccent else activeTheme.borderStroke,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        pushUndo()
                                        bgHex = hex
                                    }
                            )
                        }
                    }

                    // Text Controls
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = headline,
                                onValueChange = {
                                    pushUndo()
                                    headline = it
                                },
                                label = { Text("Headline") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = caption,
                                onValueChange = {
                                    pushUndo()
                                    caption = it
                                },
                                label = { Text("Caption / Subtitle") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Sans", "Serif", "Mono").forEachIndexed { idx, label ->
                                    val selected = fontIndex == idx
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                pushUndo()
                                                fontIndex = idx
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Stamp Camera EXIF Metadata", style = MaterialTheme.typography.labelLarge, color = activeTheme.textPrimary)
                                Switch(checked = stampExif, onCheckedChange = { pushUndo(); stampExif = it })
                            }
                        }
                    }

                    // Stickers & Sliders
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Stickers & Stamps", style = MaterialTheme.typography.labelLarge, color = activeTheme.textPrimary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (stickerText.isEmpty()) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable { pushUndo(); stickerText = "" }
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                "None",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (stickerText.isEmpty()) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                            )
                                        }
                                    }
                                }
                                items(DESIGN_STICKERS) { st ->
                                    val selected = stickerText == st
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable { pushUndo(); stickerText = st }
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                st,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            PremiumStudioSlider(
                                value = paddingRatio,
                                onValueChange = { paddingRatio = it },
                                valueRange = 0.02f..0.16f,
                                label = "Mat Frame Margin",
                                valueText = "${(paddingRatio * 100).toInt()}%"
                            )
                            PremiumStudioSlider(
                                value = cornerRadiusDp,
                                onValueChange = { cornerRadiusDp = it },
                                valueRange = 0f..40f,
                                label = "Photo Corner Radius",
                                valueText = "${cornerRadiusDp.toInt()} dp"
                            )
                        }
                    }

                    // Export Button
                    Button(
                        onClick = {
                            val photo = targetPhoto ?: return@Button
                            scope.launch {
                                isExporting = true
                                val exported = renderDesignBitmap(
                                    context = context,
                                    photo = photo,
                                    template = template,
                                    headline = headline,
                                    caption = caption,
                                    bgColorArgb = bgColor.toArgb(),
                                    isLightBg = isLightBg,
                                    fontIndex = fontIndex,
                                    paddingRatio = paddingRatio,
                                    cornerRadiusPx = cornerRadiusDp * 2.5f,
                                    stampExif = stampExif,
                                    stickerText = stickerText,
                                    accentArgb = activeTheme.primaryAccent.toArgb()
                                )
                                isExporting = false
                                if (exported != null) {
                                    onSaveCreationBitmap(
                                        exported,
                                        "${photo.title} • ${template.title}",
                                        "Creative Designs",
                                        "DESIGN_${template.id.uppercase()}",
                                        CreativeProjectTypes.DESIGN,
                                        template.title,
                                        photo.filePath,
                                        "{\"template\":\"${template.id}\",\"bg\":\"$bgHex\",\"headline\":\"${headline.replace("\"", "")}\"}",
                                        "image/jpeg"
                                    )
                                }
                            }
                        },
                        enabled = targetPhoto != null && !isExporting,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeTheme.primaryAccent,
                            contentColor = activeTheme.onPrimaryAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("create_design_export_button")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                color = activeTheme.onPrimaryAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isExporting) "Rendering Design..." else "Export Design to Gallery",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }

    if (showPhotoPicker) {
        StudioPhotoPickerSheet(
            photos = photos,
            selectedIds = setOfNotNull(targetPhoto?.id),
            isMultiSelect = false,
            title = "Select Photo for Design",
            onDismiss = { showPhotoPicker = false },
            onSelectSinglePhoto = { chosen ->
                targetPhoto = chosen
                showPhotoPicker = false
            },
            onPickFromDevice = {
                showPhotoPicker = false
                onPickFromDevice()
            }
        )
    }
}

private suspend fun renderDesignBitmap(
    context: Context,
    photo: PhotoEntity,
    template: DesignTemplate,
    headline: String,
    caption: String,
    bgColorArgb: Int,
    isLightBg: Boolean,
    fontIndex: Int,
    paddingRatio: Float,
    cornerRadiusPx: Float,
    stampExif: Boolean,
    stickerText: String,
    accentArgb: Int
): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val w = template.outWidth
        val h = template.outHeight
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(bgColorArgb)

        val pad = w * paddingRatio
        val topSpace = if (headline.isNotBlank()) h * 0.10f else 0f
        val hasFooter = caption.isNotBlank() || stampExif
        val bottomSpace = if (hasFooter) h * 0.11f else 0f

        val photoRect = RectF(pad, pad + topSpace, w - pad, h - pad - bottomSpace)
        val src = PhotoImageProcessor.decodeEditableBitmap(context, photo.filePath, maxDimension = 2048) ?: return@withContext null

        val clipPath = Path().apply {
            addRoundRect(photoRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Center-crop source bitmap into photoRect
        val scale = maxOf(photoRect.width() / src.width, photoRect.height() / src.height)
        val drawW = src.width * scale
        val drawH = src.height * scale
        val dx = photoRect.centerX() - drawW / 2f
        val dy = photoRect.centerY() - drawH / 2f
        canvas.drawBitmap(src, null, RectF(dx, dy, dx + drawW, dy + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
        src.recycle()

        val inkArgb = if (isLightBg) android.graphics.Color.parseColor("#17171B") else android.graphics.Color.WHITE
        val typeface = when (fontIndex) {
            1 -> Typeface.SERIF
            2 -> Typeface.MONOSPACE
            else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        if (headline.isNotBlank()) {
            val hPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkArgb
                textSize = w * 0.056f
                textAlign = Paint.Align.CENTER
                this.typeface = typeface
            }
            canvas.drawText(headline, w / 2f, pad + topSpace * 0.56f, hPaint)
        }

        if (hasFooter) {
            val fPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkArgb
                alpha = 205
                textSize = w * 0.025f
                textAlign = Paint.Align.CENTER
                this.typeface = if (stampExif) Typeface.MONOSPACE else Typeface.SANS_SERIF
            }
            val startY = h - pad - bottomSpace * 0.52f
            if (caption.isNotBlank()) {
                canvas.drawText(caption, w / 2f, startY, fPaint)
            }
            if (stampExif) {
                canvas.drawText(
                    "${photo.cameraModel}  •  ${photo.exifSummary}",
                    w / 2f,
                    if (caption.isNotBlank()) startY + w * 0.036f else startY + w * 0.01f,
                    fPaint
                )
            }
        }

        if (stickerText.isNotBlank()) {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentArgb }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = w * 0.034f
                textAlign = Paint.Align.CENTER
                this.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val tw = textPaint.measureText(stickerText)
            val bx1 = photoRect.right - 28f
            val bx0 = bx1 - tw - 56f
            val by0 = photoRect.top + 28f
            val by1 = by0 + w * 0.068f
            canvas.drawRoundRect(RectF(bx0, by0, bx1, by1), 999f, 999f, badgePaint)
            canvas.drawText(stickerText, (bx0 + bx1) / 2f, (by0 + by1) / 2f + w * 0.012f, textPaint)
        }

        out
    } catch (_: Exception) {
        null
    }
}
