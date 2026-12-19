package com.example.ui.studio

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CreativeProjectTypes
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.ui.theme.CompleteUiThemeSpec
import kotlinx.coroutines.launch

/**
 * Studio 2.0 — AI Magic Studio Workspace.
 * Displays all 15 AI tools cleanly, with real on-device pixel engines, interactive
 * draggable before/after split comparison, consent-gated Firebase AI Logic advisor,
 * and honest Blaze-tier generative cloud editing.
 */
@Composable
fun AiMagicStudioScreen(
    photos: List<PhotoEntity>,
    initialPhoto: PhotoEntity?,
    activeTheme: CompleteUiThemeSpec,
    cloudAiConsentEnabled: Boolean,
    onSetCloudAiConsent: (Boolean) -> Unit,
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
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(AiMagicCategory.ALL) }
    var activeTool by remember { mutableStateOf<AiMagicTool?>(null) }
    var targetPhoto by remember(initialPhoto, photos) {
        mutableStateOf(initialPhoto ?: photos.firstOrNull { !it.isVideo })
    }
    var showPhotoPicker by remember { mutableStateOf(false) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var pendingCloudAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Active tool working state
    var sourceBitmap by remember(targetPhoto?.id) { mutableStateOf<Bitmap?>(null) }
    var resultBitmap by remember(activeTool, targetPhoto?.id) { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isCloudProcessing by remember { mutableStateOf(false) }
    var cloudStatusMessage by remember { mutableStateOf<String?>(null) }
    var cloudErrorMessage by remember { mutableStateOf<String?>(null) }
    var cloudPrompt by remember(activeTool) {
        mutableStateOf(activeTool?.cloudPromptHint.orEmpty())
    }
    var cloudRecipe by remember(activeTool, targetPhoto?.id) {
        mutableStateOf<CloudEnhanceRecipe?>(null)
    }
    var intensity by remember(activeTool) { mutableFloatStateOf(0.78f) }
    var styleVariant by remember(activeTool) { mutableIntStateOf(0) }
    var splitPosition by remember { mutableFloatStateOf(0.5f) }

    BackHandler {
        if (activeTool != null) {
            activeTool = null
            cloudErrorMessage = null
            cloudStatusMessage = null
        } else {
            onBack()
        }
    }

    LaunchedEffect(targetPhoto?.filePath, activeTool) {
        val photo = targetPhoto ?: return@LaunchedEffect
        if (activeTool != null) {
            isProcessing = true
            val loaded = CreativeLabAiEngine.loadPreviewBitmap(context, photo.filePath, maxEdge = 1080)
            sourceBitmap = loaded
            if (loaded != null) {
                resultBitmap = CreativeLabAiEngine.applyOnDeviceTool(
                    source = loaded,
                    tool = activeTool!!,
                    intensity = intensity,
                    styleVariant = styleVariant,
                    cloudRecipe = cloudRecipe
                )
            }
            isProcessing = false
        }
    }

    fun rerunLocalTool(newIntensity: Float = intensity, newVariant: Int = styleVariant, recipe: CloudEnhanceRecipe? = cloudRecipe) {
        val src = sourceBitmap ?: return
        val tool = activeTool ?: return
        scope.launch {
            isProcessing = true
            cloudErrorMessage = null
            resultBitmap = CreativeLabAiEngine.applyOnDeviceTool(
                source = src,
                tool = tool,
                intensity = newIntensity,
                styleVariant = newVariant,
                eraseRegion = RectF(0.35f, 0.35f, 0.65f, 0.65f),
                cloudRecipe = recipe
            )
            isProcessing = false
        }
    }

    fun runWithConsent(action: () -> Unit) {
        if (cloudAiConsentEnabled) {
            action()
        } else {
            pendingCloudAction = action
            showConsentDialog = true
        }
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
                    onClick = {
                        if (activeTool != null) {
                            activeTool = null
                            cloudErrorMessage = null
                            cloudStatusMessage = null
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier.testTag("ai_magic_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = activeTheme.textPrimary
                    )
                }
                Column {
                    Text(
                        text = activeTool?.title ?: "AI Magic",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = activeTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (activeTool != null) "Before / After • Drag divider to compare" else "15 on-device & consent-gated cloud tools",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeTheme.textSecondary
                    )
                }
            }
            OutlinedButton(
                onClick = { showPhotoPicker = true },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, activeTheme.borderStroke),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = activeTheme.primaryAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Photo",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = activeTheme.textPrimary
                )
            }
        }

        AnimatedContent(
            targetState = activeTool,
            label = "ai_magic_mode_transition"
        ) { tool ->
            if (tool == null) {
                val filteredTools = remember(selectedCategory) {
                    if (selectedCategory == AiMagicCategory.ALL) AiMagicTool.entries
                    else AiMagicTool.entries.filter { it.category == selectedCategory }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Selected Photo Context Strip
                    if (targetPhoto != null) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = activeTheme.surface,
                            border = BorderStroke(1.dp, activeTheme.borderStroke),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { showPhotoPicker = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val req = remember(targetPhoto!!.id, targetPhoto!!.filePath) {
                                    PhotoImageProcessor.buildThumbnailRequest(context, targetPhoto!!.filePath, 160, 160)
                                }
                                AsyncImage(
                                    model = req,
                                    contentDescription = targetPhoto!!.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = targetPhoto!!.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Tap any AI tool below to transform • Originals kept safe",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Category Filter Pills
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(AiMagicCategory.entries) { cat ->
                            val selected = selectedCategory == cat
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) activeTheme.primaryAccent else activeTheme.surface,
                                border = BorderStroke(1.dp, if (selected) activeTheme.primaryAccent else activeTheme.borderStroke),
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { selectedCategory = cat }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    // 15 AI Tool Cards Grid
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredTools, key = { it.id }) { item ->
                            val icon = when (item.category) {
                                AiMagicCategory.ENHANCE -> Icons.Default.AutoAwesome
                                AiMagicCategory.REMOVE -> Icons.Default.Brush
                                AiMagicCategory.PORTRAIT -> Icons.Default.Tune
                                AiMagicCategory.LIGHT_ART -> Icons.Default.Palette
                                else -> Icons.Default.AutoAwesome
                            }
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = activeTheme.surface,
                                border = BorderStroke(1.dp, activeTheme.borderStroke),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable {
                                        if (targetPhoto == null) {
                                            showPhotoPicker = true
                                        } else {
                                            cloudErrorMessage = null
                                            cloudStatusMessage = null
                                            cloudRecipe = null
                                            activeTool = item
                                        }
                                    }
                                    .testTag("ai_tool_card_${item.id}")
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
                                                .size(36.dp)
                                                .background(
                                                    activeTheme.primaryAccent.copy(alpha = 0.14f),
                                                    RoundedCornerShape(10.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = activeTheme.primaryAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = activeTheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = if (item.supportsCloudGen) "Local + Cloud" else "On-Device",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = activeTheme.textSecondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                                            text = item.shortDescription,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                            color = activeTheme.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Active AI Tool Interactive Workspace
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Draggable Before / After Split Preview
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.92f)
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        splitPosition = (change.position.x / w).coerceIn(0.05f, 0.95f)
                                    }
                                }
                        ) {
                            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                            val src = sourceBitmap
                            val res = resultBitmap

                            if (res != null) {
                                Image(
                                    bitmap = res.asImageBitmap(),
                                    contentDescription = "AI Enhanced Result",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (src != null) {
                                Image(
                                    bitmap = src.asImageBitmap(),
                                    contentDescription = "Original Photo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithContent {
                                            clipRect(right = size.width * splitPosition) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                )
                            }

                            // Divider line & handle
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(2.dp)
                                    .align(Alignment.CenterStart)
                                    .padding(start = 0.dp)
                                    .then(
                                        Modifier
                                    )
                            )
                            val handleOffsetDp = with(LocalDensity.current) { (widthPx * splitPosition).toDp() }
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(start = (handleOffsetDp - 1.dp).coerceAtLeast(0.dp))
                                    .width(2.dp)
                                    .background(Color.White)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = (handleOffsetDp - 16.dp).coerceAtLeast(0.dp))
                                    .size(32.dp)
                                    .background(activeTheme.primaryAccent, CircleShape)
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = "Before/After Handle",
                                    tint = activeTheme.onPrimaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            // Badges
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                                    .align(Alignment.TopCenter),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.Black.copy(alpha = 0.62f)
                                ) {
                                    Text(
                                        text = "BEFORE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = activeTheme.primaryAccent.copy(alpha = 0.90f)
                                ) {
                                    Text(
                                        text = if (isCloudProcessing) "CLOUD AI..." else "AFTER",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.onPrimaryAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (isProcessing || isCloudProcessing) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(color = activeTheme.primaryAccent)
                                        Text(
                                            text = if (isCloudProcessing) "Running Firebase AI Logic (may take 30–60s)..." else "Processing pixels on-device...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Variant Chips (where relevant)
                    val variantLabels = when (tool) {
                        AiMagicTool.BG_REPLACE -> listOf("Aurora", "Sunset", "Midnight", "Gallery")
                        AiMagicTool.AI_RELIGHT -> listOf("Warm Left", "Golden Right", "Cool Top")
                        AiMagicTool.SKY_REPLACE -> listOf("Golden", "Twilight", "Azure")
                        AiMagicTool.BW_COLORIZE -> listOf("Archival", "Kodachrome", "Botanical")
                        AiMagicTool.PHOTO_TO_ART -> listOf("Watercolor", "Ink Sketch", "Posterize")
                        else -> emptyList()
                    }
                    if (variantLabels.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(variantLabels.indices.toList()) { idx ->
                                val selected = styleVariant == idx
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) activeTheme.primaryAccent else activeTheme.surface,
                                    border = BorderStroke(1.dp, if (selected) activeTheme.primaryAccent else activeTheme.borderStroke),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            styleVariant = idx
                                            rerunLocalTool(newVariant = idx)
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = variantLabels[idx],
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Intensity Slider
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PremiumStudioSlider(
                                value = intensity,
                                onValueChange = { intensity = it },
                                valueRange = 0.1f..1f,
                                label = "Effect Strength",
                                valueText = "${(intensity * 100).toInt()}%"
                            )
                            Button(
                                onClick = { rerunLocalTool(newIntensity = intensity) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = activeTheme.surfaceVariant,
                                    contentColor = activeTheme.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Re-apply On-Device Engine")
                            }
                        }
                    }

                    // Consent-Gated Cloud AI Section (Firebase AI Logic)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.primaryAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Cloud AI Assistant",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.textPrimary
                                    )
                                    Text(
                                        text = if (cloudAiConsentEnabled) "Consent active • Firebase AI Logic" else "Off until you grant upload consent",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.textSecondary
                                    )
                                }
                                Switch(
                                    checked = cloudAiConsentEnabled,
                                    onCheckedChange = { onSetCloudAiConsent(it) }
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    runWithConsent {
                                        val src = sourceBitmap ?: return@runWithConsent
                                        scope.launch {
                                            isCloudProcessing = true
                                            cloudErrorMessage = null
                                            cloudStatusMessage = null
                                            when (val res = CreativeLabAiEngine.analyzePhotoForSmartRecipe(src, tool)) {
                                                is CloudAiResult.Success -> {
                                                    cloudRecipe = res.data
                                                    cloudStatusMessage = "AI Recipe (${res.data.modelUsed}): ${res.data.summary}"
                                                    rerunLocalTool(recipe = res.data)
                                                }
                                                is CloudAiResult.Error -> {
                                                    cloudErrorMessage = res.message
                                                }
                                            }
                                            isCloudProcessing = false
                                        }
                                    }
                                },
                                enabled = !isCloudProcessing && sourceBitmap != null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Get AI Smart Adjustment Recipe")
                            }

                            if (tool.supportsCloudGen) {
                                OutlinedTextField(
                                    value = cloudPrompt,
                                    onValueChange = { cloudPrompt = it },
                                    label = { Text("Cloud Generative Instruction") },
                                    minLines = 2,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        runWithConsent {
                                            val src = sourceBitmap ?: return@runWithConsent
                                            scope.launch {
                                                isCloudProcessing = true
                                                cloudErrorMessage = null
                                                cloudStatusMessage = null
                                                when (val gen = CreativeLabAiEngine.runCloudGenerativeEdit(src, cloudPrompt.ifBlank { tool.cloudPromptHint })) {
                                                    is CloudAiResult.Success -> {
                                                        resultBitmap = gen.data
                                                        cloudStatusMessage = "Generated with gemini-nano-banana-2.1"
                                                    }
                                                    is CloudAiResult.Error -> {
                                                        cloudErrorMessage = gen.message
                                                    }
                                                }
                                                isCloudProcessing = false
                                            }
                                        }
                                    },
                                    enabled = !isCloudProcessing && sourceBitmap != null,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = activeTheme.primaryAccent,
                                        contentColor = activeTheme.onPrimaryAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Text("Generate with Cloud AI (Blaze Plan)")
                                }
                            }

                            cloudStatusMessage?.let { msg ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = activeTheme.primaryAccent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = activeTheme.textPrimary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            cloudErrorMessage?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Primary Save as Copy Action
                    Button(
                        onClick = {
                            val output = resultBitmap ?: return@Button
                            val srcPhoto = targetPhoto ?: return@Button
                            val mime = if (tool == AiMagicTool.BG_REMOVAL) "image/png" else "image/jpeg"
                            onSaveCreationBitmap(
                                output,
                                "${srcPhoto.title} • ${tool.title}",
                                "AI Creations",
                                "AI_${tool.id.uppercase()}",
                                CreativeProjectTypes.AI,
                                tool.title,
                                srcPhoto.filePath,
                                "{\"tool\":\"${tool.id}\",\"intensity\":$intensity,\"variant\":$styleVariant}",
                                mime
                            )
                        },
                        enabled = resultBitmap != null && !isProcessing && !isCloudProcessing,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeTheme.primaryAccent,
                            contentColor = activeTheme.onPrimaryAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("ai_magic_save_copy_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Save as Copy to Gallery & My Creations",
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
            title = "Select Photo for AI Magic",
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

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = {
                showConsentDialog = false
                pendingCloudAction = null
            },
            containerColor = activeTheme.surface,
            title = {
                Text(
                    text = "Allow Cloud AI Photo Processing?",
                    fontWeight = FontWeight.Bold,
                    color = activeTheme.textPrimary
                )
            },
            text = {
                Text(
                    text = "Only when you request a Cloud AI action, a resized copy of the selected photo is sent securely via Firebase AI Logic. On-device AI Magic tools always work completely offline without uploading anything.",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetCloudAiConsent(true)
                        showConsentDialog = false
                        pendingCloudAction?.invoke()
                        pendingCloudAction = null
                    }
                ) {
                    Text("Allow & Continue")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConsentDialog = false
                        pendingCloudAction = null
                    }
                ) {
                    Text("Stay Offline", color = activeTheme.textSecondary)
                }
            }
        )
    }
}
