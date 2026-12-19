package com.example.ui.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.ui.theme.CompleteUiThemeSpec
import com.example.ui.theme.LocalCompleteUiTheme

data class StudioToolSearchEntry(
    val id: String,
    val title: String,
    val category: String,
    val subtitle: String,
    val icon: ImageVector,
    val destination: StudioSubScreen
)

private val STUDIO_TOOL_CATALOG = listOf(
    // AI Magic (15 tools)
    StudioToolSearchEntry("ai_enhance", "AI Photo Enhance", "AI Magic", "Auto levels, contrast & vibrance", Icons.Default.AutoAwesome, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_eraser", "Magic Eraser", "AI Magic", "Brush out unwanted distractions", Icons.Default.Brush, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_obj_remove", "Object Removal", "AI Magic", "Clean region inpainting", Icons.Default.Brush, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_bg_remove", "Background Removal", "AI Magic", "Transparent PNG cutout", Icons.Default.Layers, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_bg_replace", "Background Replacement", "AI Magic", "Studio backdrops & bokeh", Icons.Default.Palette, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_portrait", "AI Portrait Retouch", "AI Magic", "Skin smoothing & warm glow", Icons.Default.AutoAwesome, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_face_restore", "Face Restoration", "AI Magic", "Recover crisp facial detail", Icons.Default.AutoAwesome, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_photo_restore", "Photo Restoration", "AI Magic", "Revive vintage & faded prints", Icons.Default.AutoAwesome, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_upscale", "AI Upscaling", "AI Magic", "2× resolution super-scaling", Icons.Default.Tune, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_unblur", "Photo Unblur", "AI Magic", "Unsharp mask clarity boost", Icons.Default.Tune, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_relight", "AI Relighting", "AI Magic", "Directional key light shaping", Icons.Default.Palette, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_sky", "Sky Replacement", "AI Magic", "Golden hour & twilight skies", Icons.Default.Palette, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_colorize", "B&W Colorization", "AI Magic", "Tonal color restoration", Icons.Default.Palette, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_color_fix", "Smart Color Correction", "AI Magic", "Auto white balance & curve", Icons.Default.Tune, StudioSubScreen.AI_MAGIC),
    StudioToolSearchEntry("ai_art", "AI Photo-to-Art", "AI Magic", "Sketch, oil & watercolor styles", Icons.Default.Brush, StudioSubScreen.AI_MAGIC),
    // Photo Editor
    StudioToolSearchEntry("ed_light", "Light & Tone", "Photo Editor", "Exposure, highlights, shadows", Icons.Default.Tune, StudioSubScreen.PHOTO_EDITOR),
    StudioToolSearchEntry("ed_color", "Color, HSL & Curves", "Photo Editor", "Color grading & white balance", Icons.Default.Palette, StudioSubScreen.PHOTO_EDITOR),
    StudioToolSearchEntry("ed_geometry", "Crop & Perspective", "Photo Editor", "Aspect ratios, rotate & flip", Icons.Default.Tune, StudioSubScreen.PHOTO_EDITOR),
    StudioToolSearchEntry("ed_presets", "Film Presets & LUTs", "Photo Editor", "Built-in & custom recipes", Icons.Default.Palette, StudioSubScreen.PHOTO_EDITOR),
    StudioToolSearchEntry("ed_raw", "RAW Film Developer", "Photo Editor", "Kelvin, EV & chroma denoise", Icons.Default.Tune, StudioSubScreen.RAW_EDITOR),
    // Create Design
    StudioToolSearchEntry("des_collage", "Collage Maker", "Create Design", "Grid, bento & freestyle layouts", Icons.Default.Collections, StudioSubScreen.COLLAGE_MAKER),
    StudioToolSearchEntry("des_story", "Instagram Story", "Create Design", "9:16 vertical story canvas", Icons.Default.Palette, StudioSubScreen.CREATE_DESIGN),
    StudioToolSearchEntry("des_poster", "Poster & Magazine", "Create Design", "Editorial typography & mats", Icons.Default.Palette, StudioSubScreen.CREATE_DESIGN),
    StudioToolSearchEntry("des_frame", "Photo Frames & EXIF", "Create Design", "Gallery borders & camera stamp", Icons.Default.Collections, StudioSubScreen.CREATE_DESIGN),
    StudioToolSearchEntry("des_stickers", "Text & Sticker Studio", "Create Design", "Fonts, stickers & layers", Icons.Default.Brush, StudioSubScreen.CREATE_DESIGN),
    // Batch Studio
    StudioToolSearchEntry("bat_filters", "Batch Filters & Color", "Batch Studio", "Apply looks to many photos", Icons.Default.Layers, StudioSubScreen.BATCH_STUDIO),
    StudioToolSearchEntry("bat_resize", "Batch Resize & Convert", "Batch Studio", "Scale, JPEG/WebP/PNG & rename", Icons.Default.Layers, StudioSubScreen.BATCH_STUDIO),
    // My Creations & Utilities
    StudioToolSearchEntry("creations", "My Creations", "My Creations", "Projects, drafts & exports", Icons.Default.PhotoLibrary, StudioSubScreen.MY_CREATIONS),
    StudioToolSearchEntry("util_compress", "Smart Compression", "Smart Utilities", "Shrink heavy files cleanly", Icons.Default.Tune, StudioSubScreen.COMPRESSION_STUDIO),
    StudioToolSearchEntry("util_stitch", "Screenshot Stitching", "Smart Utilities", "Combine vertical captures", Icons.Default.Layers, StudioSubScreen.COMBINE_SCREENSHOTS),
    StudioToolSearchEntry("util_all", "Storage & EXIF Tools", "Smart Utilities", "Duplicates, large files & EXIF", Icons.Default.Settings, StudioSubScreen.SMART_UTILITIES),
    StudioToolSearchEntry("util_vault", "Private Vault", "Security", "PIN-protected hidden photos", Icons.Default.Lock, StudioSubScreen.PRIVATE_VAULT),
    StudioToolSearchEntry("util_trash", "Recycle Bin", "Security", "Restore or clear deleted items", Icons.Default.DeleteSweep, StudioSubScreen.RECYCLE_BIN)
)

/**
 * Studio 2.0 — Creative Lab Home.
 * Completely replaces the old dashboard layout with an editorial hero,
 * 5 focused visual destination tiles, live tool search, and a compact
 * utility bar preserving Smart Utilities, Private Vault, and Recycle Bin.
 */
@Composable
fun StudioHomeScreen(
    photos: List<PhotoEntity>,
    activeTheme: CompleteUiThemeSpec,
    creationsCount: Int = 0,
    vaultPhotosCount: Int = 0,
    trashedPhotosCount: Int = 0,
    onChoosePhoto: () -> Unit,
    onOpenDestination: (StudioSubScreen) -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val heroPhoto = photos.firstOrNull { !it.isVideo }
    val aiCover = photos.getOrNull(1) ?: heroPhoto
    val editorCover = photos.getOrNull(2) ?: heroPhoto
    val designCover = photos.getOrNull(3) ?: heroPhoto
    val batchCover = photos.getOrNull(4) ?: heroPhoto
    val creationsCover = photos.getOrNull(5) ?: heroPhoto

    val filteredTools = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) STUDIO_TOOL_CATALOG
        else STUDIO_TOOL_CATALOG.filter {
            it.title.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(activeTheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Minimal Editorial Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CREATIVE LAB",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.2.sp
                        ),
                        color = activeTheme.primaryAccent
                    )
                    Text(
                        text = "Studio",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.8).sp
                        ),
                        color = activeTheme.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { isSearchOpen = true },
                        modifier = Modifier.testTag("studio_search_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search Studio tools",
                            tint = activeTheme.textPrimary
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("studio_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Open Settings",
                            tint = activeTheme.textPrimary
                        )
                    }
                }
            }

            // 2. Editorial Hero Surface
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = activeTheme.surface,
                border = BorderStroke(1.dp, activeTheme.borderStroke),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .testTag("studio_hero_card")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (heroPhoto != null) {
                        val req = remember(heroPhoto.id, heroPhoto.filePath) {
                            PhotoImageProcessor.buildThumbnailRequest(context, heroPhoto.filePath, 900, 520)
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Black.copy(alpha = 0.62f),
                                            Color.Black.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = if (activeTheme.isLight) {
                                            listOf(Color(0xFF2B234A), Color(0xFF6C4EFF))
                                        } else {
                                            listOf(Color(0xFF18181D), Color(0xFF2B2152))
                                        }
                                    )
                                )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFFD6C9FF),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "STUDIO 2.0",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Create something\nbeautiful.",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 32.sp,
                                    letterSpacing = (-0.5).sp
                                ),
                                color = Color.White
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onChoosePhoto,
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = activeTheme.primaryAccent,
                                        contentColor = activeTheme.onPrimaryAccent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("studio_hero_choose_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Choose Photo",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onOpenDestination(StudioSubScreen.AI_MAGIC) },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.Black.copy(alpha = 0.30f),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("studio_hero_ai_magic_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color(0xFFD6C9FF),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "AI Magic",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. The 5 Core Creative Lab Destinations
            StudioDestinationHeroTile(
                title = "AI MAGIC",
                subtitle = "15 smart enhancement, eraser & restoration tools",
                badgeText = "15 TOOLS",
                icon = Icons.Default.AutoAwesome,
                coverPhoto = aiCover,
                gradientColors = listOf(Color(0xFF3E2C8A), Color(0xFF8B72FF)),
                accentColor = activeTheme.primaryAccent,
                testTag = "studio_dest_ai_magic",
                onClick = { onOpenDestination(StudioSubScreen.AI_MAGIC) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioDestinationGridTile(
                    title = "PHOTO\nEDITOR",
                    subtitle = "Light, color & presets",
                    icon = Icons.Default.Tune,
                    coverPhoto = editorCover,
                    gradientColors = listOf(Color(0xFF1E293B), Color(0xFF475569)),
                    testTag = "studio_dest_photo_editor",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.PHOTO_EDITOR) }
                )
                StudioDestinationGridTile(
                    title = "CREATE\nDESIGN",
                    subtitle = "Templates, frames & text",
                    icon = Icons.Default.Palette,
                    coverPhoto = designCover,
                    gradientColors = listOf(Color(0xFF4C1D4B), Color(0xFF9D4E8C)),
                    testTag = "studio_dest_create_design",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.CREATE_DESIGN) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioDestinationGridTile(
                    title = "BATCH\nSTUDIO",
                    subtitle = "Multi-photo workflows",
                    icon = Icons.Default.Layers,
                    coverPhoto = batchCover,
                    gradientColors = listOf(Color(0xFF0F3D3E), Color(0xFF2B7A78)),
                    testTag = "studio_dest_batch_studio",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.BATCH_STUDIO) }
                )
                StudioDestinationGridTile(
                    title = "MY\nCREATIONS",
                    subtitle = if (creationsCount == 0) "Projects & exports" else "$creationsCount saved items",
                    icon = Icons.Default.Collections,
                    coverPhoto = creationsCover,
                    gradientColors = listOf(Color(0xFF3B281E), Color(0xFF8C5B3C)),
                    testTag = "studio_dest_my_creations",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.MY_CREATIONS) }
                )
            }

            // 4. Minimal Secondary Utility Strip (preserves all utilities, Vault & Trash cleanly)
            HorizontalDivider(
                color = activeTheme.borderStroke.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactLabLinkPill(
                    label = "Utilities",
                    icon = Icons.Default.Tune,
                    activeTheme = activeTheme,
                    testTag = "studio_open_utilities_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.SMART_UTILITIES) }
                )
                CompactLabLinkPill(
                    label = if (vaultPhotosCount > 0) "Vault ($vaultPhotosCount)" else "Vault",
                    icon = Icons.Default.Lock,
                    activeTheme = activeTheme,
                    testTag = "studio_open_vault_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.PRIVATE_VAULT) }
                )
                CompactLabLinkPill(
                    label = if (trashedPhotosCount > 0) "Bin ($trashedPhotosCount)" else "Bin",
                    icon = Icons.Default.DeleteSweep,
                    activeTheme = activeTheme,
                    testTag = "studio_open_trash_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenDestination(StudioSubScreen.RECYCLE_BIN) }
                )
            }
        }

        // Live Tool Search Overlay
        AnimatedVisibility(
            visible = isSearchOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(activeTheme.background.copy(alpha = 0.98f))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = "Search AI tools, templates, editor...",
                                    color = activeTheme.textSecondary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = activeTheme.primaryAccent
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search",
                                            tint = activeTheme.textSecondary
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = activeTheme.primaryAccent,
                                unfocusedBorderColor = activeTheme.borderStroke,
                                focusedTextColor = activeTheme.textPrimary,
                                unfocusedTextColor = activeTheme.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_tool_search_input")
                        )
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                isSearchOpen = false
                            },
                            modifier = Modifier.testTag("studio_tool_search_close")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close tool search",
                                tint = activeTheme.textPrimary
                            )
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 110.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredTools, key = { it.id }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = activeTheme.surface,
                                border = BorderStroke(1.dp, activeTheme.borderStroke),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        isSearchOpen = false
                                        searchQuery = ""
                                        onOpenDestination(entry.destination)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(
                                                activeTheme.primaryAccent.copy(alpha = 0.14f),
                                                RoundedCornerShape(12.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = entry.icon,
                                            contentDescription = null,
                                            tint = activeTheme.primaryAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = activeTheme.textPrimary
                                        )
                                        Text(
                                            text = "${entry.category} • ${entry.subtitle}",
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
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioDestinationHeroTile(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    coverPhoto: PhotoEntity?,
    gradientColors: List<Color>,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (coverPhoto != null) {
                val req = remember(coverPhoto.id, coverPhoto.filePath) {
                    PhotoImageProcessor.buildThumbnailRequest(context, coverPhoto.filePath, 800, 380)
                }
                AsyncImage(
                    model = req,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                gradientColors[0].copy(alpha = if (coverPhoto != null) 0.90f else 1f),
                                gradientColors[1].copy(alpha = if (coverPhoto != null) 0.62f else 0.92f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(accentColor.copy(alpha = 0.30f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.40f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioDestinationGridTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    coverPhoto: PhotoEntity?,
    gradientColors: List<Color>,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier
            .height(152.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (coverPhoto != null) {
                val req = remember(coverPhoto.id, coverPhoto.filePath) {
                    PhotoImageProcessor.buildThumbnailRequest(context, coverPhoto.filePath, 460, 420)
                }
                AsyncImage(
                    model = req,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                gradientColors[0].copy(alpha = if (coverPhoto != null) 0.55f else 1f),
                                gradientColors[1].copy(alpha = if (coverPhoto != null) 0.88f else 0.96f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.White.copy(alpha = 0.20f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 20.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactLabLinkPill(
    label: String,
    icon: ImageVector,
    activeTheme: CompleteUiThemeSpec,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = activeTheme.surface,
        border = BorderStroke(1.dp, activeTheme.borderStroke),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = activeTheme.primaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = activeTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Reusable Full-Library Photo Picker Bottom Sheet for Studio 2.0 Creative Lab.
 * Supports single-photo and multi-photo selection with search, album filter chips,
 * and direct device storage / camera import buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioPhotoPickerSheet(
    photos: List<PhotoEntity>,
    selectedIds: Set<Long>,
    isMultiSelect: Boolean = false,
    maxSelection: Int = 500,
    title: String = "Select Photo",
    onDismiss: () -> Unit,
    onSelectSinglePhoto: (PhotoEntity) -> Unit = {},
    onConfirmMultiSelect: (List<PhotoEntity>) -> Unit = {},
    onPickFromDevice: (() -> Unit)? = null,
    onCaptureCamera: (() -> Unit)? = null
) {
    val theme = LocalCompleteUiTheme.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var selectedAlbumFilter by remember { mutableStateOf("All") }

    val multiSelectedIds = remember(selectedIds) {
        mutableStateListOf<Long>().apply { addAll(selectedIds) }
    }

    val albumFilters = remember(photos) {
        val albums = photos.map { it.albumName }.filter { it.isNotBlank() }.distinct()
        listOf("All", "Favorites") + albums
    }

    val filteredPhotos = remember(photos, searchQuery, selectedAlbumFilter) {
        val q = searchQuery.trim().lowercase()
        photos.filter { photo ->
            val matchesAlbum = when (selectedAlbumFilter) {
                "All" -> true
                "Favorites" -> photo.isFavorite
                else -> photo.albumName.equals(selectedAlbumFilter, ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                photo.title.lowercase().contains(q) ||
                photo.fileName.lowercase().contains(q) ||
                photo.albumName.lowercase().contains(q) ||
                photo.dateHeader.lowercase().contains(q) ||
                photo.tags.lowercase().contains(q)
            matchesAlbum && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = theme.surface,
        contentColor = theme.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp)
                .testTag("studio_photo_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = theme.textPrimary
                    )
                    Text(
                        text = if (isMultiSelect) {
                            "${multiSelectedIds.size} selected • ${filteredPhotos.size} available"
                        } else {
                            "Tap any photo to load in Studio (${filteredPhotos.size} photos)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryAccent
                    )
                }

                if (isMultiSelect) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = theme.surfaceVariant,
                            border = BorderStroke(1.dp, theme.borderStroke),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    multiSelectedIds.clear()
                                    multiSelectedIds.addAll(filteredPhotos.take(maxSelection).map { it.id })
                                }
                        ) {
                            Text(
                                text = "Select All",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = theme.primaryAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = theme.surfaceVariant,
                            border = BorderStroke(1.dp, theme.borderStroke),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { multiSelectedIds.clear() }
                        ) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                } else {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = theme.textPrimary)
                    }
                }
            }

            if (onPickFromDevice != null || onCaptureCamera != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onPickFromDevice != null) {
                        OutlinedButton(
                            onClick = onPickFromDevice,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = theme.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Import from Device",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = theme.textPrimary
                            )
                        }
                    }
                    if (onCaptureCamera != null) {
                        OutlinedButton(
                            onClick = onCaptureCamera,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, theme.borderStroke),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = null,
                                tint = theme.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Camera",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search by name, album, date, or tag...",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = theme.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderStroke,
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(albumFilters, key = { it }) { album ->
                    val isSelected = selectedAlbumFilter == album
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isSelected) theme.primaryAccent else theme.surfaceVariant,
                        border = BorderStroke(1.dp, if (isSelected) theme.primaryAccent else theme.borderStroke),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedAlbumFilter = album }
                    ) {
                        Text(
                            text = album,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) theme.onPrimaryAccent else theme.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(
                    items = filteredPhotos,
                    key = { it.id },
                    contentType = { "studio_picker_thumb" }
                ) { item ->
                    val isSelected = if (isMultiSelect) item.id in multiSelectedIds else item.id in selectedIds
                    val thumbReq = remember(item.id, item.filePath) {
                        PhotoImageProcessor.buildThumbnailRequest(context, item.filePath, 260, 260)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) theme.primaryAccent else theme.borderStroke,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (isMultiSelect) {
                                    if (item.id in multiSelectedIds) multiSelectedIds.remove(item.id)
                                    else if (multiSelectedIds.size < maxSelection) multiSelectedIds.add(item.id)
                                } else {
                                    onSelectSinglePhoto(item)
                                }
                            }
                            .testTag("studio_picker_item_${item.id}")
                    ) {
                        AsyncImage(
                            model = thumbReq,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .background(theme.primaryAccent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = theme.onPrimaryAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isMultiSelect) {
                Button(
                    onClick = {
                        onConfirmMultiSelect(photos.filter { it.id in multiSelectedIds })
                    },
                    enabled = multiSelectedIds.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryAccent,
                        contentColor = theme.onPrimaryAccent
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(bottom = 8.dp)
                        .testTag("studio_picker_confirm_multi_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Use Selected Photos (${multiSelectedIds.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
