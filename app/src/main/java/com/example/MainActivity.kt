package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.ai.AiModelManagerSheet
import com.example.data.AlbumSortOption
import com.example.data.GridDensity
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.data.formatBytes
import com.example.service.configureAppCheck
import com.example.ui.GalleryTab
import com.example.ui.GalleryViewModel
import com.example.ui.screens.AlbumsGridScreen
import com.example.ui.screens.BentoCollageMakerSheet
import com.example.ui.screens.CompleteUiDesignSwitcherCard
import com.example.ui.screens.ExifMetadataBottomSheet
import com.example.ui.screens.LittleMemoriesScreen
import com.example.ui.screens.MoveOrCopyAlbumDialog
import com.example.ui.screens.PhotoCompareBottomSheet
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.PhotoLightboxScreen
import com.example.ui.screens.TimelineScreen
import com.example.ui.screens.WatermarkStudioSheet
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.CompleteUiThemeSpec
import com.example.ui.theme.GalleryLayoutStyle
import com.example.ui.theme.SimpleGalleryTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import java.io.File

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Tune
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ui.screens.GrowthTimelineScreen
import com.example.ui.screens.GrowthTimelineSetupBottomSheet
import com.example.ui.screens.MemoriesTabScreen
import com.example.ui.screens.PeopleDirectoryScreen
import com.example.ui.screens.PersonDetailScreen
import com.example.ui.screens.QuickCleanTriageOverlay
import com.example.ui.screens.RichSearchOverlay
import com.example.ui.screens.SettingsBottomSheet
import com.example.ui.screens.StudioTabScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Hardware-accelerated Coil ImageLoader: Android 10+ MediaStore.loadThumbnail,
        // balanced 25% memory cache (no duplicate second LRU cache), 200MB disk cache,
        // CPU-core-aware bounded decoders so scrolling never starves UI/render threads.
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val decodeDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(cpuCores.coerceIn(2, 4))
        val fetchDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(cpuCores.coerceIn(3, 5))
        val imageLoader = ImageLoader.Builder(this)
            .components {
                add(com.example.data.MediaStoreThumbnailFetcher.Factory(this@MainActivity))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .fetcherDispatcher(fetchDispatcher)
            .decoderDispatcher(decodeDispatcher)
            .allowHardware(true)
            .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
        Coil.setImageLoader(imageLoader)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val context = LocalContext.current
            val galleryViewModel: GalleryViewModel = viewModel(
                factory = GalleryViewModel.Factory(context)
            )
            val activeTheme by galleryViewModel.activeTheme.collectAsStateWithLifecycle()
            val systemInDark = isSystemInDarkTheme()
            LaunchedEffect(systemInDark) {
                galleryViewModel.setSystemInDarkTheme(systemInDark)
            }

            LaunchedEffect(activeTheme.isLight) {
                if (activeTheme.isLight) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    )
                }
            }

            SimpleGalleryTheme(themeSpec = activeTheme) {
                SimpleGalleryApp(viewModel = galleryViewModel)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.example.data.ThumbnailMemoryCache.trimMemory(level)
        val memCache = Coil.imageLoader(this).memoryCache
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                memCache?.clear()
            }
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
                memCache?.trimMemory(level)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.example.data.ThumbnailMemoryCache.clear()
        Coil.imageLoader(this).memoryCache?.clear()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun SimpleGalleryApp(viewModel: GalleryViewModel) {
    val context = LocalContext.current
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
    val themeFilterCategory by viewModel.themeFilterCategory.collectAsStateWithLifecycle()
    val isThemeSwitcherExpanded by viewModel.isThemeSwitcherExpanded.collectAsStateWithLifecycle()
    val isSearchExpanded by viewModel.isSearchExpanded.collectAsStateWithLifecycle()
    val isCompareModalOpen by viewModel.isCompareModalOpen.collectAsStateWithLifecycle()
    val isCollageModalOpen by viewModel.isCollageModalOpen.collectAsStateWithLifecycle()
    val isWatermarkModalOpen by viewModel.isWatermarkModalOpen.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val allVisiblePhotos by viewModel.allVisiblePhotos.collectAsStateWithLifecycle()
    val filteredPhotos by viewModel.filteredPhotos.collectAsStateWithLifecycle()
    val dateGroupedPhotos by viewModel.dateGroupedPhotos.collectAsStateWithLifecycle()
    // Hoisted grid states preserve exact scroll position across tab switches & lightbox open/close
    val timelineGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val albumsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val vaultPhotos by viewModel.vaultPhotos.collectAsStateWithLifecycle()
    val trashedPhotos by viewModel.trashedPhotos.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val smartAlbums by viewModel.smartAlbums.collectAsStateWithLifecycle()
    val memoryCollections by viewModel.memoryCollections.collectAsStateWithLifecycle()
    val albumSortOption by viewModel.albumSortOption.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val milestones by viewModel.milestones.collectAsStateWithLifecycle()
    val creativeProjects by viewModel.creativeProjects.collectAsStateWithLifecycle()
    val studioSubScreenName by viewModel.studioSubScreenName.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val selectedAccentId by viewModel.selectedAccentId.collectAsStateWithLifecycle()
    val useRoundedThumbnails by viewModel.useRoundedThumbnails.collectAsStateWithLifecycle()
    val faceClusteringEnabled by viewModel.faceClusteringEnabled.collectAsStateWithLifecycle()
    val faceIndexingState by viewModel.faceIndexingUiState.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedPhotoIds.collectAsStateWithLifecycle()
    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val activeLightboxId by viewModel.activeLightboxPhotoId.collectAsStateWithLifecycle()
    val inspectedExifPhotoId by viewModel.inspectedExifPhotoId.collectAsStateWithLifecycle()
    val editingPhoto by viewModel.editingPhoto.collectAsStateWithLifecycle()
    val editorInitialTab by viewModel.editorInitialTab.collectAsStateWithLifecycle()
    val isCombiningScreenshots by viewModel.isCombiningScreenshots.collectAsStateWithLifecycle()
    val preselectedStudioPhotoId by viewModel.preselectedStudioPhotoId.collectAsStateWithLifecycle()
    val batchProgress by viewModel.batchProgress.collectAsStateWithLifecycle()
    val pendingEditorRecipeJson by viewModel.pendingEditorRecipeJson.collectAsStateWithLifecycle()
    val photoForMemoryComposer by viewModel.photoForMemoryComposer.collectAsStateWithLifecycle()
    val isSlideshowPlaying by viewModel.isSlideshowPlaying.collectAsStateWithLifecycle()
    val slideshowIntervalSec by viewModel.slideshowIntervalSec.collectAsStateWithLifecycle()
    val activeHistogram by viewModel.activeHistogram.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val hasCustomVaultPin by viewModel.hasCustomVaultPin.collectAsStateWithLifecycle()
    val vaultBiometricEnabled by viewModel.vaultBiometricEnabled.collectAsStateWithLifecycle()
    val personClusters by viewModel.personClusters.collectAsStateWithLifecycle()
    val photoFaceTags by viewModel.photoFaceTags.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val aiOrganizerUiState by viewModel.aiOrganizerUiState.collectAsStateWithLifecycle()
    val aiRecentResults by viewModel.aiRecentResults.collectAsStateWithLifecycle()
    val aiMoveIntoCategoryAlbums by viewModel.aiMoveIntoCategoryAlbums.collectAsStateWithLifecycle()
    val aiAutoTagOnImport by viewModel.aiAutoTagOnImport.collectAsStateWithLifecycle()
    val isSyncingDeviceGallery by viewModel.isSyncingDeviceGallery.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showBatchAlbumDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFreeModelManagerSheet by remember { mutableStateOf(false) }
    var showThemeCatalogDialog by remember { mutableStateOf(false) }
    var isDiaryOpen by remember { mutableStateOf(false) }
    var photosPendingPermanentDelete by remember { mutableStateOf<List<PhotoEntity>>(emptyList()) }
    var isStudioWorkspaceActive by remember { mutableStateOf(false) }
    var isSearchOverlayOpen by remember { mutableStateOf(false) }
    var isQuickCleanOpen by remember { mutableStateOf(false) }
    var isPeopleDirectoryOpen by remember { mutableStateOf(false) }
    var activePersonId by remember { mutableStateOf<Long?>(null) }
    var activeGrowthPersonId by remember { mutableStateOf<Long?>(null) }
    var showGrowthSetupForPersonId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbarMessage()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkFullMediaReadPermission(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun checkMediaReadPermission(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fullGranted = checkFullMediaReadPermission(ctx)
            val partialGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ContextCompat.checkSelfPermission(
                    ctx,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                false
            }
            fullGranted || partialGranted
        } else {
            checkFullMediaReadPermission(ctx)
        }
    }

    val primaryReadMediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val mediaPermissionsList = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    var systemPermissionGranted by remember { mutableStateOf(checkMediaReadPermission(context)) }

    val mediaPermissionState = rememberPermissionState(
        permission = primaryReadMediaPermission
    ) { isGranted ->
        val nowGranted = isGranted || checkMediaReadPermission(context)
        systemPermissionGranted = nowGranted
        if (nowGranted) {
            viewModel.syncDeviceGalleryAutomatically(silent = false)
        }
    }

    val multipleMediaPermissionsState = rememberMultiplePermissionsState(
        permissions = mediaPermissionsList
    ) { permissionsMap ->
        val nowGranted = permissionsMap.values.any { it } || checkMediaReadPermission(context)
        systemPermissionGranted = nowGranted
        if (nowGranted) {
            viewModel.syncDeviceGalleryAutomatically(silent = false)
        }
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsMap ->
        val nowGranted = permissionsMap.values.any { it } || checkMediaReadPermission(context)
        systemPermissionGranted = nowGranted
        if (nowGranted) {
            viewModel.syncDeviceGalleryAutomatically(silent = false)
        }
    }

    val hasMediaPermission = mediaPermissionState.status.isGranted ||
        multipleMediaPermissionsState.permissions.any { it.status.isGranted } ||
        systemPermissionGranted
    val shouldShowPermissionRationale = mediaPermissionState.status.shouldShowRationale ||
        multipleMediaPermissionsState.shouldShowRationale

    val requestMediaPermissions: () -> Unit = {
        try {
            runtimePermissionLauncher.launch(mediaPermissionsList.toTypedArray())
        } catch (_: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                multipleMediaPermissionsState.launchMultiplePermissionRequest()
            } else {
                mediaPermissionState.launchPermissionRequest()
            }
        }
    }

    val openAppPermissionSettings: () -> Unit = {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.postMessage("Unable to open app permission settings")
        }
    }

    val triggerRescanDeviceGallery: () -> Unit = {
        if (!checkFullMediaReadPermission(context)) {
            requestMediaPermissions()
        }
        viewModel.syncDeviceGalleryAutomatically(silent = false)
    }

    // Observe permission state transitions and only run a visible rescan when permission newly transitions from denied -> granted
    var previousPermissionGranted by remember { mutableStateOf(checkMediaReadPermission(context)) }
    LaunchedEffect(mediaPermissionState.status.isGranted, hasMediaPermission) {
        val currentlyGranted = mediaPermissionState.status.isGranted || hasMediaPermission
        if (currentlyGranted) {
            systemPermissionGranted = true
            if (!previousPermissionGranted) {
                previousPermissionGranted = true
                viewModel.syncDeviceGalleryAutomatically(silent = false)
            }
        }
    }

    // Automatically request READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE on launch if not yet granted
    LaunchedEffect(Unit) {
        if (checkMediaReadPermission(context)) {
            systemPermissionGranted = true
            previousPermissionGranted = true
        } else {
            requestMediaPermissions()
        }
    }

    // Automatically sync device photos whenever the user returns to the app (e.g. after granting in Settings or taking a photo)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = checkMediaReadPermission(context)
                val wasGranted = systemPermissionGranted
                systemPermissionGranted = granted
                if (granted || mediaPermissionState.status.isGranted) {
                    viewModel.syncDeviceGalleryAutomatically(silent = wasGranted)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Zero-permission Android Photo Picker Launcher (Up to 50 personal photos at once)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importDevicePhotos(uris)
        }
    }

    // System Document / File Browser Launcher for personal image files in Downloads/Folders
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importDevicePhotos(uris)
        }
    }

    // Quick Camera Capture Launcher for testing with a live camera shot
    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.saveCameraCapture(bitmap)
        }
    }

    val launchPhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFileBrowser = {
        documentPickerLauncher.launch(arrayOf("image/*"))
    }

    val launchCameraCapture = {
        cameraPreviewLauncher.launch(null)
    }

    // Clear multi-select on Back press
    if (selectedIds.isNotEmpty() || isSelectionMode) {
        BackHandler { viewModel.clearSelection() }
    } else if (currentTab != GalleryTab.PICS) {
        BackHandler { viewModel.selectTab(GalleryTab.PICS) }
    }

    // 1. Full-screen Darkroom Photo Editor & Interactive Crop Studio
    val currentEditingPhoto = editingPhoto
    if (currentEditingPhoto != null) {
        PhotoEditorScreen(
            photo = currentEditingPhoto,
            initialTab = editorInitialTab,
            onCancel = { viewModel.closePhotoEditor() },
            onSaveEdits = { preset, brightness, contrast, saturation, rot, flipH, flipV, crop, copy, customCropBounds ->
                viewModel.applyPhotoEdits(
                    original = currentEditingPhoto,
                    preset = preset,
                    brightness = brightness,
                    contrast = contrast,
                    saturation = saturation,
                    rotationDegrees = rot,
                    flipHorizontal = flipH,
                    flipVertical = flipV,
                    cropRatio = crop,
                    customCropBounds = customCropBounds,
                    saveAsCopy = copy
                )
            }
        )
        return
    }

    // 2. Full-screen Lightbox Viewer & Slideshow
    val activePhoto = remember(activeLightboxId, allVisiblePhotos, vaultPhotos) {
        if (activeLightboxId == null) null
        else (allVisiblePhotos + vaultPhotos).firstOrNull { it.id == activeLightboxId }
    }

    if (activePhoto != null) {
        val lightboxList = remember(
            activePhoto.id,
            activePhoto.isVaultLocked,
            activeGrowthPersonId,
            activePersonId,
            photoFaceTags,
            filteredPhotos,
            allVisiblePhotos,
            vaultPhotos
        ) {
            when {
                activePhoto.isVaultLocked -> vaultPhotos.ifEmpty { listOf(activePhoto) }
                activeGrowthPersonId != null -> {
                    val taggedIds = photoFaceTags
                        .filter { it.personId == activeGrowthPersonId }
                        .map { it.photoId }
                        .toSet()
                    val personList = allVisiblePhotos.filter { it.id in taggedIds }
                    if (personList.any { it.id == activePhoto.id }) personList else listOf(activePhoto)
                }
                activePersonId != null -> {
                    val taggedIds = photoFaceTags
                        .filter { it.personId == activePersonId }
                        .map { it.photoId }
                        .toSet()
                    val personList = allVisiblePhotos.filter { it.id in taggedIds }
                    if (personList.any { it.id == activePhoto.id }) personList else listOf(activePhoto)
                }
                filteredPhotos.any { it.id == activePhoto.id } -> filteredPhotos
                allVisiblePhotos.any { it.id == activePhoto.id } -> allVisiblePhotos
                else -> listOf(activePhoto)
            }
        }
        PhotoLightboxScreen(
            photo = activePhoto,
            currentList = lightboxList,
            albums = albums,
            histogram = activeHistogram,
            isSlideshowPlaying = isSlideshowPlaying,
            slideshowIntervalSec = slideshowIntervalSec,
            onClose = { viewModel.closeLightbox() },
            onSelectPhoto = { nextPhoto -> viewModel.openLightbox(nextPhoto, isSlideshowPlaying) },
            onToggleSlideshow = { viewModel.toggleSlideshow() },
            onCycleSlideshowInterval = { viewModel.cycleSlideshowInterval() },
            onToggleFavorite = { viewModel.toggleFavorite(it) },
            onOpenEditor = { viewModel.openPhotoEditor(it) },
            onCreateMemory = { viewModel.openMemoryComposerWithPhoto(it) },
            onSharePhoto = { shareLocalPhoto(context, it, viewModel::postMessage) },
            onMoveOrCopyAlbum = { targetPhoto, targetAlbum, copy ->
                viewModel.movePhotosToAlbum(listOf(targetPhoto.id), targetAlbum, copy)
            },
            onToggleVaultLock = { targetPhoto ->
                viewModel.setVaultLocked(listOf(targetPhoto.id), !targetPhoto.isVaultLocked)
            },
            onMoveToTrash = { targetPhoto ->
                viewModel.moveToTrash(listOf(targetPhoto.id))
            },
            onUpdateMetadata = { targetPhoto, title, album, tags, notes, loc, cam, aper, shut, iso, focal ->
                viewModel.updatePhotoMetadata(
                    photo = targetPhoto,
                    title = title,
                    album = album,
                    tags = tags,
                    notes = notes,
                    location = loc,
                    cameraModel = cam,
                    aperture = aper,
                    shutterSpeed = shut,
                    iso = iso,
                    focalLength = focal
                )
            },
            onAnalyzeWithAi = { targetPhoto ->
                viewModel.startAiAnalyzeSinglePhoto(targetPhoto)
            },
            onOpenCollageStudio = {
                viewModel.closeLightbox()
                viewModel.openCollageModal()
            },
            onApplyQuickLut = { targetPhoto, preset, saveCopy ->
                viewModel.applyQuickLutPreset(targetPhoto, preset, saveCopy)
            },
            onShrinkPhoto = { targetPhoto, scaleFactor, quality, replaceOriginal ->
                viewModel.shrinkAndOptimizePhoto(targetPhoto, scaleFactor, quality, replaceOriginal)
            },
            onCreateFramedPhoto = { targetPhoto, frameStyle, includeExif ->
                viewModel.createFramedPhoto(targetPhoto, frameStyle, includeExif)
            },
            onStampWatermark = { targetPhoto, watermarkText, includeExif ->
                viewModel.createWatermarkedPhoto(targetPhoto, watermarkText, includeExif)
            },
            onQuickRotate90 = { targetPhoto ->
                viewModel.quickRotatePhoto90(targetPhoto)
            },
            onDuplicatePhoto = { targetPhoto ->
                viewModel.duplicatePhoto(targetPhoto)
            },
            onOpenCompare = {
                viewModel.closeLightbox()
                viewModel.openCompareModal()
            },
            onOpenCropStudio = { targetPhoto ->
                viewModel.openPhotoCropStudio(targetPhoto)
            },
            onDeletePermanently = { targetPhoto ->
                viewModel.permanentlyDelete(listOf(targetPhoto.id))
            },
            faceTags = photoFaceTags,
            personClusters = personClusters,
            onStripExifAndShare = { targetPhoto ->
                viewModel.prepareExifStrippedShare(targetPhoto) { strippedFile ->
                    if (strippedFile != null) {
                        shareStrippedFile(context, strippedFile, targetPhoto.title, viewModel::postMessage)
                    } else {
                        viewModel.postMessage("Unable to strip EXIF metadata for sharing")
                    }
                }
            },
            onOpenPersonDetail = { person ->
                activePersonId = person.id
                viewModel.closeLightbox()
            },
            onOpenAiMagic = { targetPhoto ->
                viewModel.openAiMagicWithPhoto(targetPhoto)
            }
        )
        return
    }

    // 3. Main Gallery Archive Scaffold with Floating Pill Bottom Dock (No duplicate upper bar)
    Scaffold(
        containerColor = activeTheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideDirection = if (forward) 1 else -1
                    (slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.14f * slideDirection).toInt() }
                    ) + fadeIn(animationSpec = tween(220)) + scaleIn(
                        initialScale = 0.97f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )) togetherWith (slideOutHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        targetOffsetX = { fullWidth -> -(fullWidth * 0.10f * slideDirection).toInt() }
                    ) + fadeOut(animationSpec = tween(160)) + scaleOut(
                        targetScale = 0.97f,
                        animationSpec = tween(160)
                    ))
                },
                label = "main_gallery_tab_transition",
                modifier = Modifier.fillMaxSize()
            ) { targetTab ->
                when (targetTab) {
                    GalleryTab.PICS -> {
                        TimelineScreen(
                            photos = filteredPhotos,
                            activeTheme = activeTheme,
                            themeFilterCategory = themeFilterCategory,
                            isThemeSwitcherExpanded = isThemeSwitcherExpanded,
                            isSearchExpanded = isSearchExpanded,
                            filterState = filterState,
                            availableTags = availableTags,
                            selectedPhotoIds = selectedIds,
                            onSelectCompleteTheme = viewModel::selectCompleteTheme,
                            onSelectThemeCategory = viewModel::setThemeFilterCategory,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onSelectTag = viewModel::selectTagFilter,
                            onSelectSort = viewModel::updateSortOption,
                            onPhotoClick = { photo ->
                                if (isSelectionMode || selectedIds.isNotEmpty()) {
                                    viewModel.togglePhotoSelection(photo.id)
                                } else {
                                    viewModel.openLightbox(photo)
                                }
                            },
                            onPhotoLongClick = { photo ->
                                viewModel.togglePhotoSelection(photo.id)
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onStartSlideshow = {
                                filteredPhotos.firstOrNull()?.let { first ->
                                    viewModel.openLightbox(first, startSlideshow = true)
                                }
                            },
                            onImportClick = launchPhotoPicker,
                            onClearAlbumFilter = { viewModel.openAlbumDetail(null) },
                            onCycleLayoutStyle = { viewModel.pinchAdjustGridStyle(zoomIn = false) },
                            onSelectLayoutStyle = { viewModel.setLayoutStyleOverride(it) },
                            onSelectGridDensity = { viewModel.setGridDensity(it) },
                            onSelectSquareGridMode = { viewModel.setSquareGridMode(it) },
                            onPinchGridStyle = { zoomIn -> viewModel.pinchAdjustGridStyle(zoomIn) },
                            onOpenCollageStudio = { viewModel.openCollageModal() },
                            allPhotosForCategories = allVisiblePhotos,
                            aiOrganizerUiState = aiOrganizerUiState,
                            onStartAiOrganize = { viewModel.startAiOrganizeAllPhotos(onlyUntagged = false) },
                            onCancelAiOrganize = { viewModel.cancelAiOrganizerService() },
                            onDismissAiBanner = { viewModel.dismissAiOrganizerBanner() },
                            onInspectExif = { viewModel.openExifSheetForPhoto(it) },
                            onOpenDarkroom = { viewModel.openPhotoEditor(it) },
                            onOpenCropStudio = { viewModel.openPhotoCropStudio(it) },
                            onAssignCategory = viewModel::assignPhotoCategory,
                            onQuickRotate90 = viewModel::quickRotatePhoto90,
                            onDuplicatePhoto = viewModel::duplicatePhoto,
                            onMoveToVault = { viewModel.setVaultLocked(listOf(it.id), true) },
                            onMoveToTrash = { viewModel.moveToTrash(listOf(it.id)) },
                            onFavoriteDateGroup = viewModel::favoriteAllInList,
                            onToggleSelectDateGroup = viewModel::toggleDateGroupSelection,
                            onToggleHideScreenshots = viewModel::toggleHideScreenshotsFromMainFeed,
                            onToggleGroupByDate = viewModel::toggleGroupByRelativeDate,
                            onOpenWatermarkStudio = { viewModel.openWatermarkModal() },
                            onOpenCreateAlbum = { showCreateAlbumDialog = true },
                            onOpenSettings = { showSettingsDialog = true },
                            onToggleSearchBar = { viewModel.toggleSearchExpanded() },
                            hasMediaPermission = hasMediaPermission,
                            shouldShowPermissionRationale = shouldShowPermissionRationale,
                            onRequestMediaPermission = requestMediaPermissions,
                            onOpenAppSettings = openAppPermissionSettings,
                            isRefreshing = isSyncingDeviceGallery,
                            onSyncDeviceGallery = triggerRescanDeviceGallery,
                            onBrowseFilesClick = launchFileBrowser,
                            onTakeCameraPhotoClick = launchCameraCapture,
                            onClearSamplePhotos = viewModel::clearDefaultSamplePhotos,
                            onLoadSamplePhotos = viewModel::loadSampleDemoPhotos,
                            isSelectionMode = isSelectionMode || selectedIds.isNotEmpty(),
                            onToggleSelectionMode = { viewModel.toggleSelectionMode() },
                            onToggleSelectPhoto = { photo -> viewModel.togglePhotoSelection(photo.id) },
                            onSelectAllPhotos = {
                                if (selectedIds.size == filteredPhotos.size && filteredPhotos.isNotEmpty()) {
                                    viewModel.clearSelection()
                                } else {
                                    viewModel.selectAllCurrentPhotos(filteredPhotos)
                                }
                            },
                            onClearSelection = { viewModel.clearSelection() },
                            onRequestDeletePhotos = { targetPhotos ->
                                photosPendingPermanentDelete = targetPhotos
                            },
                            personClusters = personClusters,
                            onOpenQuickClean = {
                                if (filteredPhotos.isNotEmpty()) {
                                    isQuickCleanOpen = true
                                } else {
                                    viewModel.postMessage("Load photos first to start Quick Clean")
                                }
                            },
                            onOpenSearchOverlay = { isSearchOverlayOpen = true },
                            onOpenPersonDetail = { person -> activePersonId = person.id },
                            gridState = timelineGridState,
                            precomputedDateGroups = dateGroupedPhotos
                        )
                    }
                    GalleryTab.ALBUMS -> {
                        AnimatedContent(
                            targetState = filterState.selectedAlbumName,
                            transitionSpec = {
                                if (targetState != null) {
                                    (scaleIn(
                                        initialScale = 0.94f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    ) + fadeIn(tween(200))) togetherWith (scaleOut(
                                        targetScale = 1.04f,
                                        animationSpec = tween(160)
                                    ) + fadeOut(tween(160)))
                                } else {
                                    (scaleIn(
                                        initialScale = 1.04f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    ) + fadeIn(tween(200))) togetherWith (scaleOut(
                                        targetScale = 0.94f,
                                        animationSpec = tween(160)
                                    ) + fadeOut(tween(160)))
                                }
                            },
                            label = "album_detail_transition",
                            modifier = Modifier.fillMaxSize()
                        ) { selectedAlbum ->
                            if (selectedAlbum != null) {
                                TimelineScreen(
                                    photos = filteredPhotos,
                                    activeTheme = activeTheme,
                                    themeFilterCategory = themeFilterCategory,
                                    isThemeSwitcherExpanded = false,
                                    isSearchExpanded = isSearchExpanded,
                                    filterState = filterState,
                                    availableTags = availableTags,
                                    selectedPhotoIds = selectedIds,
                                    onSelectCompleteTheme = viewModel::selectCompleteTheme,
                                    onSelectThemeCategory = viewModel::setThemeFilterCategory,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSelectTag = viewModel::selectTagFilter,
                                    onSelectSort = viewModel::updateSortOption,
                                    onPhotoClick = { photo ->
                                        if (isSelectionMode || selectedIds.isNotEmpty()) {
                                            viewModel.togglePhotoSelection(photo.id)
                                        } else {
                                            viewModel.openLightbox(photo)
                                        }
                                    },
                                    onPhotoLongClick = { photo ->
                                        viewModel.togglePhotoSelection(photo.id)
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onStartSlideshow = {
                                        filteredPhotos.firstOrNull()?.let { first ->
                                            viewModel.openLightbox(first, startSlideshow = true)
                                        }
                                    },
                                    onImportClick = launchPhotoPicker,
                                    onClearAlbumFilter = { viewModel.openAlbumDetail(null) },
                                    onCycleLayoutStyle = { viewModel.pinchAdjustGridStyle(zoomIn = false) },
                                    onSelectLayoutStyle = { viewModel.setLayoutStyleOverride(it) },
                                    onSelectGridDensity = { viewModel.setGridDensity(it) },
                                    onSelectSquareGridMode = { viewModel.setSquareGridMode(it) },
                                    onPinchGridStyle = { zoomIn -> viewModel.pinchAdjustGridStyle(zoomIn) },
                                    onOpenCollageStudio = { viewModel.openCollageModal() },
                                    allPhotosForCategories = allVisiblePhotos,
                                    aiOrganizerUiState = aiOrganizerUiState,
                                    onStartAiOrganize = { viewModel.startAiOrganizeAllPhotos(onlyUntagged = false) },
                                    onCancelAiOrganize = { viewModel.cancelAiOrganizerService() },
                                    onDismissAiBanner = { viewModel.dismissAiOrganizerBanner() },
                                    onInspectExif = { viewModel.openExifSheetForPhoto(it) },
                                    onOpenDarkroom = { viewModel.openPhotoEditor(it) },
                                    onOpenCropStudio = { viewModel.openPhotoCropStudio(it) },
                                    onAssignCategory = viewModel::assignPhotoCategory,
                                    onQuickRotate90 = viewModel::quickRotatePhoto90,
                                    onDuplicatePhoto = viewModel::duplicatePhoto,
                                    onMoveToVault = { viewModel.setVaultLocked(listOf(it.id), true) },
                                    onMoveToTrash = { viewModel.moveToTrash(listOf(it.id)) },
                                    onFavoriteDateGroup = viewModel::favoriteAllInList,
                                    onToggleSelectDateGroup = viewModel::toggleDateGroupSelection,
                                    onToggleHideScreenshots = viewModel::toggleHideScreenshotsFromMainFeed,
                                    onToggleGroupByDate = viewModel::toggleGroupByRelativeDate,
                                    onOpenWatermarkStudio = { viewModel.openWatermarkModal() },
                                    onOpenCreateAlbum = { showCreateAlbumDialog = true },
                                    onOpenSettings = { showSettingsDialog = true },
                                    onToggleSearchBar = { viewModel.toggleSearchExpanded() },
                                    hasMediaPermission = hasMediaPermission,
                                    shouldShowPermissionRationale = shouldShowPermissionRationale,
                                    onRequestMediaPermission = requestMediaPermissions,
                                    onOpenAppSettings = openAppPermissionSettings,
                                    isRefreshing = isSyncingDeviceGallery,
                                    onSyncDeviceGallery = triggerRescanDeviceGallery,
                                    onBrowseFilesClick = launchFileBrowser,
                                    onTakeCameraPhotoClick = launchCameraCapture,
                                    onClearSamplePhotos = viewModel::clearDefaultSamplePhotos,
                                    onLoadSamplePhotos = viewModel::loadSampleDemoPhotos,
                                    isSelectionMode = isSelectionMode || selectedIds.isNotEmpty(),
                                    onToggleSelectionMode = { viewModel.toggleSelectionMode() },
                                    onToggleSelectPhoto = { photo -> viewModel.togglePhotoSelection(photo.id) },
                                    onSelectAllPhotos = {
                                        if (selectedIds.size == filteredPhotos.size && filteredPhotos.isNotEmpty()) {
                                            viewModel.clearSelection()
                                        } else {
                                            viewModel.selectAllCurrentPhotos(filteredPhotos)
                                        }
                                    },
                                    onClearSelection = { viewModel.clearSelection() },
                                    onRequestDeletePhotos = { targetPhotos ->
                                        photosPendingPermanentDelete = targetPhotos
                                    },
                                    personClusters = personClusters,
                                    onOpenQuickClean = {
                                        if (filteredPhotos.isNotEmpty()) {
                                            isQuickCleanOpen = true
                                        } else {
                                            viewModel.postMessage("No photos in this album yet")
                                        }
                                    },
                                    onOpenSearchOverlay = { isSearchOverlayOpen = true },
                                    onOpenPersonDetail = { person -> activePersonId = person.id },
                                    precomputedDateGroups = dateGroupedPhotos
                                )
                            } else {
                                AlbumsGridScreen(
                                    albums = albums,
                                    smartAlbums = smartAlbums,
                                    allPhotos = allVisiblePhotos,
                                    personClusters = personClusters,
                                    albumSortOption = albumSortOption,
                                    onSelectAlbumSort = viewModel::updateAlbumSortOption,
                                    onAlbumClick = { albumName ->
                                        viewModel.openAlbumDetail(albumName)
                                    },
                                    onCreateAlbumClick = { showCreateAlbumDialog = true },
                                    onOpenPeopleDirectory = { isPeopleDirectoryOpen = true },
                                    onOpenGrowthTimeline = { person -> activeGrowthPersonId = person.id },
                                    onOpenPersonDetail = { person -> activePersonId = person.id },
                                    onRenameAlbum = { oldName, newName -> viewModel.renameAlbum(oldName, newName) },
                                    onDeleteAlbumPreservingPhotos = { name -> viewModel.deleteAlbumPreservingPhotos(name) },
                                    gridState = albumsGridState
                                )
                            }
                        }
                    }
                    GalleryTab.MEMORIES -> {
                        if (isDiaryOpen) {
                            BackHandler { isDiaryOpen = false }
                            LittleMemoriesScreen(
                                memories = memories,
                                milestones = milestones,
                                availablePhotos = allVisiblePhotos,
                                initialComposerPhoto = photoForMemoryComposer,
                                onConsumeInitialComposerPhoto = { viewModel.consumePhotoForMemoryComposer() },
                                onSaveMemory = { viewModel.saveLittleMemory(it) },
                                onDeleteMemory = { viewModel.deleteLittleMemory(it) },
                                onTogglePinMemory = { viewModel.toggleMemoryPinned(it) },
                                onUnlockTimeCapsule = { viewModel.unlockTimeCapsule(it) },
                                onExportPolaroid = { viewModel.exportPolaroidKeepsake(it) },
                                onSaveMilestone = { viewModel.saveMilestoneReminder(it) },
                                onToggleMilestoneCompleted = { viewModel.toggleMilestoneCompleted(it) },
                                onDeleteMilestone = { viewModel.deleteMilestone(it) },
                                onOpenPhotoInLightbox = { path ->
                                    allVisiblePhotos.firstOrNull { it.filePath == path }?.let {
                                        viewModel.openLightbox(it)
                                    }
                                }
                            )
                        } else {
                            MemoriesTabScreen(
                                activeTheme = activeTheme,
                                collections = memoryCollections,
                                allPhotos = allVisiblePhotos,
                                persons = personClusters,
                                faceTags = photoFaceTags,
                                memories = memories,
                                milestones = milestones,
                                faceIndexingState = faceIndexingState,
                                onPhotoClick = { photo -> viewModel.openLightbox(photo) },
                                onOpenPeopleDirectory = { isPeopleDirectoryOpen = true },
                                onOpenPerson = { person -> activePersonId = person.id },
                                onOpenDiary = { isDiaryOpen = true }
                            )
                        }
                    }
                    GalleryTab.STUDIO -> {
                        Box(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            StudioTabScreen(
                                photos = allVisiblePhotos,
                                activeTheme = activeTheme,
                                preselectedPhotoId = preselectedStudioPhotoId,
                                isExportingCombined = isCombiningScreenshots,
                                onConsumePreselectedPhoto = viewModel::consumePreselectedStudioPhoto,
                                onSaveCombinedScreenshots = { selectedList, stitchConfig ->
                                    viewModel.combineScreenshots(selectedList, stitchConfig)
                                },
                                onAdvancedSaveEdits = { photo, cropRatio, customCropRect, rot, flipH, flipV, exp, bright, cont, sat, high, shad, temp, tint, vig, gr, fMat, fInt, smooth, saveCopy ->
                                    viewModel.applyAdvancedStudioEdits(
                                        original = photo,
                                        cropRatio = cropRatio,
                                        customCropRect = customCropRect,
                                        rotationDegrees = rot,
                                        flipH = flipH,
                                        flipV = flipV,
                                        exposure = exp,
                                        brightness = bright,
                                        contrast = cont,
                                        saturation = sat,
                                        highlights = high,
                                        shadows = shad,
                                        temperature = temp,
                                        tint = tint,
                                        vignette = vig,
                                        grain = gr,
                                        filterMatrix = fMat,
                                        filterIntensity = fInt,
                                        skinSmoothing = smooth,
                                        saveAsCopy = saveCopy
                                    )
                                },
                                onExecuteAiCutout = { targetPhoto ->
                                    viewModel.exportAiCutout(targetPhoto)
                                },
                                onExecuteAiInpaint = { targetPhoto, rects ->
                                    viewModel.exportAiInpaint(targetPhoto, rects)
                                },
                                onExecuteAiBgReplace = { targetPhoto, style ->
                                    viewModel.exportAiBgReplace(targetPhoto, style)
                                },
                                onExecuteAiRestore = { targetPhoto ->
                                    viewModel.exportAiRestoration(targetPhoto)
                                },
                                onExecuteAiSuperRes = { targetPhoto ->
                                    viewModel.exportAiSuperRes(targetPhoto)
                                },
                                onCompressBatch = { targets, format, quality, scalePercent, preserveExif ->
                                    viewModel.compressPhotosBatch(
                                        targets = targets,
                                        format = format,
                                        quality = quality,
                                        scalePercent = scalePercent,
                                        preserveExif = preserveExif
                                    )
                                },
                                onCreateCollage = { paths, mode, ratio, spacing, cornerRadius, bgHex ->
                                    viewModel.createAdvancedCollage(
                                        photoPaths = paths,
                                        layoutMode = mode,
                                        aspectRatio = ratio,
                                        spacingDp = spacing,
                                        cornerRadiusDp = cornerRadius,
                                        backgroundColorHex = bgHex
                                    )
                                },
                                onExecuteBatch = { targets, mode, presetId, cropRatio, filterIntensity, rotationDegrees ->
                                    viewModel.executeBatchStudioAction(
                                        targets = targets,
                                        mode = mode,
                                        presetId = presetId,
                                        cropRatio = cropRatio,
                                        filterIntensity = filterIntensity,
                                        rotationDegrees = rotationDegrees
                                    )
                                },
                                onDevelopRaw = { photo, kelvin, tint, exposure, high, shadow, chroma ->
                                    viewModel.exportRawDevelopedPhoto(
                                        photo = photo,
                                        kelvinTemp = kelvin,
                                        tint = tint,
                                        exposureEv = exposure,
                                        highlightRecovery = high,
                                        shadowRecovery = shadow,
                                        chromaDenoise = chroma
                                    )
                                },
                                onPickCustomPhoto = launchPhotoPicker,
                                onTakeCameraPhoto = launchCameraCapture,
                                onWorkspaceActiveChanged = { isStudioWorkspaceActive = it },
                                vaultPhotos = vaultPhotos,
                                trashedPhotos = trashedPhotos,
                                isVaultUnlocked = isVaultUnlocked,
                                hasCustomVaultPin = hasCustomVaultPin,
                                vaultBiometricEnabled = vaultBiometricEnabled,
                                onToggleVaultBiometric = viewModel::toggleVaultBiometric,
                                onAttemptUnlockVault = viewModel::attemptUnlockVault,
                                onQuickUnlockVault = viewModel::quickUnlockVault,
                                onLockVault = viewModel::lockVault,
                                onChangeVaultPin = viewModel::updateVaultPin,
                                onUnhideVaultPhoto = { photo ->
                                    viewModel.setVaultLocked(listOf(photo.id), false)
                                },
                                onRestoreTrashPhoto = { photo ->
                                    viewModel.restoreFromTrash(listOf(photo.id))
                                },
                                onDeletePermanently = { photo ->
                                    viewModel.permanentlyDelete(listOf(photo.id))
                                },
                                onEmptyTrash = { viewModel.emptyRecycleBin() },
                                onOpenCompare = { viewModel.openCompareModal() },
                                onOpenWatermark = { viewModel.openWatermarkModal() },
                                onCreateFramedPhoto = { photo, frameStyle, showExif, badgeText ->
                                    viewModel.createFramedPhoto(photo, frameStyle, showExif, badgeText)
                                },
                                onStartAiOrganizeAll = { onlyUntagged ->
                                    viewModel.startAiOrganizeAllPhotos(onlyUntagged)
                                },
                                aiOrganizerUiState = aiOrganizerUiState,
                                onPhotoClick = { photo -> viewModel.openLightbox(photo) },
                                creativeProjects = creativeProjects,
                                initialSubScreenName = studioSubScreenName,
                                onSubScreenChanged = viewModel::setStudioSubScreenName,
                                onSaveCreationBitmap = { bmp, title, album, prefix, type, tool, srcPath, recipe, mime ->
                                    viewModel.saveStudioCreationBitmap(
                                        bitmap = bmp,
                                        title = title,
                                        albumName = album,
                                        filePrefix = prefix,
                                        projectType = type,
                                        toolName = tool,
                                        sourcePhotoPath = srcPath,
                                        recipeJson = recipe,
                                        mimeType = mime
                                    )
                                },
                                onRecordCreativeProject = { title, type, srcPath, outPath, tool ->
                                    viewModel.saveCreativeProject(
                                        title = title,
                                        type = type,
                                        sourcePhotoPath = srcPath,
                                        outputPhotoPath = outPath,
                                        toolName = tool
                                    )
                                },
                                onRenameCreativeProject = viewModel::renameCreativeProject,
                                onDuplicateCreativeProject = viewModel::duplicateCreativeProject,
                                onDeleteCreativeProject = viewModel::deleteCreativeProject,
                                onOpenSettings = { showSettingsDialog = true },
                                batchProgress = batchProgress,
                                onCancelBatch = viewModel::cancelBatchProcessing,
                                onClearBatchResult = viewModel::clearBatchProgress,
                                pendingEditorRecipeJson = pendingEditorRecipeJson,
                                onConsumePendingEditorRecipe = viewModel::consumePendingEditorRecipe,
                                onSendBitmapToPhotoEditor = viewModel::sendBitmapToPhotoEditor
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedIds.isNotEmpty(),
                transitionSpec = {
                    (slideInVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        initialOffsetY = { it }
                    ) + fadeIn(tween(180)) + scaleIn(
                        initialScale = 0.92f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )) togetherWith (slideOutVertically(
                        animationSpec = tween(180),
                        targetOffsetY = { it }
                    ) + fadeOut(tween(150)) + scaleOut(
                        targetScale = 0.92f,
                        animationSpec = tween(150)
                    ))
                },
                label = "bottom_dock_mode_transition",
                modifier = Modifier.align(Alignment.BottomCenter)
            ) { hasSelection ->
                if (hasSelection) {
                    val selectedPhotosList = remember(allVisiblePhotos, vaultPhotos, selectedIds) {
                        (allVisiblePhotos + vaultPhotos).filter { it.id in selectedIds }
                    }
                    SelectedPhotosBottomActionDock(
                        selectedCount = selectedIds.size,
                        activeTheme = activeTheme,
                        onFavoriteSelected = { viewModel.toggleBatchFavoriteSelected(selectedPhotosList) },
                        onAiTagSelected = { viewModel.startAiAnalyzePhotosByIds(selectedIds.toList()) },
                        onCollageSelected = { viewModel.openCollageModal() },
                        onCompareSelected = { viewModel.openCompareModal() },
                        onShrinkSelected = { viewModel.batchShrinkPhotos(selectedIds.toList()) },
                        onWatermarkSelected = { viewModel.openWatermarkModal() },
                        onRotateSelected = {
                            selectedPhotosList.firstOrNull()?.let { viewModel.quickRotatePhoto90(it) }
                        },
                        onDuplicateSelected = {
                            selectedPhotosList.firstOrNull()?.let { viewModel.duplicatePhoto(it) }
                        },
                        onInspectExifSelected = {
                            selectedPhotosList.firstOrNull()?.let { viewModel.openExifSheetForPhoto(it) }
                        },
                        onMoveAlbumSelected = { showBatchAlbumDialog = true },
                        onShareSelected = {
                            shareSelectedPhotos(context, selectedPhotosList, viewModel::postMessage)
                        },
                        onVaultSelected = { viewModel.setVaultLocked(selectedIds.toList(), true) },
                        onTrashSelected = { viewModel.moveToTrash(selectedIds.toList()) },
                        onDeleteSelectedPermanently = {
                            if (selectedPhotosList.isNotEmpty()) {
                                photosPendingPermanentDelete = selectedPhotosList
                            }
                        },
                        onClearSelection = { viewModel.clearSelection() }
                    )
                } else if (!isStudioWorkspaceActive || currentTab != GalleryTab.STUDIO) {
                    FloatingGalleryBottomDock(
                        currentTab = currentTab,
                        activeTheme = activeTheme,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        }
    }

    // Confirmation Dialog for Deleting Selected Photos from Local Storage
    if (photosPendingPermanentDelete.isNotEmpty()) {
        val targetPhotos = photosPendingPermanentDelete
        val totalSelectedBytes = remember(targetPhotos) {
            targetPhotos.sumOf { it.sizeBytes }
        }
        AlertDialog(
            onDismissRequest = { photosPendingPermanentDelete = emptyList() },
            modifier = Modifier.testTag("delete_confirmation_dialog"),
            icon = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            },
            title = {
                Text(
                    text = if (targetPhotos.size == 1) {
                        "Delete Photo from Local Storage?"
                    } else {
                        "Delete ${targetPhotos.size} Selected Photos?"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (targetPhotos.size == 1) {
                            "Are you sure you want to permanently delete \"${targetPhotos.first().title}\" (${formatBytes(totalSelectedBytes)}) from your device's local storage? This action cannot be undone."
                        } else {
                            "Are you sure you want to permanently delete these ${targetPhotos.size} selected photos (${formatBytes(totalSelectedBytes)} total) from your device's local storage? This action cannot be undone."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = activeTheme.textSecondary
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_dialog_preview_strip")
                    ) {
                        items(targetPhotos.take(8), key = { it.id }) { photoItem ->
                            val delThumbModel = remember(photoItem.id, photoItem.filePath) {
                                PhotoImageProcessor.buildThumbnailRequest(context, photoItem.filePath, 160, 160)
                            }
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .size(64.dp)
                                    .border(1.dp, activeTheme.borderStroke, RoundedCornerShape(10.dp))
                            ) {
                                AsyncImage(
                                    model = delThumbModel,
                                    contentDescription = photoItem.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val ids = targetPhotos.map { it.id }
                            photosPendingPermanentDelete = emptyList()
                            viewModel.moveToTrash(ids)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("move_to_trash_instead_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Move to Recycle Bin Instead")
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        val ids = targetPhotos.map { it.id }
                        photosPendingPermanentDelete = emptyList()
                        viewModel.permanentlyDelete(ids)
                    },
                    modifier = Modifier.testTag("confirm_delete_photos_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (targetPhotos.size == 1) {
                            "Delete from Device"
                        } else {
                            "Delete ${targetPhotos.size} Photos"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { photosPendingPermanentDelete = emptyList() },
                    modifier = Modifier.testTag("cancel_delete_photos_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Interactive Bento Collage Maker Sheet
    if (isCollageModalOpen) {
        BentoCollageMakerSheet(
            photos = allVisiblePhotos,
            onDismiss = { viewModel.closeCollageModal() },
            onCreateCollage = { paths, title, layoutMode, bgHex ->
                viewModel.createBentoCollage(paths, title, layoutMode, bgHex)
            }
        )
    }

    // Organized Settings Bottom Sheet
    if (showSettingsDialog) {
        val totalLibraryBytes = remember(allVisiblePhotos) {
            allVisiblePhotos.sumOf { it.sizeBytes }
        }
        SettingsBottomSheet(
            activeTheme = activeTheme,
            themeMode = themeMode,
            selectedAccentId = selectedAccentId,
            gridDensity = filterState.gridDensity,
            useRoundedThumbnails = useRoundedThumbnails,
            groupByRelativeDate = filterState.groupByRelativeDate,
            hideScreenshotsFromMainFeed = filterState.hideScreenshotsFromMainFeed,
            aiAutoTagOnImport = aiAutoTagOnImport,
            aiMoveIntoCategoryAlbums = aiMoveIntoCategoryAlbums,
            faceClusteringEnabled = faceClusteringEnabled,
            vaultBiometricEnabled = vaultBiometricEnabled,
            totalPhotosCount = allVisiblePhotos.size,
            totalLibraryBytes = totalLibraryBytes,
            onDismiss = { showSettingsDialog = false },
            onSelectThemeMode = viewModel::setThemeMode,
            onSelectAccent = viewModel::setAccentSwatch,
            onOpenThemeCatalog = { showThemeCatalogDialog = true },
            onSelectGridDensity = viewModel::setGridDensity,
            onToggleRoundedThumbnails = viewModel::toggleRoundedThumbnails,
            onToggleGroupByDate = viewModel::toggleGroupByRelativeDate,
            onToggleHideScreenshots = viewModel::toggleHideScreenshotsFromMainFeed,
            onOpenFreeAiModels = { showFreeModelManagerSheet = true },
            onToggleAiAutoTagOnImport = viewModel::toggleAiAutoTagOnImport,
            onToggleAiMoveIntoCategoryAlbums = viewModel::toggleAiMoveIntoCategoryAlbums,
            onToggleFaceClustering = viewModel::toggleFaceClustering,
            onToggleVaultBiometric = viewModel::toggleVaultBiometric,
            onOpenVault = { viewModel.selectTab(GalleryTab.STUDIO) },
            onOpenRecycleBin = { viewModel.selectTab(GalleryTab.STUDIO) },
            onClearThumbnailCache = viewModel::clearThumbnailCache,
            onSyncDeviceGallery = { viewModel.syncDeviceGalleryAutomatically(silent = false) }
        )
    }

    if (showFreeModelManagerSheet) {
        AiModelManagerSheet(
            activeTheme = activeTheme,
            onDismiss = { showFreeModelManagerSheet = false }
        )
    }

    if (showThemeCatalogDialog) {
        AlertDialog(
            onDismissRequest = { showThemeCatalogDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = activeTheme.surface,
            title = {
                Text(
                    text = "Theme Catalog",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = activeTheme.textPrimary
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CompleteUiDesignSwitcherCard(
                        activeTheme = activeTheme,
                        selectedCategory = themeFilterCategory,
                        onSelectCategory = viewModel::setThemeFilterCategory,
                        onSelectTheme = viewModel::selectCompleteTheme
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showThemeCatalogDialog = false }) {
                    Text("Done")
                }
            }
        )
    }

    // Create New Album Dialog
    if (showCreateAlbumDialog) {
        var albumName by remember { mutableStateOf("") }
        var albumDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateAlbumDialog = false },
            title = { Text("Create New Local Album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = albumName,
                        onValueChange = { albumName = it },
                        label = { Text("Album Name (e.g., Summer Roadtrip)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_album_name_input")
                    )
                    OutlinedTextField(
                        value = albumDesc,
                        onValueChange = { albumDesc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = albumName.isNotBlank(),
                    onClick = {
                        viewModel.createNewAlbum(albumName, albumDesc)
                        showCreateAlbumDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_album_button")
                ) {
                    Text("Create Album")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateAlbumDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Batch Move / Copy Album Dialog
    if (showBatchAlbumDialog && selectedIds.isNotEmpty()) {
        MoveOrCopyAlbumDialog(
            currentAlbum = "",
            albums = albums,
            onDismiss = { showBatchAlbumDialog = false },
            onConfirm = { targetAlbum, copy ->
                viewModel.movePhotosToAlbum(selectedIds.toList(), targetAlbum, copy)
                showBatchAlbumDialog = false
            }
        )
    }

    // Rich Search Overlay (People + Quick Filter Chips + Live Matching Grid)
    if (isSearchOverlayOpen) {
        RichSearchOverlay(
            initialQuery = filterState.searchQuery,
            allPhotos = allVisiblePhotos,
            personClusters = personClusters,
            faceTags = photoFaceTags,
            activeTheme = activeTheme,
            onQueryChange = viewModel::updateSearchQuery,
            onOpenPersonDetail = { person ->
                activePersonId = person.id
            },
            onSelectQuickChipAndClose = { chip ->
                viewModel.selectTagFilter(chip)
                isSearchOverlayOpen = false
            },
            onPhotoClick = { photo ->
                viewModel.openLightbox(photo)
            },
            onClose = { isSearchOverlayOpen = false }
        )
    }

    // People Directory Overlay
    if (isPeopleDirectoryOpen) {
        PeopleDirectoryScreen(
            personClusters = personClusters,
            faceTags = photoFaceTags,
            activeTheme = activeTheme,
            onOpenPersonDetail = { person ->
                activePersonId = person.id
            },
            onClose = { isPeopleDirectoryOpen = false }
        )
    }

    // Person Detail Overlay
    val currentPerson = remember(activePersonId, personClusters) {
        activePersonId?.let { id -> personClusters.firstOrNull { it.id == id } }
    }
    if (currentPerson != null) {
        val personPhotos = remember(currentPerson.id, photoFaceTags, allVisiblePhotos) {
            val taggedPhotoIds = photoFaceTags
                .filter { it.personId == currentPerson.id }
                .map { it.photoId }
                .toSet()
            allVisiblePhotos.filter { it.id in taggedPhotoIds }
        }
        PersonDetailScreen(
            person = currentPerson,
            allPersons = personClusters,
            personPhotos = personPhotos,
            activeTheme = activeTheme,
            onBack = { activePersonId = null },
            onRenamePerson = viewModel::renamePerson,
            onMergePerson = viewModel::mergePersons,
            onHidePerson = viewModel::hidePerson,
            onRemovePhotosFromPerson = viewModel::removePhotosFromPerson,
            onSharePhotos = { photosToShare ->
                shareSelectedPhotos(context, photosToShare, viewModel::postMessage)
            },
            onOpenOrSetupGrowthTimeline = {
                if (currentPerson.hasGrowthTimeline) {
                    activeGrowthPersonId = currentPerson.id
                } else {
                    showGrowthSetupForPersonId = currentPerson.id
                }
            },
            onPhotoClick = { photo ->
                viewModel.openLightbox(photo)
            }
        )
    }

    // Child Growth & Milestone Storybook Timeline Overlay
    val growthPerson = remember(activeGrowthPersonId, personClusters) {
        activeGrowthPersonId?.let { id -> personClusters.firstOrNull { it.id == id } }
    }
    if (growthPerson != null) {
        val growthPhotos = remember(growthPerson.id, photoFaceTags, allVisiblePhotos) {
            val taggedIds = photoFaceTags
                .filter { it.personId == growthPerson.id }
                .map { it.photoId }
                .toSet()
            allVisiblePhotos.filter { it.id in taggedIds }
        }
        GrowthTimelineScreen(
            person = growthPerson,
            photos = growthPhotos,
            activeTheme = activeTheme,
            onBack = { activeGrowthPersonId = null },
            onPhotoClick = { photo ->
                viewModel.openLightbox(photo)
            },
            onToggleMilestoneSticker = viewModel::togglePhotoMilestoneSticker
        )
    }

    // 1-Tap Growth Timeline Setup Bottom Sheet
    val setupPerson = remember(showGrowthSetupForPersonId, personClusters) {
        showGrowthSetupForPersonId?.let { id -> personClusters.firstOrNull { it.id == id } }
    }
    if (setupPerson != null) {
        GrowthTimelineSetupBottomSheet(
            person = setupPerson,
            activeTheme = activeTheme,
            onDismiss = { showGrowthSetupForPersonId = null },
            onConfirmSetup = { childName, birthDateMs ->
                viewModel.setupGrowthTimeline(setupPerson.id, childName, birthDateMs)
                showGrowthSetupForPersonId = null
                activeGrowthPersonId = setupPerson.id
            }
        )
    }

    // Tinder-style Quick Clean Swipe Triage Overlay
    if (isQuickCleanOpen) {
        QuickCleanTriageOverlay(
            photos = filteredPhotos,
            activeTheme = activeTheme,
            onFavoritePhoto = { photo ->
                if (!photo.isFavorite) {
                    viewModel.toggleFavorite(photo)
                }
            },
            onTrashPhoto = { photo ->
                viewModel.moveToTrash(listOf(photo.id))
            },
            onRestoreTrashPhoto = { photo ->
                viewModel.restoreFromTrash(listOf(photo.id))
            },
            onClose = { isQuickCleanOpen = false }
        )
    }
}



@Composable
private fun FloatingGalleryBottomDock(
    currentTab: GalleryTab,
    activeTheme: CompleteUiThemeSpec,
    onSelectTab: (GalleryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val frostedContainerColor = activeTheme.dockBackground.copy(
        alpha = if (activeTheme.isLight) 0.94f else 0.92f
    )
    val dockBorderColor = if (activeTheme.isLight) {
        activeTheme.borderStroke.copy(alpha = 0.85f)
    } else {
        activeTheme.borderStroke.copy(alpha = 0.9f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        activeTheme.background.copy(alpha = if (activeTheme.isLight) 0.82f else 0.86f),
                        activeTheme.background.copy(alpha = 0.98f)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("bottom_navigation_bar"),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = frostedContainerColor,
            shadowElevation = if (activeTheme.isLight) 12.dp else 20.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(64.dp)
                .border(1.dp, dockBorderColor, RoundedCornerShape(32.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingDockTabItem(
                    tab = GalleryTab.PICS,
                    selected = currentTab == GalleryTab.PICS,
                    icon = Icons.Default.PhotoLibrary,
                    activeTheme = activeTheme,
                    onClick = { onSelectTab(GalleryTab.PICS) },
                    modifier = Modifier.weight(1f)
                )
                FloatingDockTabItem(
                    tab = GalleryTab.ALBUMS,
                    selected = currentTab == GalleryTab.ALBUMS,
                    icon = Icons.Default.Collections,
                    activeTheme = activeTheme,
                    onClick = { onSelectTab(GalleryTab.ALBUMS) },
                    modifier = Modifier.weight(1f)
                )
                FloatingDockTabItem(
                    tab = GalleryTab.MEMORIES,
                    selected = currentTab == GalleryTab.MEMORIES,
                    icon = Icons.Default.MenuBook,
                    activeTheme = activeTheme,
                    onClick = { onSelectTab(GalleryTab.MEMORIES) },
                    modifier = Modifier.weight(1f)
                )
                FloatingDockTabItem(
                    tab = GalleryTab.STUDIO,
                    selected = currentTab == GalleryTab.STUDIO,
                    icon = Icons.Default.AutoAwesome,
                    activeTheme = activeTheme,
                    onClick = { onSelectTab(GalleryTab.STUDIO) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SelectedPhotosBottomActionDock(
    selectedCount: Int,
    activeTheme: CompleteUiThemeSpec,
    onFavoriteSelected: () -> Unit,
    onAiTagSelected: () -> Unit,
    onCollageSelected: () -> Unit,
    onCompareSelected: () -> Unit,
    onShrinkSelected: () -> Unit,
    onWatermarkSelected: () -> Unit,
    onRotateSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onInspectExifSelected: () -> Unit,
    onMoveAlbumSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onVaultSelected: () -> Unit,
    onTrashSelected: () -> Unit,
    onDeleteSelectedPermanently: () -> Unit = onTrashSelected,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = activeTheme.primaryAccent
    val dockContainer = activeTheme.dockBackground.copy(
        alpha = if (activeTheme.isLight) 0.96f else 0.95f
    )
    val actionInk = activeTheme.textPrimary
    val pillBg = activeTheme.surfaceVariant.copy(
        alpha = if (activeTheme.isLight) 0.88f else 0.92f
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = dockContainer,
        shadowElevation = if (activeTheme.isLight) 14.dp else 20.dp,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .border(
                1.dp,
                activeTheme.borderStroke,
                RoundedCornerShape(26.dp)
            )
            .testTag("selected_photos_bottom_dock")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Selected Count Badge + Vault & Done Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent,
                    modifier = Modifier.animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                ) {
                    AnimatedContent(
                        targetState = selectedCount,
                        transitionSpec = {
                            (slideInVertically { height -> height } + fadeIn()) togetherWith
                                (slideOutVertically { height -> -height } + fadeOut())
                        },
                        label = "selected_count_badge_anim"
                    ) { count ->
                        Text(
                            text = "$count SELECTED",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            ),
                            color = activeTheme.onPrimaryAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onVaultSelected() }
                            .testTag("selected_dock_vault")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Move to Vault",
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Vault",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = actionInk
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onClearSelection() }
                            .testTag("selected_dock_done")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear selection",
                                tint = actionInk,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Done",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = actionInk
                            )
                        }
                    }
                }
            }

            // Primary Contextual Multi-Select Bar: Favorite | Share | Add to Album | Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectedDockActionItem(
                    icon = Icons.Default.Favorite,
                    label = "Favorite",
                    tint = accent,
                    labelColor = actionInk,
                    onClick = onFavoriteSelected,
                    testTag = "selected_dock_favorite",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.Share,
                    label = "Share",
                    tint = actionInk,
                    labelColor = actionInk,
                    onClick = onShareSelected,
                    testTag = "selected_dock_share",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.DriveFileMove,
                    label = "Add to Album",
                    tint = actionInk,
                    labelColor = actionInk,
                    onClick = onMoveAlbumSelected,
                    testTag = "selected_dock_album",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.DeleteForever,
                    label = "Delete",
                    tint = Color(0xFFE11D48),
                    labelColor = actionInk,
                    onClick = onDeleteSelectedPermanently,
                    testTag = "selected_dock_delete_local",
                    modifier = Modifier.weight(1f)
                )
            }

            // Secondary Quick Tools: Collage | Shrink | Rotate | Duplicate | Trash
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectedDockActionItem(
                    icon = Icons.Default.AutoAwesomeMosaic,
                    label = "Collage",
                    tint = accent.copy(alpha = 0.9f),
                    labelColor = activeTheme.textSecondary,
                    onClick = onCollageSelected,
                    testTag = "selected_dock_collage",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.Compress,
                    label = "Shrink",
                    tint = Color(0xFF10B981),
                    labelColor = activeTheme.textSecondary,
                    onClick = onShrinkSelected,
                    testTag = "selected_dock_shrink",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.RotateRight,
                    label = "Rotate",
                    tint = activeTheme.textSecondary,
                    labelColor = activeTheme.textSecondary,
                    onClick = onRotateSelected,
                    testTag = "selected_dock_rotate",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.ContentCopy,
                    label = "Duplicate",
                    tint = activeTheme.textSecondary,
                    labelColor = activeTheme.textSecondary,
                    onClick = onDuplicateSelected,
                    testTag = "selected_dock_duplicate",
                    modifier = Modifier.weight(1f)
                )
                SelectedDockActionItem(
                    icon = Icons.Default.DeleteOutline,
                    label = "Trash",
                    tint = Color(0xFFFB7185),
                    labelColor = activeTheme.textSecondary,
                    onClick = onTrashSelected,
                    testTag = "selected_dock_trash",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SelectedDockActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    labelColor: Color = Color(0xFFE4E4E7),
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 2.dp, vertical = 5.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 10.5.sp
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FloatingDockTabItem(
    tab: GalleryTab,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    activeTheme: CompleteUiThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dock_tab_icon_scale"
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) activeTheme.primaryAccent.copy(alpha = if (activeTheme.isLight) 0.14f else 0.22f) else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dock_tab_pill_color"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) activeTheme.primaryAccent else activeTheme.textSecondary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dock_tab_content_tint"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pillColor,
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("nav_tab_${tab.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = contentTint,
                modifier = Modifier
                    .size(20.dp)
                    .scale(iconScale)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.1.sp
                ),
                color = contentTint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

private fun resolveShareUri(
    context: Context,
    photo: PhotoEntity
): Uri? {
    return when {
        photo.filePath.startsWith("content://") -> Uri.parse(photo.filePath)
        photo.filePath.startsWith("android.resource://") -> null
        else -> {
            val rawPath = if (photo.filePath.startsWith("file://")) {
                Uri.parse(photo.filePath).path ?: photo.filePath
            } else {
                photo.filePath
            }
            val file = File(rawPath)
            if (!file.exists()) return null
            try {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            } catch (_: IllegalArgumentException) {
                val shareCacheFile = File(context.cacheDir, "share_${file.name}")
                file.copyTo(shareCacheFile, overwrite = true)
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    shareCacheFile
                )
            }
        }
    }
}

private fun shareSelectedPhotos(
    context: Context,
    photos: List<PhotoEntity>,
    onMessage: (String) -> Unit
) {
    if (photos.isEmpty()) return
    if (photos.size == 1) {
        shareLocalPhoto(context, photos.first(), onMessage)
        return
    }
    try {
        val uris = ArrayList<Uri>(photos.size)
        for (photo in photos) {
            resolveShareUri(context, photo)?.let { uris.add(it) }
        }
        if (uris.isEmpty()) {
            onMessage("Selected files could not be prepared for sharing")
            return
        }
        val hasVideo = photos.any { it.isVideo }
        val hasImage = photos.any { !it.isVideo }
        val mime = when {
            hasVideo && hasImage -> "*/*"
            hasVideo -> "video/*"
            else -> "image/*"
        }
        val clip = android.content.ClipData.newRawUri(photos.first().title, uris.first()).apply {
            for (i in 1 until uris.size) {
                addItem(android.content.ClipData.Item(uris[i]))
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, "${uris.size} items from Simple Gallery")
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${uris.size} Items").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    } catch (_: Exception) {
        onMessage("Unable to launch share sheet on this device")
    }
}

private fun shareLocalPhoto(
    context: Context,
    photo: PhotoEntity,
    onMessage: (String) -> Unit
) {
    try {
        val uri = when {
            photo.filePath.startsWith("content://") -> android.net.Uri.parse(photo.filePath)
            photo.filePath.startsWith("android.resource://") -> {
                onMessage("Cannot share bundled resource URI directly")
                return
            }
            else -> {
                val rawPath = if (photo.filePath.startsWith("file://")) {
                    android.net.Uri.parse(photo.filePath).path ?: photo.filePath
                } else {
                    photo.filePath
                }
                val file = File(rawPath)
                if (!file.exists()) {
                    onMessage("File not found on local storage")
                    return
                }
                try {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                } catch (_: IllegalArgumentException) {
                    val shareCacheFile = File(context.cacheDir, "share_${file.name}")
                    file.copyTo(shareCacheFile, overwrite = true)
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        shareCacheFile
                    )
                }
            }
        }
        val resolvedMimeType = photo.mimeType
            .takeIf { it.contains("/") && it.isNotBlank() }
            ?: if (photo.isVideo) "video/mp4" else "image/jpeg"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = resolvedMimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, photo.title)
            putExtra(Intent.EXTRA_TEXT, "${photo.title} (${photo.exifSummary})")
            clipData = android.content.ClipData.newRawUri(photo.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Photo").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    } catch (_: Exception) {
        onMessage("Unable to launch share sheet on this device")
    }
}

private fun shareStrippedFile(
    context: Context,
    file: File,
    title: String,
    onMessage: (String) -> Unit
) {
    try {
        if (!file.exists()) {
            onMessage("Cleaned share file not found")
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title (Privacy Share • EXIF & Location Removed)")
            clipData = android.content.ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Privacy-Cleaned Photo").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    } catch (_: Exception) {
        onMessage("Unable to launch share sheet on this device")
    }
}
