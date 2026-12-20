package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.CreativeProjectEntity
import com.example.data.CreativeProjectTypes
import com.example.data.CropAspectRatio
import com.example.data.PhotoEntity
import com.example.service.AiOrganizerUiState
import com.example.ui.studio.AiMagicStudioScreen
import com.example.ui.studio.BatchActionMode
import com.example.ui.studio.BatchProgressState
import com.example.ui.studio.CollageLayoutMode
import com.example.ui.studio.CombineScreenshotsStudioScreen
import com.example.ui.studio.CreativeDesignStudioScreen
import com.example.ui.studio.EditorToolTab
import com.example.ui.studio.MyCreationsScreen
import com.example.ui.studio.SmartUtilitiesScreen
import com.example.ui.studio.StitchConfig
import com.example.ui.studio.StudioBatchWorkspace
import com.example.ui.studio.StudioCollageWorkspace
import com.example.ui.studio.StudioCompressionWorkspace
import com.example.ui.studio.StudioEditorWorkspace
import com.example.ui.studio.StudioHomeScreen
import com.example.ui.studio.StudioPhotoPickerSheet
import com.example.ui.studio.StudioRawWorkspace
import com.example.ui.studio.StudioSubScreen
import com.example.ui.theme.CompleteUiThemeSpec
import java.io.File

