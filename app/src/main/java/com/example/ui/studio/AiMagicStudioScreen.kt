package com.example.ui.studio

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ai.AiModelManagerSheet
import com.example.ai.DeviceCapabilityProfiler
import com.example.ai.FreeModelCatalog
import com.example.ai.FreeModelManager
import com.example.ai.ModelInstallState
import com.example.data.CreativeProjectTypes
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.ui.theme.CompleteUiThemeSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Studio 2.0 — 100% Free On-Device AI Magic Workspace.
 * - Zero paid AI APIs, zero subscriptions, zero cloud uploads.
 * - Combines genuine LiteRT (GPU + XNNPACK CPU) & ONNX Runtime optional open-source models
 *   with responsive built-in offline CV algorithms across all 15 AI Magic tools.
 */
@Composable
fun AiMagicStudioScreen(
    photos: List<PhotoEntity>,
    initialPhoto: PhotoEntity?,
    activeTheme: CompleteUiThemeSpec,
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
    onSendToPhotoEditor: ((Bitmap, PhotoEntity, String) -> Unit)? = null,
    onWorkspaceActiveChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        FreeModelManager.ensureInitialized(context)
    }

    val modelStates by FreeModelManager.modelStates.collectAsStateWithLifecycle()
    val capabilities = remember(modelStates) { DeviceCapabilityProfiler.profile(context) }

    var selectedCategory by remember { mutableStateOf(AiMagicCategory.ALL) }
    var activeTool by remember { mutableStateOf<AiMagicTool?>(null) }
    var targetPhoto by remember(initialPhoto, photos) {
        mutableStateOf(initialPhoto ?: photos.firstOrNull { !it.isVideo })
    }
    var showPhotoPicker by remember { mutableStateOf(false) }
    var showCustomBgPicker by remember { mutableStateOf(false) }
    var showModelManagerSheet by remember { mutableStateOf(false) }
    var customBgPhoto by remember(activeTool, targetPhoto?.id) { mutableStateOf<PhotoEntity?>(null) }
    var customBgBitmap by remember(activeTool, targetPhoto?.id) { mutableStateOf<Bitmap?>(null) }

    // Active tool working state
    var sourceBitmap by remember(targetPhoto?.id) { mutableStateOf<Bitmap?>(null) }
    var resultBitmap by remember(activeTool, targetPhoto?.id) { mutableStateOf<Bitmap?>(null) }
    val undoHistory = remember(activeTool, targetPhoto?.id) { mutableStateListOf<Bitmap>() }
    val redoHistory = remember(activeTool, targetPhoto?.id) { mutableStateListOf<Bitmap>() }

    var isProcessing by remember { mutableStateOf(false) }
    var processingProgress by remember(activeTool, targetPhoto?.id) { mutableStateOf<Float?>(null) }
    var activeProcessingJob by remember { mutableStateOf<Job?>(null) }
    var lastEngineBadge by remember(activeTool, targetPhoto?.id) { mutableStateOf<String?>(null) }
    var usedNeuralLastRun by remember(activeTool, targetPhoto?.id) { mutableStateOf(false) }
    var localStatusMessage by remember(activeTool, targetPhoto?.id) { mutableStateOf<String?>(null) }

    var intensity by remember(activeTool) { mutableFloatStateOf(0.78f) }
    var styleVariant by remember(activeTool) { mutableIntStateOf(0) }
    var upscaleFactor by remember(activeTool) { mutableIntStateOf(2) }
    var splitPosition by remember { mutableFloatStateOf(0.5f) }

    // Interactive Mask Painting State (for MAGIC_ERASER & OBJECT_REMOVAL)
    var isMaskPaintMode by remember(activeTool) {
        mutableStateOf(activeTool?.requiresMask == true)
    }
    var useLassoTool by remember(activeTool) { mutableStateOf(false) }
    var normalizedBrushRadius by remember(activeTool) { mutableFloatStateOf(0.045f) }
    val maskStrokes = remember(activeTool, targetPhoto?.id) { mutableStateListOf<AiMaskStroke>() }
    val maskRedoStrokes = remember(activeTool, targetPhoto?.id) { mutableStateListOf<AiMaskStroke>() }
    var activeStrokePoints by remember(activeTool, targetPhoto?.id) { mutableStateOf<List<AiMaskPoint>>(emptyList()) }

    LaunchedEffect(activeTool) {
        onWorkspaceActiveChanged(activeTool != null)
    }

    BackHandler {
        if (activeTool != null) {
            activeProcessingJob?.cancel()
            activeTool = null
            localStatusMessage = null
            lastEngineBadge = null
        } else {
            onBack()
        }
    }

    fun commitNewResult(newBitmap: Bitmap) {
        resultBitmap?.let { prev ->
            if (prev !== sourceBitmap && prev !== newBitmap) {
                undoHistory.add(prev)
                if (undoHistory.size > 12) undoHistory.removeAt(0)
            }
        }
        redoHistory.clear()
        resultBitmap = newBitmap
    }

    LaunchedEffect(targetPhoto?.filePath, activeTool) {
        val photo = targetPhoto ?: return@LaunchedEffect
        val tool = activeTool ?: return@LaunchedEffect
        isProcessing = true
        processingProgress = null
        localStatusMessage = null
        val loaded = CreativeLabAiEngine.loadPreviewBitmap(
            context = context,
            pathOrUri = photo.filePath,
            maxEdge = capabilities.tier.maxPreviewEdge
        )
        sourceBitmap = loaded
        if (loaded != null) {
            if (tool.requiresMask) {
                resultBitmap = loaded
                lastEngineBadge = "Offline Mask Inpainting"
                usedNeuralLastRun = false
            } else {
                val exec = CreativeLabAiEngine.executeFreeOnDeviceTool(
                    context = context,
                    source = loaded,
                    tool = tool,
                    intensity = intensity,
                    styleVariant = styleVariant,
                    upscaleFactor = upscaleFactor,
                    customBackdrop = customBgBitmap,
                    onProgress = { p -> processingProgress = p }
                )
                resultBitmap = exec.bitmap
                lastEngineBadge = exec.engineLabel
                usedNeuralLastRun = exec.usedNeuralModel
            }
        }
        processingProgress = null
        isProcessing = false
    }

    fun rerunLocalTool(
        newIntensity: Float = intensity,
        newVariant: Int = styleVariant,
        newUpscale: Int = upscaleFactor,
        newBackdrop: Bitmap? = customBgBitmap,
        forceApplyMask: Boolean = false
    ) {
        val src = sourceBitmap ?: return
        val tool = activeTool ?: return
        if (tool.requiresMask && !CreativeLabAiEngine.hasValidMask(maskStrokes)) {
            if (forceApplyMask) {
                localStatusMessage = "Paint or lasso an area on the photo first before applying removal."
            }
            return
        }

        activeProcessingJob?.cancel()
        activeProcessingJob = scope.launch {
            isProcessing = true
            processingProgress = null
            localStatusMessage = null
            try {
                val exec = CreativeLabAiEngine.executeFreeOnDeviceTool(
                    context = context,
                    source = src,
                    tool = tool,
                    intensity = newIntensity,
                    styleVariant = newVariant,
                    maskStrokes = maskStrokes.toList(),
                    upscaleFactor = newUpscale,
                    customBackdrop = newBackdrop,
                    onProgress = { p -> processingProgress = p }
                )
                commitNewResult(exec.bitmap)
                lastEngineBadge = exec.engineLabel
                usedNeuralLastRun = exec.usedNeuralModel
                if (tool.requiresMask) {
                    isMaskPaintMode = false
                    localStatusMessage = "Applied ${exec.engineLabel} to ${maskStrokes.size} region(s). Drag divider to compare."
                } else if (tool == AiMagicTool.AI_UPSCALE) {
                    localStatusMessage = "Upscaled ${newUpscale}× (${exec.bitmap.width}×${exec.bitmap.height}px) via ${exec.engineLabel}."
                }
            } catch (_: CancellationException) {
                localStatusMessage = "Processing cancelled."
            } finally {
                processingProgress = null
                isProcessing = false
                activeProcessingJob = null
            }
        }
    }

    fun shareResultBitmap(bmp: Bitmap, tool: AiMagicTool) {
        scope.launch {
            val mime = if (tool == AiMagicTool.BG_REMOVAL) "image/png" else "image/jpeg"
            val file = withContext(Dispatchers.IO) {
                PhotoImageProcessor.saveShareTempBitmap(
                    context = context,
                    bitmap = bmp,
                    namePrefix = "ai_${tool.id}",
                    mimeType = mime
                )
            }
            if (file != null) {
                runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share ${tool.title} Result"))
                }
            } else {
                localStatusMessage = "Unable to prepare temporary file for sharing."
            }
        }
    }

    val readyCount = remember(modelStates) {
        modelStates.values.count { it is ModelInstallState.Ready }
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
                            activeProcessingJob?.cancel()
                            activeTool = null
                            localStatusMessage = null
                            lastEngineBadge = null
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
                        text = when {
                            activeTool?.requiresMask == true -> "Free Offline • Paint mask & Apply Inpaint"
                            activeTool != null -> lastEngineBadge ?: "100% Free Offline • Drag divider"
                            else -> "100% Free • Offline-First • ${capabilities.tier.badge}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = activeTheme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { showModelManagerSheet = true },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, activeTheme.primaryAccent.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("ai_magic_models_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = null,
                        tint = activeTheme.primaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (readyCount > 0) "Models ($readyCount)" else "Models",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = activeTheme.textPrimary
                    )
                }
                OutlinedButton(
                    onClick = { showPhotoPicker = true },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, activeTheme.borderStroke),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("ai_magic_choose_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = activeTheme.primaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Photo",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = activeTheme.textPrimary
                    )
                }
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
                    // Selected Photo Context Strip OR Empty-Photo Gate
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
                                        text = "Tap to swap photo • Free & offline • Originals preserved",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = activeTheme.surface,
                            border = BorderStroke(1.dp, activeTheme.primaryAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("ai_magic_empty_photo_gate")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = activeTheme.primaryAccent,
                                    modifier = Modifier.size(30.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Select a photo to begin",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.textPrimary
                                    )
                                    Text(
                                        text = "Pick an image from your gallery or device storage to run any free AI tool.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = activeTheme.textSecondary
                                    )
                                }
                                Button(
                                    onClick = { if (photos.isNotEmpty()) showPhotoPicker = true else onPickFromDevice() },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Pick")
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
                                    .height(48.dp)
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

                    // 15 100% Free AI Tool Cards Grid
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 128.dp),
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
                            val installedNeural = remember(modelStates, item.id, capabilities.tier) {
                                FreeModelManager.pickBestInstalledModelForTool(context, item.id, capabilities)
                            }
                            val pillLabel = when {
                                installedNeural != null -> "Neural Ready"
                                item.supportsOptionalNeuralModel -> "Free • +Model"
                                else -> "Free • Offline"
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = activeTheme.surface,
                                border = BorderStroke(1.dp, activeTheme.borderStroke),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable {
                                        if (targetPhoto == null) {
                                            if (photos.isNotEmpty()) showPhotoPicker = true else onPickFromDevice()
                                        } else {
                                            localStatusMessage = null
                                            lastEngineBadge = null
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
                                            color = if (installedNeural != null) {
                                                Color(0xFF22C55E).copy(alpha = 0.16f)
                                            } else {
                                                activeTheme.surfaceVariant
                                            }
                                        ) {
                                            Text(
                                                text = pillLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (installedNeural != null) Color(0xFF22C55E) else activeTheme.textSecondary,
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
                // Active Free AI Tool Workspace
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Quick History & Mode Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (undoHistory.isNotEmpty()) {
                                    val prev = undoHistory.removeAt(undoHistory.lastIndex)
                                    resultBitmap?.let { redoHistory.add(it) }
                                    resultBitmap = prev
                                }
                            },
                            enabled = undoHistory.isNotEmpty() && !isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_magic_undo_button")
                        ) {
                            Text("Undo", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                if (redoHistory.isNotEmpty()) {
                                    val next = redoHistory.removeAt(redoHistory.lastIndex)
                                    resultBitmap?.let { undoHistory.add(it) }
                                    resultBitmap = next
                                }
                            },
                            enabled = redoHistory.isNotEmpty() && !isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_magic_redo_button")
                        ) {
                            Text("Redo", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                sourceBitmap?.let { src ->
                                    commitNewResult(src)
                                    maskStrokes.clear()
                                    maskRedoStrokes.clear()
                                    localStatusMessage = "Reset to original photo."
                                }
                            },
                            enabled = sourceBitmap != null && !isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_magic_reset_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", style = MaterialTheme.typography.labelMedium)
                        }

                        if (tool.requiresMask) {
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMaskPaintMode) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                border = BorderStroke(1.dp, activeTheme.primaryAccent),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { isMaskPaintMode = !isMaskPaintMode }
                                    .testTag("ai_magic_mask_mode_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMaskPaintMode) Icons.Default.Brush else Icons.Default.Layers,
                                        contentDescription = null,
                                        tint = if (isMaskPaintMode) activeTheme.onPrimaryAccent else activeTheme.primaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isMaskPaintMode) "Masking" else "Compare",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isMaskPaintMode) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Preview Canvas: Checkerboard Cutout + Interactive Mask + Split Before/After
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
                                .then(
                                    if (tool.requiresMask && isMaskPaintMode) {
                                        Modifier.pointerInput(tool, isMaskPaintMode, normalizedBrushRadius, useLassoTool, sourceBitmap) {
                                            val src = sourceBitmap ?: return@pointerInput
                                            val boxW = size.width.toFloat().coerceAtLeast(1f)
                                            val boxH = size.height.toFloat().coerceAtLeast(1f)
                                            val scale = min(boxW / src.width, boxH / src.height)
                                            val imgW = src.width * scale
                                            val imgH = src.height * scale
                                            val imgLeft = (boxW - imgW) / 2f
                                            val imgTop = (boxH - imgH) / 2f

                                            fun toNorm(pos: Offset): AiMaskPoint {
                                                val nx = ((pos.x - imgLeft) / imgW).coerceIn(0f, 1f)
                                                val ny = ((pos.y - imgTop) / imgH).coerceIn(0f, 1f)
                                                return AiMaskPoint(nx, ny)
                                            }

                                            detectDragGestures(
                                                onDragStart = { start ->
                                                    activeStrokePoints = listOf(toNorm(start))
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    activeStrokePoints = activeStrokePoints + toNorm(change.position)
                                                },
                                                onDragEnd = {
                                                    if (activeStrokePoints.isNotEmpty()) {
                                                        maskStrokes.add(
                                                            AiMaskStroke(
                                                                points = activeStrokePoints,
                                                                normalizedRadius = normalizedBrushRadius,
                                                                isLasso = useLassoTool
                                                            )
                                                        )
                                                        maskRedoStrokes.clear()
                                                    }
                                                    activeStrokePoints = emptyList()
                                                },
                                                onDragCancel = {
                                                    activeStrokePoints = emptyList()
                                                }
                                            )
                                        }
                                    } else {
                                        Modifier.pointerInput(Unit) {
                                            detectHorizontalDragGestures { change, _ ->
                                                change.consume()
                                                val w = size.width.toFloat().coerceAtLeast(1f)
                                                splitPosition = (change.position.x / w).coerceIn(0.05f, 0.95f)
                                            }
                                        }
                                    }
                                )
                        ) {
                            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                            val src = sourceBitmap
                            val res = resultBitmap

                            if (tool == AiMagicTool.BG_REMOVAL) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cell = 16.dp.toPx()
                                    val cols = (size.width / cell).toInt() + 1
                                    val rows = (size.height / cell).toInt() + 1
                                    for (r in 0 until rows) {
                                        for (c in 0 until cols) {
                                            val even = (r + c) % 2 == 0
                                            drawRect(
                                                color = if (even) Color(0xFF2B2C34) else Color(0xFF3E404B),
                                                topLeft = Offset(c * cell, r * cell),
                                                size = Size(cell, cell)
                                            )
                                        }
                                    }
                                }
                            }

                            if (res != null) {
                                Image(
                                    bitmap = res.asImageBitmap(),
                                    contentDescription = "AI Enhanced Result",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            if (src != null && !(tool.requiresMask && isMaskPaintMode)) {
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

                            if (tool.requiresMask && src != null && (isMaskPaintMode || activeStrokePoints.isNotEmpty())) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val scale = min(size.width / src.width, size.height / src.height)
                                    val imgW = src.width * scale
                                    val imgH = src.height * scale
                                    val imgLeft = (size.width - imgW) / 2f
                                    val imgTop = (size.height - imgH) / 2f
                                    val minImgDim = min(imgW, imgH)

                                    fun renderMaskStroke(stroke: AiMaskStroke) {
                                        if (stroke.points.isEmpty()) return
                                        val radiusPx = stroke.normalizedRadius * minImgDim
                                        val maskColor = Color(0xAA9D6BFF)
                                        if (stroke.isLasso && stroke.points.size >= 3) {
                                            val path = Path().apply {
                                                moveTo(
                                                    imgLeft + stroke.points[0].x * imgW,
                                                    imgTop + stroke.points[0].y * imgH
                                                )
                                                for (i in 1 until stroke.points.size) {
                                                    lineTo(
                                                        imgLeft + stroke.points[i].x * imgW,
                                                        imgTop + stroke.points[i].y * imgH
                                                    )
                                                }
                                                close()
                                            }
                                            drawPath(path, color = maskColor)
                                            drawPath(path, color = Color(0xFFDFCCFF), style = Stroke(width = 3f))
                                        } else if (stroke.points.size == 1) {
                                            drawCircle(
                                                color = maskColor,
                                                radius = radiusPx,
                                                center = Offset(
                                                    imgLeft + stroke.points[0].x * imgW,
                                                    imgTop + stroke.points[0].y * imgH
                                                )
                                            )
                                        } else {
                                            val path = Path().apply {
                                                moveTo(
                                                    imgLeft + stroke.points[0].x * imgW,
                                                    imgTop + stroke.points[0].y * imgH
                                                )
                                                for (i in 1 until stroke.points.size) {
                                                    lineTo(
                                                        imgLeft + stroke.points[i].x * imgW,
                                                        imgTop + stroke.points[i].y * imgH
                                                    )
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = maskColor,
                                                style = Stroke(
                                                    width = radiusPx * 2f,
                                                    cap = StrokeCap.Round,
                                                    join = StrokeJoin.Round
                                                )
                                            )
                                        }
                                    }

                                    maskStrokes.forEach { renderMaskStroke(it) }
                                    if (activeStrokePoints.isNotEmpty()) {
                                        renderMaskStroke(
                                            AiMaskStroke(
                                                points = activeStrokePoints,
                                                normalizedRadius = normalizedBrushRadius,
                                                isLasso = useLassoTool
                                            )
                                        )
                                    }
                                }
                            }

                            if (!(tool.requiresMask && isMaskPaintMode)) {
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
                            }

                            // Top Status Badges
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                                    .align(Alignment.TopCenter),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.Black.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = if (tool.requiresMask && isMaskPaintMode) "DRAW MASK" else "BEFORE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = activeTheme.primaryAccent.copy(alpha = 0.92f)
                                ) {
                                    Text(
                                        text = when {
                                            tool == AiMagicTool.AI_UPSCALE && res != null -> "${res.width}×${res.height}"
                                            tool.requiresMask && isMaskPaintMode -> "${maskStrokes.size} STROKES"
                                            usedNeuralLastRun -> "NEURAL AI"
                                            else -> "FREE OFFLINE"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.onPrimaryAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (isProcessing) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.56f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(horizontal = 24.dp)
                                    ) {
                                        CircularProgressIndicator(color = activeTheme.primaryAccent)
                                        val prog = processingProgress
                                        if (prog != null) {
                                            LinearProgressIndicator(
                                                progress = { prog.coerceIn(0f, 1f) },
                                                color = activeTheme.primaryAccent,
                                                modifier = Modifier
                                                    .width(180.dp)
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(50))
                                            )
                                            Text(
                                                text = "Running tiled neural engine ${(prog * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                        } else {
                                            Text(
                                                text = "Processing locally on your device...",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                        }
                                        if (activeProcessingJob != null) {
                                            TextButton(onClick = { activeProcessingJob?.cancel() }) {
                                                Text("Cancel", color = Color(0xFFFFB4AB))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Engine & Free Neural Upgrade Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = activeTheme.surfaceVariant,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = lastEngineBadge?.let { "Engine: $it" } ?: "100% Free Offline Engine",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = activeTheme.primaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "ZERO FEES",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color(0xFF22C55E)
                                )
                            }
                            if (tool.capabilityNote.isNotBlank()) {
                                Text(
                                    text = tool.capabilityNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.textSecondary
                                )
                            }
                            if (!usedNeuralLastRun && tool.supportsOptionalNeuralModel) {
                                val recommended = remember(tool.id, capabilities.tier) {
                                    FreeModelCatalog.recommendedDefaultForTool(tool.id, capabilities.tier)
                                }
                                if (recommended != null) {
                                    OutlinedButton(
                                        onClick = { showModelManagerSheet = true },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, activeTheme.primaryAccent.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("ai_tool_download_neural_cta")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = activeTheme.primaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Boost with Free ${recommended.name} (${recommended.formattedSize})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = activeTheme.primaryAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Mask Brush & Lasso Toolbar for MAGIC_ERASER & OBJECT_REMOVAL
                    if (tool.requiresMask) {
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (!useLassoTool) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .weight(1f)
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                useLassoTool = false
                                                isMaskPaintMode = true
                                            }
                                            .testTag("ai_mask_tool_brush")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Brush",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (!useLassoTool) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (useLassoTool) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .weight(1f)
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                useLassoTool = true
                                                isMaskPaintMode = true
                                            }
                                            .testTag("ai_mask_tool_lasso")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Lasso",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (useLassoTool) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (maskStrokes.isNotEmpty()) {
                                                val last = maskStrokes.removeAt(maskStrokes.lastIndex)
                                                maskRedoStrokes.add(last)
                                            }
                                        },
                                        enabled = maskStrokes.isNotEmpty(),
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Undo")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            maskStrokes.clear()
                                            maskRedoStrokes.clear()
                                        },
                                        enabled = maskStrokes.isNotEmpty(),
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Clear")
                                    }
                                }

                                if (!useLassoTool) {
                                    PremiumStudioSlider(
                                        value = normalizedBrushRadius,
                                        onValueChange = { normalizedBrushRadius = it },
                                        valueRange = 0.015f..0.11f,
                                        label = "Brush Size",
                                        valueText = "${(normalizedBrushRadius * 1000).toInt()} px"
                                    )
                                }

                                Button(
                                    onClick = { rerunLocalTool(forceApplyMask = true) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = activeTheme.primaryAccent,
                                        contentColor = activeTheme.onPrimaryAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ai_mask_apply_inpaint_button")
                                ) {
                                    Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (maskStrokes.isEmpty()) "Paint Area First to Apply Removal" else "Apply Mask Removal (${maskStrokes.size} strokes)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }

                    // 2x / 4x Upscale Selector
                    if (tool == AiMagicTool.AI_UPSCALE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(2 to "2× Crisp Scale", 4 to "4× Ultra (${capabilities.tier.maxUpscalePixels / 1_000_000}MP Cap)").forEach { (factor, label) ->
                                val selected = upscaleFactor == factor
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) activeTheme.primaryAccent else activeTheme.surface,
                                    border = BorderStroke(1.dp, if (selected) activeTheme.primaryAccent else activeTheme.borderStroke),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            upscaleFactor = factor
                                            rerunLocalTool(newUpscale = factor)
                                        }
                                        .testTag("ai_upscale_${factor}x_pill")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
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

                    // Variant Chips + Custom Photo Backdrop Picker for BG_REPLACE
                    val variantLabels = when (tool) {
                        AiMagicTool.BG_REPLACE -> listOf("Aurora", "Sunset", "Midnight", "Studio White", "Soft Bokeh")
                        AiMagicTool.AI_RELIGHT -> listOf("Warm Left", "Golden Right", "Cool Top", "Rim Halo")
                        AiMagicTool.SKY_REPLACE -> listOf("Sunset Warm", "Twilight", "Azure", "Golden Hour")
                        AiMagicTool.BW_COLORIZE -> listOf("Warm Archival", "Cinema Tint", "Botanical")
                        AiMagicTool.PHOTO_TO_ART -> listOf("Watercolor", "Oil Painting", "Pencil Sketch", "Ink", "Poster Art")
                        else -> emptyList()
                    }
                    if (variantLabels.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (tool == AiMagicTool.BG_REPLACE) {
                                item {
                                    val hasCustom = customBgPhoto != null
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (hasCustom) activeTheme.primaryAccent else activeTheme.surface,
                                        border = BorderStroke(1.dp, activeTheme.primaryAccent),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable { showCustomBgPicker = true }
                                            .testTag("ai_bg_replace_custom_photo_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.PhotoLibrary,
                                                contentDescription = null,
                                                tint = if (hasCustom) activeTheme.onPrimaryAccent else activeTheme.primaryAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (hasCustom) "Custom Photo ✓" else "Gallery Photo",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (hasCustom) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            items(variantLabels.indices.toList()) { idx ->
                                val selected = styleVariant == idx && (tool != AiMagicTool.BG_REPLACE || customBgPhoto == null)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) activeTheme.primaryAccent else activeTheme.surface,
                                    border = BorderStroke(1.dp, if (selected) activeTheme.primaryAccent else activeTheme.borderStroke),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            customBgPhoto = null
                                            customBgBitmap = null
                                            styleVariant = idx
                                            rerunLocalTool(newVariant = idx, newBackdrop = null)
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

                    // Intensity Slider (for non-mask tools)
                    if (!tool.requiresMask) {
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
                                    Text("Re-apply Free On-Device AI")
                                }
                            }
                        }
                    }

                    localStatusMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = activeTheme.primaryAccent.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = activeTheme.textPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Secondary Output Actions: Share Result & Send to Photo Editor
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val output = resultBitmap ?: return@OutlinedButton
                                shareResultBitmap(output, tool)
                            },
                            enabled = resultBitmap != null && !isProcessing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_magic_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share", maxLines = 1)
                        }
                        if (onSendToPhotoEditor != null) {
                            OutlinedButton(
                                onClick = {
                                    val output = resultBitmap ?: return@OutlinedButton
                                    val srcPhoto = targetPhoto ?: return@OutlinedButton
                                    onSendToPhotoEditor(output, srcPhoto, tool.title)
                                },
                                enabled = resultBitmap != null && !isProcessing,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ai_magic_send_editor_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Photo Editor", maxLines = 1)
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
                                "{\"tool\":\"${tool.id}\",\"intensity\":$intensity,\"variant\":$styleVariant,\"upscale\":$upscaleFactor,\"freeOffline\":true}",
                                mime
                            )
                        },
                        enabled = resultBitmap != null && !isProcessing,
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

    if (showCustomBgPicker) {
        StudioPhotoPickerSheet(
            photos = photos,
            selectedIds = setOfNotNull(customBgPhoto?.id),
            isMultiSelect = false,
            title = "Choose New Background Photo",
            onDismiss = { showCustomBgPicker = false },
            onSelectSinglePhoto = { chosenBg ->
                showCustomBgPicker = false
                customBgPhoto = chosenBg
                scope.launch {
                    val bgBmp = CreativeLabAiEngine.loadPreviewBitmap(
                        context = context,
                        pathOrUri = chosenBg.filePath,
                        maxEdge = capabilities.tier.maxPreviewEdge
                    )
                    customBgBitmap = bgBmp
                    rerunLocalTool(newBackdrop = bgBmp)
                }
            }
        )
    }

    if (showModelManagerSheet) {
        AiModelManagerSheet(
            activeTheme = activeTheme,
            highlightToolId = activeTool?.id,
            onDismiss = {
                showModelManagerSheet = false
                if (activeTool != null && sourceBitmap != null && activeTool?.requiresMask != true) {
                    rerunLocalTool()
                }
            }
        )
    }
}