@Composable
fun StudioTabScreen(
    photos: List<PhotoEntity>,
    activeTheme: CompleteUiThemeSpec,
    preselectedPhotoId: Long? = null,
    isExportingCombined: Boolean = false,
    onConsumePreselectedPhoto: () -> Unit = {},
    onSaveCombinedScreenshots: (List<PhotoEntity>, StitchConfig) -> Unit = { _, _ -> },
    onAdvancedSaveEdits: (
        photo: PhotoEntity,
        cropRatio: CropAspectRatio,
        customCropRect: RectF?,
        rotationDegrees: Int,
        flipH: Boolean,
        flipV: Boolean,
        exposure: Float,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        highlights: Float,
        shadows: Float,
        temperature: Float,
        tint: Float,
        vignette: Float,
        grain: Float,
        filterMatrix: FloatArray?,
        filterIntensity: Float,
        skinSmoothing: Float,
        saveAsCopy: Boolean
    ) -> Unit,
    onExecuteAiCutout: (PhotoEntity) -> Unit,
    onExecuteAiInpaint: ((PhotoEntity, List<RectF>) -> Unit)? = null,
    onExecuteAiBgReplace: ((PhotoEntity, String) -> Unit)? = null,
    onExecuteAiRestore: ((PhotoEntity) -> Unit)? = null,
    onExecuteAiSuperRes: ((PhotoEntity) -> Unit)? = null,
    onCompressBatch: (
        targets: List<PhotoEntity>,
        format: String,
        quality: Int,
        scalePercent: Int,
        preserveExif: Boolean
    ) -> Unit,
    onCreateCollage: (
        photoPaths: List<String>,
        layoutMode: CollageLayoutMode,
        aspectRatio: CropAspectRatio,
        spacingDp: Float,
        cornerRadiusDp: Float,
        backgroundColorHex: String
    ) -> Unit,
    onExecuteBatch: (
        targets: List<PhotoEntity>,
        mode: BatchActionMode,
        presetId: String?,
        cropRatio: CropAspectRatio,
        filterIntensity: Float,
        rotationDegrees: Int
    ) -> Unit,
    onDevelopRaw: (
        photo: PhotoEntity,
        kelvinTemp: Int,
        tint: Float,
        exposureEv: Float,
        highlightRecovery: Float,
        shadowRecovery: Float,
        chromaDenoise: Float
    ) -> Unit,
    onPickCustomPhoto: () -> Unit,
    onTakeCameraPhoto: () -> Unit,
    onWorkspaceActiveChanged: (Boolean) -> Unit = {},
    vaultPhotos: List<PhotoEntity> = emptyList(),
    trashedPhotos: List<PhotoEntity> = emptyList(),
    isVaultUnlocked: Boolean = false,
    hasCustomVaultPin: Boolean = false,
    vaultBiometricEnabled: Boolean = true,
    onToggleVaultBiometric: () -> Unit = {},
    onAttemptUnlockVault: (String) -> Boolean = { false },
    onQuickUnlockVault: () -> Unit = {},
    onLockVault: () -> Unit = {},
    onChangeVaultPin: (String) -> Unit = {},
    onUnhideVaultPhoto: (PhotoEntity) -> Unit = {},
    onRestoreTrashPhoto: (PhotoEntity) -> Unit = {},
    onDeletePermanently: (PhotoEntity) -> Unit = {},
    onEmptyTrash: () -> Unit = {},
    onOpenCompare: () -> Unit = {},
    onOpenWatermark: () -> Unit = {},
    onCreateFramedPhoto: (PhotoEntity, String, Boolean, String) -> Unit = { _, _, _, _ -> },
    onStartAiOrganizeAll: (Boolean) -> Unit = {},
    aiOrganizerUiState: AiOrganizerUiState = AiOrganizerUiState.Idle,
    onPhotoClick: (PhotoEntity) -> Unit = {},
    // Studio 2.0 Creative Lab extensions
    creativeProjects: List<CreativeProjectEntity> = emptyList(),
    initialSubScreenName: String = StudioSubScreen.CREATIVE_LAB_HOME.name,
    onSubScreenChanged: (String) -> Unit = {},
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onRecordCreativeProject: (
        title: String,
        type: String,
        sourcePhotoPath: String,
        outputPhotoPath: String,
        toolName: String
    ) -> Unit = { _, _, _, _, _ -> },
    onRenameCreativeProject: (Long, String) -> Unit = { _, _ -> },
    onDuplicateCreativeProject: (CreativeProjectEntity) -> Unit = {},
    onDeleteCreativeProject: (Long) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    batchProgress: BatchProgressState = BatchProgressState(),
    onCancelBatch: () -> Unit = {},
    onClearBatchResult: () -> Unit = {},
    pendingEditorRecipeJson: String? = null,
    onConsumePendingEditorRecipe: () -> Unit = {},
    onSendBitmapToPhotoEditor: ((Bitmap, PhotoEntity, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val initialSubScreen = remember(initialSubScreenName) {
        runCatching { StudioSubScreen.valueOf(initialSubScreenName) }
            .getOrDefault(StudioSubScreen.CREATIVE_LAB_HOME)
    }

    var currentSubScreen by remember { mutableStateOf(initialSubScreen) }
    var activeTargetPhoto by remember { mutableStateOf<PhotoEntity?>(null) }
    var activeEditorTab by remember { mutableStateOf(EditorToolTab.LIGHT) }
    var activeBatchMode by remember { mutableStateOf(BatchActionMode.BATCH_EDIT) }
    var showHeroPhotoPicker by remember { mutableStateOf(false) }
    var exifFrameTargetPhoto by remember { mutableStateOf<PhotoEntity?>(null) }
    var showExifFramePhotoPicker by remember { mutableStateOf(false) }
    var isAiMagicWorkspaceActive by remember { mutableStateOf(false) }
    var isDesignWorkspaceActive by remember { mutableStateOf(false) }
    var resumedRecipeRaw by remember(pendingEditorRecipeJson) { mutableStateOf(pendingEditorRecipeJson) }

    LaunchedEffect(initialSubScreenName) {
        val parsed = runCatching { StudioSubScreen.valueOf(initialSubScreenName) }.getOrNull()
        if (parsed != null && parsed != currentSubScreen) {
            currentSubScreen = parsed
        }
    }

    LaunchedEffect(preselectedPhotoId, photos, initialSubScreenName) {
        val id = preselectedPhotoId ?: return@LaunchedEffect
        val matched = photos.firstOrNull { it.id == id }
        if (matched != null) {
            activeTargetPhoto = matched
        }
        val targetScreen = runCatching { StudioSubScreen.valueOf(initialSubScreenName) }
            .getOrDefault(StudioSubScreen.CREATIVE_LAB_HOME)
        when (targetScreen) {
            StudioSubScreen.AI_MAGIC,
            StudioSubScreen.PHOTO_EDITOR,
            StudioSubScreen.CREATE_DESIGN -> {
                currentSubScreen = targetScreen
                onConsumePreselectedPhoto()
            }
            StudioSubScreen.COMBINE_SCREENSHOTS,
            StudioSubScreen.CREATIVE_LAB_HOME -> {
                currentSubScreen = StudioSubScreen.COMBINE_SCREENSHOTS
            }
            else -> currentSubScreen = targetScreen
        }
    }

    LaunchedEffect(currentSubScreen, isAiMagicWorkspaceActive, isDesignWorkspaceActive) {
        onSubScreenChanged(currentSubScreen.name)
        onWorkspaceActiveChanged(
            (currentSubScreen != StudioSubScreen.CREATIVE_LAB_HOME &&
                currentSubScreen != StudioSubScreen.MY_CREATIONS &&
                currentSubScreen != StudioSubScreen.SMART_UTILITIES &&
                currentSubScreen != StudioSubScreen.AI_MAGIC &&
                currentSubScreen != StudioSubScreen.CREATE_DESIGN) ||
                (currentSubScreen == StudioSubScreen.AI_MAGIC && isAiMagicWorkspaceActive) ||
                (currentSubScreen == StudioSubScreen.CREATE_DESIGN && isDesignWorkspaceActive)
        )
    }

    if (currentSubScreen != StudioSubScreen.CREATIVE_LAB_HOME) {
        BackHandler {
            resumedRecipeRaw = null
            onConsumePendingEditorRecipe()
            currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
        }
    }

    fun shareFilePath(path: String) {
        runCatching {
            val file = File(path)
            val uri: Uri = if (file.exists()) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                Uri.parse(path)
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Creation"))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(activeTheme.background)
    ) {
        AnimatedContent(
            targetState = currentSubScreen,
            transitionSpec = {
                val enteringWorkspace = targetState != StudioSubScreen.CREATIVE_LAB_HOME
                if (enteringWorkspace) {
                    (slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { it / 5 } + fadeIn(tween(200)) + scaleIn(
                        initialScale = 0.97f,
                        animationSpec = tween(200)
                    )) togetherWith (slideOutHorizontally(tween(160)) { -it / 8 } + fadeOut(tween(140)))
                } else {
                    (slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { -it / 6 } + fadeIn(tween(200)) + scaleIn(
                        initialScale = 0.97f,
                        animationSpec = tween(200)
                    )) togetherWith (slideOutHorizontally(tween(160)) { it / 5 } + fadeOut(tween(140)) + scaleOut(
                        targetScale = 0.97f,
                        animationSpec = tween(140)
                    ))
                }
            },
            label = "studio2_screen_transition"
        ) { subScreen ->
            when (subScreen) {
                StudioSubScreen.CREATIVE_LAB_HOME -> {
                    StudioHomeScreen(
                        photos = photos,
                        activeTheme = activeTheme,
                        creationsCount = creativeProjects.size,
                        vaultPhotosCount = vaultPhotos.size,
                        trashedPhotosCount = trashedPhotos.size,
                        onChoosePhoto = {
                            if (photos.isNotEmpty()) showHeroPhotoPicker = true else onPickCustomPhoto()
                        },
                        onOpenDestination = { dest ->
                            when (dest) {
                                StudioSubScreen.PHOTO_EDITOR -> {
                                    activeTargetPhoto = activeTargetPhoto ?: photos.firstOrNull { !it.isVideo }
                                    activeEditorTab = EditorToolTab.LIGHT
                                    if (activeTargetPhoto != null) currentSubScreen = dest else onPickCustomPhoto()
                                }
                                StudioSubScreen.COLLAGE_MAKER -> {
                                    if (photos.size >= 2) currentSubScreen = dest else onPickCustomPhoto()
                                }
                                StudioSubScreen.BATCH_STUDIO -> {
                                    activeBatchMode = BatchActionMode.BATCH_EDIT
                                    if (photos.isNotEmpty()) currentSubScreen = dest else onPickCustomPhoto()
                                }
                                StudioSubScreen.COMPRESSION_STUDIO -> {
                                    activeTargetPhoto = activeTargetPhoto ?: photos.firstOrNull()
                                    if (photos.isNotEmpty()) currentSubScreen = dest else onPickCustomPhoto()
                                }
                                StudioSubScreen.RAW_EDITOR -> {
                                    activeTargetPhoto = activeTargetPhoto ?: photos.firstOrNull()
                                    if (photos.isNotEmpty()) currentSubScreen = dest else onPickCustomPhoto()
                                }
                                else -> currentSubScreen = dest
                            }
                        },
                        onOpenSettings = onOpenSettings
                    )
                }

                StudioSubScreen.AI_MAGIC -> {
                    AiMagicStudioScreen(
                        photos = photos,
                        initialPhoto = activeTargetPhoto ?: photos.firstOrNull { !it.isVideo },
                        activeTheme = activeTheme,
                        onPickFromDevice = onPickCustomPhoto,
                        onSaveCreationBitmap = { bmp, title, album, prefix, type, tool, srcPath, recipe, mime ->
                            onSaveCreationBitmap(bmp, title, album, prefix, type, tool, srcPath, recipe, mime)
                        },
                        onSendToPhotoEditor = onSendBitmapToPhotoEditor,
                        onWorkspaceActiveChanged = { isAiMagicWorkspaceActive = it },
                        onBack = {
                            isAiMagicWorkspaceActive = false
                            currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
                        }
                    )
                }

                StudioSubScreen.PHOTO_EDITOR -> {
                    val target = activeTargetPhoto ?: photos.firstOrNull()
                    if (target != null) {
                        StudioEditorWorkspace(
                            photo = target,
                            allPhotos = photos,
                            onSelectPhoto = { chosen ->
                                resumedRecipeRaw = null
                                onConsumePendingEditorRecipe()
                                activeTargetPhoto = chosen
                            },
                            onPickFromDevice = onPickCustomPhoto,
                            initialTab = activeEditorTab,
                            initialRecipeRaw = resumedRecipeRaw,
                            onClose = {
                                resumedRecipeRaw = null
                                onConsumePendingEditorRecipe()
                                currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
                            },
                            onSaveEdits = { savedPhoto, cropRatio, customCropRect, rot, flipH, flipV, exp, bright, cont, sat, high, shad, temp, tint, vig, gr, fMat, fInt, smooth, saveCopy ->
                                onAdvancedSaveEdits(
                                    savedPhoto, cropRatio, customCropRect, rot, flipH, flipV,
                                    exp, bright, cont, sat, high, shad, temp, tint, vig, gr,
                                    fMat, fInt, smooth, saveCopy
                                )
                                resumedRecipeRaw = null
                                onConsumePendingEditorRecipe()
                                currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
                            }
                        )
                    } else {
                        currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
                    }
                }

                StudioSubScreen.CREATE_DESIGN -> {
                    CreativeDesignStudioScreen(
                        photos = photos,
                        initialPhoto = activeTargetPhoto ?: photos.firstOrNull { !it.isVideo },
                        activeTheme = activeTheme,
                        onLaunchCollageWorkspace = {
                            if (photos.size >= 2) currentSubScreen = StudioSubScreen.COLLAGE_MAKER
                            else onPickCustomPhoto()
                        },
                        onPickFromDevice = onPickCustomPhoto,
                        onSaveCreationBitmap = onSaveCreationBitmap,
                        onWorkspaceActiveChanged = { isDesignWorkspaceActive = it },
                        onBack = {
                            isDesignWorkspaceActive = false
                            currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
                        }
                    )
                }

                StudioSubScreen.COLLAGE_MAKER -> {
                    StudioCollageWorkspace(
                        allPhotos = photos,
                        onClose = { currentSubScreen = StudioSubScreen.CREATE_DESIGN },
                        onExportCollage = { photoPaths, layoutMode, aspectRatio, spacingDp, cornerRadiusDp, backgroundColorHex ->
                            onCreateCollage(photoPaths, layoutMode, aspectRatio, spacingDp, cornerRadiusDp, backgroundColorHex)
                            currentSubScreen = StudioSubScreen.MY_CREATIONS
                        }
                    )
                }

                StudioSubScreen.BATCH_STUDIO -> {
                    StudioBatchWorkspace(
                        allPhotos = photos,
                        initialMode = activeBatchMode,
                        onClose = {
                            onClearBatchResult()
                            currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME
                        },
                        onExecuteBatch = { targets, mode, presetId, cropRatio, filterIntensity, rotationDegrees ->
                            onExecuteBatch(targets, mode, presetId, cropRatio, filterIntensity, rotationDegrees)
                        },
                        onCompressBatch = { targets, format, quality, scalePercent, preserveExif ->
                            onCompressBatch(targets, format, quality, scalePercent, preserveExif)
                        },
                        batchProgress = batchProgress,
                        onCancelBatch = onCancelBatch,
                        onClearBatchResult = onClearBatchResult
                    )
                }

                StudioSubScreen.MY_CREATIONS -> {
                    MyCreationsScreen(
                        projects = creativeProjects,
                        photos = photos,
                        activeTheme = activeTheme,
                        onOpenProjectOutput = { project ->
                            val targetPath = project.outputPhotoPath.ifBlank { project.sourcePhotoPath }
                            val match = photos.firstOrNull { it.filePath == targetPath || it.filePath == project.sourcePhotoPath }
                            if (match != null) {
                                onPhotoClick(match)
                            }
                        },
                        onResumeProject = { project ->
                            val match = photos.firstOrNull {
                                it.filePath == project.sourcePhotoPath || it.filePath == project.outputPhotoPath
                            } ?: photos.firstOrNull { !it.isVideo }
                            if (match != null) {
                                activeTargetPhoto = match
                            }
                            when (project.type) {
                                CreativeProjectTypes.AI -> currentSubScreen = StudioSubScreen.AI_MAGIC
                                CreativeProjectTypes.DESIGN -> currentSubScreen = StudioSubScreen.CREATE_DESIGN
                                CreativeProjectTypes.COLLAGE -> currentSubScreen = StudioSubScreen.COLLAGE_MAKER
                                CreativeProjectTypes.BATCH -> currentSubScreen = StudioSubScreen.BATCH_STUDIO
                                else -> {
                                    resumedRecipeRaw = project.recipeJson.takeIf { it.isNotBlank() }
                                    currentSubScreen = StudioSubScreen.PHOTO_EDITOR
                                }
                            }
                        },
                        onRenameProject = onRenameCreativeProject,
                        onDuplicateProject = onDuplicateCreativeProject,
                        onDeleteProject = onDeleteCreativeProject,
                        onShareOutputPath = ::shareFilePath,
                        onStartCreating = { currentSubScreen = StudioSubScreen.AI_MAGIC },
                        onBack = { currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME }
                    )
                }

                StudioSubScreen.SMART_UTILITIES -> {
                    SmartUtilitiesScreen(
                        photos = photos,
                        activeTheme = activeTheme,
                        vaultPhotosCount = vaultPhotos.size,
                        trashedPhotosCount = trashedPhotos.size,
                        onOpenCompression = { target ->
                            activeTargetPhoto = target ?: photos.firstOrNull()
                            if (photos.isNotEmpty()) currentSubScreen = StudioSubScreen.COMPRESSION_STUDIO
                            else onPickCustomPhoto()
                        },
                        onOpenBatchMode = { mode ->
                            activeBatchMode = mode
                            if (photos.isNotEmpty()) currentSubScreen = StudioSubScreen.BATCH_STUDIO
                            else onPickCustomPhoto()
                        },
                        onOpenCombineScreenshots = { currentSubScreen = StudioSubScreen.COMBINE_SCREENSHOTS },
                        onOpenRawEditor = {
                            activeTargetPhoto = activeTargetPhoto ?: photos.firstOrNull()
                            if (photos.isNotEmpty()) currentSubScreen = StudioSubScreen.RAW_EDITOR
                            else onPickCustomPhoto()
                        },
                        onOpenCompare = onOpenCompare,
                        onOpenWatermark = onOpenWatermark,
                        onOpenExifFrameStudio = {
                            val resolved = activeTargetPhoto ?: photos.firstOrNull()
                            if (resolved != null) exifFrameTargetPhoto = resolved else onPickCustomPhoto()
                        },
                        onOpenVault = { currentSubScreen = StudioSubScreen.PRIVATE_VAULT },
                        onOpenRecycleBin = { currentSubScreen = StudioSubScreen.RECYCLE_BIN },
                        onBack = { currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME }
                    )
                }

                StudioSubScreen.COMPRESSION_STUDIO -> {
                    StudioCompressionWorkspace(
                        initialPhoto = activeTargetPhoto ?: photos.firstOrNull(),
                        allPhotos = photos,
                        onClose = { currentSubScreen = StudioSubScreen.SMART_UTILITIES },
                        onCompressPhotos = { targets, format, quality, scalePercent, preserveExif ->
                            onCompressBatch(targets, format, quality, scalePercent, preserveExif)
                            currentSubScreen = StudioSubScreen.SMART_UTILITIES
                        }
                    )
                }

                StudioSubScreen.RAW_EDITOR -> {
                    StudioRawWorkspace(
                        initialPhoto = activeTargetPhoto ?: photos.firstOrNull(),
                        allPhotos = photos,
                        onClose = { currentSubScreen = StudioSubScreen.SMART_UTILITIES },
                        onExportRawAsJpeg = { targetPhoto, kelvin, tint, exposure, high, shadow, chroma ->
                            onDevelopRaw(targetPhoto, kelvin, tint, exposure, high, shadow, chroma)
                            currentSubScreen = StudioSubScreen.MY_CREATIONS
                        }
                    )
                }

                StudioSubScreen.COMBINE_SCREENSHOTS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StudioSubScreenBackHeader(
                            title = "Screenshot Stitching",
                            activeTheme = activeTheme,
                            onBack = { currentSubScreen = StudioSubScreen.SMART_UTILITIES }
                        )
                        CombineScreenshotsStudioScreen(
                            photos = photos,
                            activeTheme = activeTheme,
                            preselectedPhotoId = preselectedPhotoId,
                            isExporting = isExportingCombined,
                            onConsumePreselectedPhoto = onConsumePreselectedPhoto,
                            onPickFromDevice = onPickCustomPhoto,
                            onSaveCombinedCopy = onSaveCombinedScreenshots
                        )
                    }
                }

                StudioSubScreen.PRIVATE_VAULT -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StudioSubScreenBackHeader(
                            title = "Private Vault",
                            activeTheme = activeTheme,
                            onBack = { currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME }
                        )
                        VaultScreen(
                            isUnlocked = isVaultUnlocked,
                            hasCustomPin = hasCustomVaultPin,
                            vaultPhotos = vaultPhotos,
                            biometricEnabled = vaultBiometricEnabled,
                            onToggleBiometric = onToggleVaultBiometric,
                            onAttemptUnlock = onAttemptUnlockVault,
                            onQuickUnlock = onQuickUnlockVault,
                            onLockVault = onLockVault,
                            onChangePin = onChangeVaultPin,
                            onPhotoClick = onPhotoClick,
                            onUnhidePhoto = onUnhideVaultPhoto
                        )
                    }
                }

                StudioSubScreen.RECYCLE_BIN -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StudioSubScreenBackHeader(
                            title = "Recycle Bin",
                            activeTheme = activeTheme,
                            onBack = { currentSubScreen = StudioSubScreen.CREATIVE_LAB_HOME }
                        )
                        RecycleBinScreen(
                            trashedPhotos = trashedPhotos,
                            onRestorePhoto = onRestoreTrashPhoto,
                            onDeletePermanently = onDeletePermanently,
                            onEmptyTrash = onEmptyTrash
                        )
                    }
                }
            }
        }

        if (showHeroPhotoPicker) {
            StudioPhotoPickerSheet(
                photos = photos,
                selectedIds = setOfNotNull(activeTargetPhoto?.id),
                isMultiSelect = false,
                title = "Choose a Photo to Edit",
                onDismiss = { showHeroPhotoPicker = false },
                onSelectSinglePhoto = { chosen ->
                    activeTargetPhoto = chosen
                    showHeroPhotoPicker = false
                    currentSubScreen = StudioSubScreen.PHOTO_EDITOR
                },
                onPickFromDevice = {
                    showHeroPhotoPicker = false
                    onPickCustomPhoto()
                },
                onCaptureCamera = {
                    showHeroPhotoPicker = false
                    onTakeCameraPhoto()
                }
            )
        }

        val frameTarget = exifFrameTargetPhoto
        if (frameTarget != null) {
            var selectedFrameStyle by remember(frameTarget.id) { mutableStateOf("Editorial Cream") }
            var stampExif by remember(frameTarget.id) { mutableStateOf(true) }
            var ageBadgeText by remember(frameTarget.id) {
                mutableStateOf(frameTarget.milestoneSticker.ifBlank { "" })
            }
            val frameStyles = listOf(
                "Editorial Cream",
                "Museum White Mat",
                "35mm Film",
                "Gold Gallery",
                "Obsidian Mat"
            )

            AlertDialog(
                onDismissRequest = { exifFrameTargetPhoto = null },
                containerColor = activeTheme.surface,
                titleContentColor = activeTheme.textPrimary,
                textContentColor = activeTheme.textPrimary,
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "EXIF Frame Print",
                            fontWeight = FontWeight.ExtraBold,
                            color = activeTheme.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { showExifFramePhotoPicker = true }) {
                            Text("Select", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        frameStyles.forEach { style ->
                            val selected = selectedFrameStyle == style
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) activeTheme.primaryAccent else activeTheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedFrameStyle = style }
                            ) {
                                Text(
                                    text = style,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Stamp Camera EXIF Metadata", style = MaterialTheme.typography.labelLarge, color = activeTheme.textPrimary)
                            Switch(checked = stampExif, onCheckedChange = { stampExif = it })
                        }
                        OutlinedTextField(
                            value = ageBadgeText,
                            onValueChange = { ageBadgeText = it },
                            label = { Text("Optional Keepsake Stamp") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onCreateFramedPhoto(frameTarget, selectedFrameStyle, stampExif, ageBadgeText.trim())
                            exifFrameTargetPhoto = null
                        }
                    ) {
                        Text("Export")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { exifFrameTargetPhoto = null }) {
                        Text("Cancel", color = activeTheme.textSecondary)
                    }
                }
            )
        }

        if (showExifFramePhotoPicker) {
            StudioPhotoPickerSheet(
                photos = photos,
                selectedIds = setOfNotNull(exifFrameTargetPhoto?.id),
                isMultiSelect = false,
                title = "Select Photo for EXIF Frame",
                onDismiss = { showExifFramePhotoPicker = false },
                onSelectSinglePhoto = { chosen ->
                    exifFrameTargetPhoto = chosen
                    activeTargetPhoto = chosen
                    showExifFramePhotoPicker = false
                },
                onPickFromDevice = {
                    showExifFramePhotoPicker = false
                    onPickCustomPhoto()
                }
            )
        }
    }
}

@Composable
private fun StudioSubScreenBackHeader(
    title: String,
    activeTheme: CompleteUiThemeSpec,
    onBack: () -> Unit
) {
    Surface(
        color = activeTheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .background(activeTheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("studio_subscreen_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Studio",
                    tint = activeTheme.textPrimary
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = activeTheme.textPrimary
            )
        }
    }
}
