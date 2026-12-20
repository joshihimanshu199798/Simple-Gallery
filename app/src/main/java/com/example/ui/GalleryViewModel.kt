package com.example.ui

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AlbumSortOption
import com.example.data.AlbumSummary
import com.example.data.CreativeProjectEntity
import com.example.data.CreativeProjectStatuses
import com.example.data.CreativeProjectTypes
import com.example.data.CropAspectRatio
import com.example.data.GalleryDatabase
import com.example.data.GalleryRepository
import com.example.data.GridDensity
import com.example.data.MemoryCollection
import com.example.data.MemoryCollectionEngine
import com.example.data.MemoryEntryEntity
import com.example.data.MilestoneReminderEntity
import com.example.data.PersonClusterEntity
import com.example.data.PhotoEntity
import com.example.data.PhotoFaceTagEntity
import com.example.data.PhotoFilterPreset
import com.example.data.PhotoImageProcessor
import com.example.data.SmartSearchEngine
import com.example.data.SortOption
import com.example.data.ThumbnailMemoryCache
import com.example.data.VaultSecurityManager
import com.example.service.AiOrganizerStatusBus
import com.example.service.AiOrganizerUiState
import com.example.service.AiPhotoAnalysisResult
import com.example.service.AiPhotoOrganizerService
import com.example.ui.theme.AccentPaletteCatalog
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.CompleteUiThemeSpec
import com.example.ui.theme.GalleryLayoutStyle
import com.example.ui.theme.ThemeMode
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.ui.studio.BatchProgressState
import com.example.ui.studio.StudioSubScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GalleryTab(val label: String) {
    PICS("Photos"),
    ALBUMS("Albums"),
    MEMORIES("Memories"),
    STUDIO("Studio")
}

data class GalleryFilterState(
    val searchQuery: String = "",
    val selectedTag: String = "All",
    val selectedAlbumName: String? = null,
    val sortOption: SortOption = SortOption.DATE_DESC,
    val gridDensity: GridDensity = GridDensity.THREE,
    val isSquareGrid: Boolean = true,
    val hideScreenshotsFromMainFeed: Boolean = false,
    val groupByRelativeDate: Boolean = true
)

class GalleryViewModel(
    private val repository: GalleryRepository,
    context: Context
) : ViewModel() {

    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("simple_gallery_prefs", Context.MODE_PRIVATE)

    val aiOrganizerUiState: StateFlow<AiOrganizerUiState> = AiOrganizerStatusBus.uiState
    val aiRecentResults: StateFlow<List<AiPhotoAnalysisResult>> = AiOrganizerStatusBus.recentResults

    private val _aiMoveIntoCategoryAlbums = MutableStateFlow(
        prefs.getBoolean("ai_move_into_albums", true)
    )
    val aiMoveIntoCategoryAlbums: StateFlow<Boolean> = _aiMoveIntoCategoryAlbums.asStateFlow()

    private val _aiAutoTagOnImport = MutableStateFlow(
        prefs.getBoolean("ai_auto_tag_on_import", true)
    )
    val aiAutoTagOnImport: StateFlow<Boolean> = _aiAutoTagOnImport.asStateFlow()

    private val _faceClusteringEnabled = MutableStateFlow(
        prefs.getBoolean("face_clustering_enabled", true)
    )
    val faceClusteringEnabled: StateFlow<Boolean> = _faceClusteringEnabled.asStateFlow()

    private val _useRoundedThumbnails = MutableStateFlow(
        prefs.getBoolean("use_rounded_thumbnails", true)
    )
    val useRoundedThumbnails: StateFlow<Boolean> = _useRoundedThumbnails.asStateFlow()

    private val _themeMode = MutableStateFlow(
        prefs.getString("theme_mode_v5", ThemeMode.DARK.name)
            ?.let { saved -> ThemeMode.entries.firstOrNull { it.name == saved } }
            ?: ThemeMode.DARK
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _systemInDarkTheme = MutableStateFlow(true)

    private val _selectedAccentId = MutableStateFlow(
        prefs.getString("selected_accent_id_v5", null)
    )
    val selectedAccentId: StateFlow<String?> = _selectedAccentId.asStateFlow()

    private val _currentTab = MutableStateFlow(GalleryTab.PICS)
    val currentTab: StateFlow<GalleryTab> = _currentTab.asStateFlow()

    private val _baseTheme = MutableStateFlow(
        AppThemeCatalog.findById(
            prefs.getString("active_theme_id_v5", AppThemeCatalog.defaultDarkTheme.id)
                ?: AppThemeCatalog.defaultDarkTheme.id
        )
    )

    private val _layoutStyleOverride = MutableStateFlow(
        prefs.getString("preferred_layout_style_override", null)?.let { savedName ->
            GalleryLayoutStyle.entries.firstOrNull { it.name == savedName }
        }
    )
    val layoutStyleOverride: StateFlow<GalleryLayoutStyle?> = _layoutStyleOverride.asStateFlow()

    val activeTheme: StateFlow<CompleteUiThemeSpec> = combine(
        _baseTheme,
        _layoutStyleOverride,
        _themeMode,
        _systemInDarkTheme,
        _selectedAccentId
    ) { base, layoutOverride, mode, systemDark, accentId ->
        val resolvedBase = when (mode) {
            ThemeMode.DARK -> if (base.isLight) AppThemeCatalog.defaultDarkTheme else base
            ThemeMode.LIGHT -> if (!base.isLight) AppThemeCatalog.defaultLightTheme else base
            ThemeMode.SYSTEM -> if (systemDark) {
                if (base.isLight) AppThemeCatalog.defaultDarkTheme else base
            } else {
                if (!base.isLight) AppThemeCatalog.defaultLightTheme else base
            }
        }
        val swatch = AccentPaletteCatalog.findById(accentId)
        val accentApplied = if (swatch != null) {
            resolvedBase.copy(
                primaryAccent = if (resolvedBase.isLight) swatch.lightAccent else swatch.darkAccent
            )
        } else {
            resolvedBase
        }
        if (layoutOverride != null) {
            accentApplied.copy(layoutStyle = layoutOverride)
        } else {
            accentApplied
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        _baseTheme.value
    )

    // 0 = All (11), 1 = Light (5), 2 = Dark (6)
    private val _themeFilterCategory = MutableStateFlow(0)
    val themeFilterCategory: StateFlow<Int> = _themeFilterCategory.asStateFlow()

    private val _isThemeSwitcherExpanded = MutableStateFlow(false)
    val isThemeSwitcherExpanded: StateFlow<Boolean> = _isThemeSwitcherExpanded.asStateFlow()

    private val _isSearchExpanded = MutableStateFlow(false)
    val isSearchExpanded: StateFlow<Boolean> = _isSearchExpanded.asStateFlow()

    private val _isCompareModalOpen = MutableStateFlow(false)
    val isCompareModalOpen: StateFlow<Boolean> = _isCompareModalOpen.asStateFlow()

    private val _isCollageModalOpen = MutableStateFlow(false)
    val isCollageModalOpen: StateFlow<Boolean> = _isCollageModalOpen.asStateFlow()

    private val _isWatermarkModalOpen = MutableStateFlow(false)
    val isWatermarkModalOpen: StateFlow<Boolean> = _isWatermarkModalOpen.asStateFlow()

    private val _isCombiningScreenshots = MutableStateFlow(false)
    val isCombiningScreenshots: StateFlow<Boolean> = _isCombiningScreenshots.asStateFlow()

    private val _preselectedStudioPhotoId = MutableStateFlow<Long?>(null)
    val preselectedStudioPhotoId: StateFlow<Long?> = _preselectedStudioPhotoId.asStateFlow()

    private val _filterState = MutableStateFlow(
        GalleryFilterState(
            sortOption = prefs.getString("preferred_photo_sort", SortOption.DATE_DESC.name)
                ?.let { savedSort -> SortOption.entries.firstOrNull { it.name == savedSort } }
                ?: SortOption.DATE_DESC,
            gridDensity = when (prefs.getInt("preferred_grid_columns", 3)) {
                1 -> GridDensity.LIST
                2 -> GridDensity.TWO
                4 -> GridDensity.FOUR
                5 -> GridDensity.FIVE
                else -> GridDensity.THREE
            },
            isSquareGrid = prefs.getBoolean("preferred_square_grid", true),
            hideScreenshotsFromMainFeed = prefs.getBoolean("hide_screenshots_main_feed", false),
            groupByRelativeDate = prefs.getBoolean("preferred_group_by_date", true)
        )
    )
    val filterState: StateFlow<GalleryFilterState> = _filterState.asStateFlow()

    private val _selectedPhotoIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedPhotoIds: StateFlow<Set<Long>> = _selectedPhotoIds.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _activeLightboxPhotoId = MutableStateFlow<Long?>(null)
    val activeLightboxPhotoId: StateFlow<Long?> = _activeLightboxPhotoId.asStateFlow()

    private val _inspectedExifPhotoId = MutableStateFlow<Long?>(null)
    val inspectedExifPhotoId: StateFlow<Long?> = _inspectedExifPhotoId.asStateFlow()

    private val _editingPhoto = MutableStateFlow<PhotoEntity?>(null)
    val editingPhoto: StateFlow<PhotoEntity?> = _editingPhoto.asStateFlow()

    private val _editorInitialTab = MutableStateFlow(0)
    val editorInitialTab: StateFlow<Int> = _editorInitialTab.asStateFlow()

    private val _photoForMemoryComposer = MutableStateFlow<PhotoEntity?>(null)
    val photoForMemoryComposer: StateFlow<PhotoEntity?> = _photoForMemoryComposer.asStateFlow()

    private val _isSlideshowPlaying = MutableStateFlow(false)
    val isSlideshowPlaying: StateFlow<Boolean> = _isSlideshowPlaying.asStateFlow()

    private val _slideshowIntervalSec = MutableStateFlow(3)
    val slideshowIntervalSec: StateFlow<Int> = _slideshowIntervalSec.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _hasCustomVaultPin = MutableStateFlow(
        VaultSecurityManager.hasCustomPin(appContext)
    )
    val hasCustomVaultPin: StateFlow<Boolean> = _hasCustomVaultPin.asStateFlow()

    private val _vaultBiometricEnabled = MutableStateFlow(
        prefs.getBoolean("vault_biometric_enabled", true)
    )
    val vaultBiometricEnabled: StateFlow<Boolean> = _vaultBiometricEnabled.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _activeHistogram = MutableStateFlow<List<Float>>(emptyList())
    val activeHistogram: StateFlow<List<Float>> = _activeHistogram.asStateFlow()

    val faceIndexingUiState: StateFlow<com.example.face.FaceIndexingUiState> = repository.faceIndexingUiState

    val personClusters: StateFlow<List<PersonClusterEntity>> = repository.visiblePersonsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val photoFaceTags: StateFlow<List<PhotoFaceTagEntity>> = repository.faceTagsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deviceImagePaths: StateFlow<List<String>> = repository.deviceImagePathsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allVisiblePhotos: StateFlow<List<PhotoEntity>> = repository.visiblePhotosFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoritePhotos: StateFlow<List<PhotoEntity>> = repository.favoritePhotosFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val vaultPhotos: StateFlow<List<PhotoEntity>> = repository.vaultPhotosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedPhotos: StateFlow<List<PhotoEntity>> = repository.trashedPhotosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _albumSortOption = MutableStateFlow(
        prefs.getString("preferred_album_sort", AlbumSortOption.DATE_DESC.name)
            ?.let { saved -> AlbumSortOption.entries.firstOrNull { it.name == saved } }
            ?: AlbumSortOption.DATE_DESC
    )
    val albumSortOption: StateFlow<AlbumSortOption> = _albumSortOption.asStateFlow()

    val albums: StateFlow<List<AlbumSummary>> = combine(
        repository.albumsSummaryFlow,
        _albumSortOption
    ) { albumList, sort ->
        when (sort) {
            AlbumSortOption.DATE_DESC -> albumList.sortedByDescending { it.latestTimestamp }
            AlbumSortOption.DATE_ASC -> albumList.sortedBy { it.latestTimestamp }
            AlbumSortOption.NAME_ASC -> albumList.sortedBy { it.name.lowercase() }
            AlbumSortOption.NAME_DESC -> albumList.sortedByDescending { it.name.lowercase() }
            AlbumSortOption.SIZE_DESC -> albumList.sortedByDescending { it.totalBytes }
            AlbumSortOption.SIZE_ASC -> albumList.sortedBy { it.totalBytes }
            AlbumSortOption.COUNT_DESC -> albumList.sortedByDescending { it.photoCount }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateAlbumSortOption(option: AlbumSortOption) {
        _albumSortOption.value = option
        prefs.edit().putString("preferred_album_sort", option.name).commit()
    }

    val smartAlbums: StateFlow<List<AlbumSummary>> = repository.smartAlbumsSummaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val photoIntelligenceById: StateFlow<Map<Long, com.example.data.PhotoIntelligenceEntity>> =
        repository.photoIntelligenceFlow
            .combine(MutableStateFlow(Unit)) { list, _ ->
                list.associateBy { it.photoId }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val memoryCollections: StateFlow<List<MemoryCollection>> = combine(
        allVisiblePhotos,
        photoIntelligenceById
    ) { photos, intelMap ->
        MemoryCollectionEngine.buildCollections(
            photos = photos,
            intelligenceByPhotoId = intelMap
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntryEntity>> = repository.memoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val milestones: StateFlow<List<MilestoneReminderEntity>> = repository.milestonesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val creativeProjects: StateFlow<List<CreativeProjectEntity>> = repository.creativeProjectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _studioSubScreenName = MutableStateFlow(StudioSubScreen.CREATIVE_LAB_HOME.name)
    val studioSubScreenName: StateFlow<String> = _studioSubScreenName.asStateFlow()

    private val _pendingEditorRecipeJson = MutableStateFlow<String?>(null)
    val pendingEditorRecipeJson: StateFlow<String?> = _pendingEditorRecipeJson.asStateFlow()

    private val _batchProgress = MutableStateFlow(BatchProgressState())
    val batchProgress: StateFlow<BatchProgressState> = _batchProgress.asStateFlow()
    private var batchJob: Job? = null

    fun setStudioSubScreenName(name: String) {
        _studioSubScreenName.value = name
    }

    fun cancelBatchProcessing() {
        batchJob?.cancel()
        batchJob = null
    }

    fun clearBatchProgress() {
        if (!_batchProgress.value.isRunning) {
            _batchProgress.value = BatchProgressState()
        }
    }

    val availableTags: StateFlow<List<String>> = allVisiblePhotos
        .combine(MutableStateFlow(Unit)) { photos, _ ->
            val seen = HashSet<String>(64)
            for (photo in photos) {
                for (tag in photo.tagList) {
                    if (tag != "Edited" && tag != "Favorites") {
                        seen.add(tag)
                    }
                }
            }
            val sorted = seen.sorted()
            ArrayList<String>(sorted.size + 3).apply {
                add("All")
                add("Favorites")
                add("Edited")
                addAll(sorted)
            }
        }.flowOn(Dispatchers.Default).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            listOf("All", "Favorites", "Edited")
        )

    val filteredPhotos: StateFlow<List<PhotoEntity>> = combine(
        allVisiblePhotos,
        _filterState,
        photoIntelligenceById
    ) { photos, filter, intelMap ->
        val query = filter.searchQuery.trim().lowercase()
        val hasAlbumFilter = filter.selectedAlbumName != null
        val hasTagFilter = filter.selectedTag != "All" && filter.selectedTag.isNotBlank()
        val hasSearch = query.isNotEmpty()
        val shouldHideScreenshots = filter.hideScreenshotsFromMainFeed &&
            !hasAlbumFilter &&
            !filter.selectedTag.equals("Screenshots", ignoreCase = true) &&
            !filter.selectedTag.equals("Screenshot", ignoreCase = true)

        val parsedSearch = if (hasSearch) SmartSearchEngine.parse(query) else null

        val filtered = if (!hasAlbumFilter && !hasTagFilter && !hasSearch && !shouldHideScreenshots) {
            photos
        } else {
            photos.filter { photo ->
                if (shouldHideScreenshots && photo.isScreenshot()) {
                    return@filter false
                }

                val matchesAlbum = !hasAlbumFilter || when (filter.selectedAlbumName) {
                    "Favorites" -> photo.isFavorite
                    "Recently Added" -> photo.dateTaken >= System.currentTimeMillis() - 7L * 86_400_000L
                    "Videos" -> photo.isVideo || photo.mimeType.startsWith("video/", ignoreCase = true)
                    "Large Files" -> photo.sizeBytes >= 5L * 1024L * 1024L
                    "Edited Photos" -> photo.matchesCategory("Edited")
                    "WhatsApp Images" -> !photo.isVideo && (photo.albumName.contains("WhatsApp", ignoreCase = true) || photo.filePath.contains("WhatsApp", ignoreCase = true))
                    "WhatsApp Videos" -> photo.isVideo && (photo.albumName.contains("WhatsApp", ignoreCase = true) || photo.filePath.contains("WhatsApp", ignoreCase = true))
                    "Instagram" -> photo.albumName.contains("Instagram", ignoreCase = true) || photo.filePath.contains("Instagram", ignoreCase = true)
                    "Downloads" -> photo.albumName.contains("Download", ignoreCase = true) || photo.filePath.contains("/Download", ignoreCase = true)
                    "Camera" -> photo.matchesCategory("Camera")
                    "Screenshots" -> photo.isScreenshot()
                    else -> photo.albumName.equals(filter.selectedAlbumName, ignoreCase = true)
                }

                val matchesTag = !hasTagFilter || photo.matchesCategory(filter.selectedTag)

                val matchesSearch = parsedSearch == null || SmartSearchEngine.matches(
                    photo = photo,
                    parsed = parsedSearch,
                    intelligence = intelMap[photo.id]
                )

                matchesAlbum && matchesTag && matchesSearch
            }
        }

        when (filter.sortOption) {
            SortOption.DATE_DESC -> filtered
            SortOption.DATE_ASC -> filtered.sortedBy { it.dateTaken }
            SortOption.NAME_ASC -> filtered.sortedBy { it.title.lowercase() }
            SortOption.NAME_DESC -> filtered.sortedByDescending { it.title.lowercase() }
            SortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
            SortOption.SIZE_ASC -> filtered.sortedBy { it.sizeBytes }
            SortOption.RESOLUTION_DESC -> filtered.sortedByDescending { it.width.toLong() * it.height.toLong() }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Off-main-thread relative date grouping ("Today", "Yesterday", "This Week", etc.)
     * so TimelineScreen never runs O(N) grouping on the UI thread during composition.
     */
    val dateGroupedPhotos: StateFlow<Map<String, List<PhotoEntity>>> = combine(
        filteredPhotos,
        _filterState
    ) { photos, filter ->
        if (!filter.groupByRelativeDate || photos.isEmpty()) {
            emptyMap()
        } else {
            val nowMs = System.currentTimeMillis()
            val groups = LinkedHashMap<String, MutableList<PhotoEntity>>()
            for (photo in photos) {
                val key = photo.relativeDateGroup(nowMs)
                groups.getOrPut(key) { ArrayList() }.add(photo)
            }
            groups
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private var mediaStoreDebounceJob: Job? = null
    private val mediaStoreObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            mediaStoreDebounceJob?.cancel()
            mediaStoreDebounceJob = viewModelScope.launch {
                delay(650L)
                syncDeviceGalleryAutomatically(silent = true)
            }
        }
    }

    init {
        VaultSecurityManager.initializeAndMigrateIfNeeded(appContext)
        _hasCustomVaultPin.value = VaultSecurityManager.hasCustomPin(appContext)
        try {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaStoreObserver
            )
            appContext.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaStoreObserver
            )
        } catch (_: Exception) {
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.ensureSeeded()
                repository.syncDeviceMediaStorePhotos()
                repository.runBackgroundPhotoIntelligence()
                repository.runAutomaticFaceIndexing()
            } catch (_: Throwable) {
            }
        }
        // Automatically upgrade fallback descriptors when a verified SFace ONNX model finishes downloading on Wi-Fi
        viewModelScope.launch(Dispatchers.IO) {
            var hadFaceModel = false
            com.example.ai.FreeModelManager.modelStates.collect { states ->
                val sfaceReady = (states[com.example.face.FaceEmbeddingEngine.MODEL_SFACE_FP32] is com.example.ai.ModelInstallState.Ready) ||
                    (states[com.example.face.FaceEmbeddingEngine.MODEL_SFACE_INT8] is com.example.ai.ModelInstallState.Ready)
                if (sfaceReady && !hadFaceModel) {
                    hadFaceModel = true
                    repository.runAutomaticFaceIndexing()
                }
            }
        }
    }

    private var faceIndexJob: Job? = null
    private var intelligenceIndexJob: Job? = null

    fun triggerBackgroundPhotoIntelligence() {
        if (intelligenceIndexJob?.isActive == true) return
        intelligenceIndexJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.runBackgroundPhotoIntelligence()
            } catch (_: Throwable) {
            }
        }
    }

    fun triggerBackgroundFaceIndexing() {
        if (faceIndexJob?.isActive == true) return
        faceIndexJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.runAutomaticFaceIndexing()
            } catch (_: Throwable) {
            }
        }
    }

    private val _isSyncingDeviceGallery = MutableStateFlow(false)
    val isSyncingDeviceGallery: StateFlow<Boolean> = _isSyncingDeviceGallery.asStateFlow()
    private var lastSyncTimestamp = 0L

    override fun onCleared() {
        super.onCleared()
        try {
            appContext.contentResolver.unregisterContentObserver(mediaStoreObserver)
        } catch (_: Exception) {
        }
    }

    fun syncDeviceGalleryAutomatically(silent: Boolean = true) {
        val now = System.currentTimeMillis()
        if (silent && allVisiblePhotos.value.isNotEmpty() && (now - lastSyncTimestamp < 2500L)) {
            // Debounce rapid repeated silent scans only when photos are already loaded
            return
        }
        lastSyncTimestamp = now

        viewModelScope.launch {
            if (!silent) {
                _isSyncingDeviceGallery.value = true
                _filterState.update {
                    it.copy(
                        selectedTag = "All",
                        selectedAlbumName = null,
                        searchQuery = ""
                    )
                }
            }
            try {
                val startMs = System.currentTimeMillis()
                val added = repository.syncDeviceMediaStorePhotos(forceRescan = !silent)
                if (!silent) {
                    val elapsedMs = System.currentTimeMillis() - startMs
                    if (elapsedMs < 450L) {
                        delay(450L - elapsedMs)
                    }
                    if (added > 0) {
                        postMessage("Synced $added personal photo${if (added > 1) "s" else ""} from device storage")
                    } else {
                        val currentTotal = allVisiblePhotos.value.size
                        if (currentTotal > 0) {
                            postMessage("Gallery is up to date ($currentTotal photos loaded)")
                        } else {
                            postMessage("No photos found in MediaStore — allow full photo access or select photos from device")
                        }
                    }
                }
                if (added > 0) {
                    triggerBackgroundPhotoIntelligence()
                    triggerBackgroundFaceIndexing()
                }
            } finally {
                if (!silent) {
                    _isSyncingDeviceGallery.value = false
                }
            }
        }
    }

    fun selectTab(tab: GalleryTab) {
        _currentTab.value = tab
        clearSelection()
    }

    fun setSystemInDarkTheme(isDark: Boolean) {
        if (_systemInDarkTheme.value != isDark) {
            _systemInDarkTheme.value = isDark
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode_v5", mode.name).apply()
        postMessage("Theme mode: ${mode.label}")
    }

    fun setAccentSwatch(swatchId: String?) {
        _selectedAccentId.value = swatchId
        prefs.edit().apply {
            if (swatchId == null) remove("selected_accent_id_v5")
            else putString("selected_accent_id_v5", swatchId)
        }.apply()
        val label = AccentPaletteCatalog.findById(swatchId)?.label ?: "Theme Default"
        postMessage("Accent color: $label")
    }

    fun toggleRoundedThumbnails() {
        val next = !_useRoundedThumbnails.value
        _useRoundedThumbnails.value = next
        prefs.edit().putBoolean("use_rounded_thumbnails", next).apply()
        postMessage(if (next) "Rounded thumbnails enabled" else "Square thumbnails enabled")
    }

    fun toggleFaceClustering() {
        val next = !_faceClusteringEnabled.value
        _faceClusteringEnabled.value = next
        prefs.edit().putBoolean("face_clustering_enabled", next).apply()
        if (next) {
            triggerBackgroundFaceIndexing()
        }
        postMessage(
            if (next) "Automatic People grouping enabled"
            else "Automatic People grouping paused"
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearThumbnailCache() {
        viewModelScope.launch(Dispatchers.IO) {
            ThumbnailMemoryCache.clear()
            runCatching {
                val loader = appContext.imageLoader
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            postMessage("Cleared thumbnail memory and disk cache")
        }
    }

    fun selectCompleteTheme(theme: CompleteUiThemeSpec) {
        _baseTheme.value = theme
        _layoutStyleOverride.value = null
        val newMode = if (theme.isLight) ThemeMode.LIGHT else ThemeMode.DARK
        _themeMode.value = newMode
        _selectedAccentId.value = null
        prefs.edit()
            .putString("active_theme_id_v5", theme.id)
            .putString("theme_mode_v5", newMode.name)
            .remove("selected_accent_id_v5")
            .remove("preferred_layout_style_override")
            .commit()
        postMessage("Applied UI Theme: ${theme.name}")
    }

    fun toggleLightDarkThemeQuick() {
        val next = if (activeTheme.value.isLight) ThemeMode.DARK else ThemeMode.LIGHT
        setThemeMode(next)
    }

    fun cycleLayoutStyleOverride() {
        val styles = GalleryLayoutStyle.entries
        val currentStyle = activeTheme.value.layoutStyle
        val nextIdx = (styles.indexOf(currentStyle) + 1) % styles.size
        val nextStyle = styles[nextIdx]
        _layoutStyleOverride.value = nextStyle
        prefs.edit().putString("preferred_layout_style_override", nextStyle.name).commit()
        postMessage("Switched Gallery Layout: ${nextStyle.displayName}")
    }

    fun setLayoutStyleOverride(style: GalleryLayoutStyle) {
        _layoutStyleOverride.value = style
        prefs.edit().putString("preferred_layout_style_override", style.name).commit()
        postMessage("Layout Style: ${style.displayName}")
    }

    fun setGridDensity(density: GridDensity) {
        _filterState.update { it.copy(gridDensity = density) }
        prefs.edit().putInt("preferred_grid_columns", density.columns).commit()
        postMessage("Photo Grid: ${density.label}")
    }

    fun toggleHideScreenshotsFromMainFeed() {
        val next = !_filterState.value.hideScreenshotsFromMainFeed
        _filterState.update { it.copy(hideScreenshotsFromMainFeed = next) }
        prefs.edit().putBoolean("hide_screenshots_main_feed", next).commit()
        postMessage(
            if (next) "Screenshots hidden from Main Photos feed"
            else "Showing Screenshots in Main Photos feed"
        )
    }

    fun toggleGroupByRelativeDate() {
        val next = !_filterState.value.groupByRelativeDate
        _filterState.update { it.copy(groupByRelativeDate = next) }
        prefs.edit().putBoolean("preferred_group_by_date", next).commit()
        postMessage(if (next) "Date Grouping: ON" else "Date Grouping: OFF")
    }

    fun setSquareGridMode(isSquare: Boolean) {
        _filterState.update { it.copy(isSquareGrid = isSquare) }
        prefs.edit().putBoolean("preferred_square_grid", isSquare).commit()
        postMessage(if (isSquare) "Grid Ratio: 1:1 Square" else "Grid Ratio: Adaptive")
    }

    /**
     * Pinch-out (zoomIn = true) -> fewer columns / larger cards (5 -> 4 -> 3 -> 2 -> 1)
     * Pinch-in (zoomIn = false) -> more columns / compact grid (1 -> 2 -> 3 -> 4 -> 5)
     */
    fun pinchAdjustGridStyle(zoomIn: Boolean) {
        val orderedDensities = listOf(
            GridDensity.LIST,   // 1 col
            GridDensity.TWO,    // 2 cols
            GridDensity.THREE,  // 3 cols
            GridDensity.FOUR,   // 4 cols
            GridDensity.FIVE    // 5 cols
        )
        val currentDensity = _filterState.value.gridDensity
        val currentIdx = orderedDensities.indexOf(currentDensity).coerceAtLeast(1)
        if (zoomIn) {
            // Pinching outward (magnifying cards -> fewer columns)
            if (currentIdx > 0) {
                val nextDensity = orderedDensities[currentIdx - 1]
                _filterState.update { it.copy(gridDensity = nextDensity) }
                prefs.edit().putInt("preferred_grid_columns", nextDensity.columns).commit()
                postMessage("Photo Grid: ${nextDensity.label}")
            }
        } else {
            // Pinching inward (shrinking cards -> more columns)
            if (currentIdx < orderedDensities.lastIndex) {
                val nextDensity = orderedDensities[currentIdx + 1]
                _filterState.update { it.copy(gridDensity = nextDensity) }
                prefs.edit().putInt("preferred_grid_columns", nextDensity.columns).commit()
                postMessage("Photo Grid: ${nextDensity.label}")
            }
        }
    }

    fun setThemeFilterCategory(categoryIndex: Int) {
        _themeFilterCategory.value = categoryIndex.coerceIn(0, 2)
    }

    fun toggleThemeSwitcherExpanded() {
        _isThemeSwitcherExpanded.update { !it }
    }

    fun toggleSearchExpanded() {
        _isSearchExpanded.update { !it }
    }

    fun openCompareModal() {
        _isCompareModalOpen.value = true
    }

    fun closeCompareModal() {
        _isCompareModalOpen.value = false
    }

    fun openCollageModal() {
        _isCollageModalOpen.value = true
    }

    fun closeCollageModal() {
        _isCollageModalOpen.value = false
    }

    fun openWatermarkModal() {
        _isWatermarkModalOpen.value = true
    }

    fun closeWatermarkModal() {
        _isWatermarkModalOpen.value = false
    }

    fun createBentoCollage(
        photoPaths: List<String>,
        collageTitle: String,
        layoutMode: Int,
        backgroundColorHex: String
    ) {
        if (photoPaths.size < 2) {
            postMessage("Select at least 2 photos to create a Bento Collage")
            return
        }
        viewModelScope.launch {
            val saved = repository.createBentoCollage(
                photoPaths = photoPaths,
                collageTitle = collageTitle,
                layoutMode = layoutMode,
                backgroundColorHex = backgroundColorHex
            )
            _isCollageModalOpen.value = false
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage("Created '${saved.title}' in 'Collage Studio' album!")
            } else {
                postMessage("Unable to generate Bento Collage")
            }
        }
    }

    fun createWatermarkedPhoto(
        photo: PhotoEntity,
        watermarkText: String,
        includeDateAndExif: Boolean
    ) {
        viewModelScope.launch {
            val saved = repository.createWatermarkedPhoto(
                original = photo,
                watermarkText = watermarkText,
                includeDateAndExif = includeDateAndExif
            )
            _isWatermarkModalOpen.value = false
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage("Saved stamped print '${saved.title}' to 'Edited Studio'!")
            } else {
                postMessage("Unable to stamp watermark onto photo")
            }
        }
    }

    fun shrinkAndOptimizePhoto(
        photo: PhotoEntity,
        scaleFactor: Float,
        jpegQuality: Int,
        replaceOriginal: Boolean
    ) {
        viewModelScope.launch {
            val saved = repository.shrinkPhoto(
                original = photo,
                scaleFactor = scaleFactor,
                jpegQuality = jpegQuality,
                replaceOriginal = replaceOriginal
            )
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage("Shrunk '${saved.title}' → ${saved.formattedSize} (${saved.resolutionText})")
            } else {
                postMessage("Unable to optimize photo size")
            }
        }
    }

    fun applyAdvancedStudioEdits(
        original: PhotoEntity,
        cropRatio: CropAspectRatio,
        customCropRect: android.graphics.RectF?,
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
    ) {
        viewModelScope.launch {
            val saved = repository.applyAdvancedStudioEdits(
                original = original,
                cropRatio = cropRatio,
                customCropRect = customCropRect,
                rotationDegrees = rotationDegrees,
                flipH = flipH,
                flipV = flipV,
                exposure = exposure,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                highlights = highlights,
                shadows = shadows,
                temperature = temperature,
                tint = tint,
                vignette = vignette,
                grain = grain,
                filterMatrix = filterMatrix,
                filterIntensity = filterIntensity,
                skinSmoothing = skinSmoothing,
                saveAsCopy = saveAsCopy
            )
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage("Exported master print '${saved.title}' (${saved.formattedSize})")
            } else {
                postMessage("Unable to export edited photo")
            }
        }
    }

    fun compressPhotosBatch(
        targets: List<PhotoEntity>,
        format: String,
        quality: Int,
        scalePercent: Int,
        preserveExif: Boolean
    ) {
        if (targets.isEmpty()) return
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            _batchProgress.value = BatchProgressState(
                isRunning = true,
                modeLabel = "Compress ($format $quality%)",
                total = targets.size,
                outputAlbum = "Compressed"
            )
            try {
                val results = repository.compressPhotoBatch(
                    targets = targets,
                    format = format,
                    quality = quality,
                    scalePercent = scalePercent,
                    preserveExif = preserveExif,
                    onProgress = { completed, succeeded, failed ->
                        _batchProgress.value = _batchProgress.value.copy(
                            completed = completed,
                            succeeded = succeeded,
                            failed = failed
                        )
                    }
                )
                val failedCount = (targets.size - results.size).coerceAtLeast(0)
                val totalSavedBytes = (targets.sumOf { it.sizeBytes } - results.sumOf { it.sizeBytes })
                    .coerceAtLeast(0L)
                val summary = if (results.isNotEmpty()) {
                    "Compressed ${results.size} photo(s) into 'Compressed' album (saved ${com.example.data.formatBytes(totalSavedBytes)})."
                } else {
                    "No photos could be compressed."
                }
                _batchProgress.value = BatchProgressState(
                    isRunning = false,
                    isFinished = true,
                    wasCancelled = false,
                    modeLabel = "Compress ($format $quality%)",
                    total = targets.size,
                    completed = targets.size,
                    succeeded = results.size,
                    failed = failedCount,
                    outputAlbum = "Compressed",
                    summaryMessage = summary
                )
                postMessage(summary)
            } catch (_: CancellationException) {
                val current = _batchProgress.value
                val summary = "Cancelled batch compression (${current.succeeded}/${targets.size} completed)."
                _batchProgress.value = current.copy(
                    isRunning = false,
                    isFinished = true,
                    wasCancelled = true,
                    summaryMessage = summary
                )
                postMessage(summary)
            }
        }
    }

    fun exportAiCutout(photo: PhotoEntity) {
        viewModelScope.launch {
            val saved = repository.exportAiCutout(photo)
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Created transparent PNG cutout '${saved.title}'")
            } else {
                postMessage("Unable to generate subject cutout")
            }
        }
    }

    fun exportAiInpaint(photo: PhotoEntity, maskRects: List<RectF> = listOf(RectF(0.35f, 0.35f, 0.65f, 0.65f))) {
        viewModelScope.launch {
            val saved = repository.exportAiInpaint(photo, maskRects)
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Removed object! Saved clean photo to 'AI Object Removal' album")
            } else {
                postMessage("Unable to remove object")
            }
        }
    }

    fun exportAiBgReplace(photo: PhotoEntity, bgStyle: String = "Studio Gradient") {
        viewModelScope.launch {
            val saved = repository.exportAiBgReplace(photo, bgStyle)
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Replaced background! Saved to 'AI Backgrounds' album")
            } else {
                postMessage("Unable to replace background")
            }
        }
    }

    fun exportAiRestoration(photo: PhotoEntity) {
        viewModelScope.launch {
            val saved = repository.exportAiRestoration(photo)
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Restored vintage photo! Saved to 'Restored Photos' album")
            } else {
                postMessage("Unable to restore photo")
            }
        }
    }

    fun exportAiSuperRes(photo: PhotoEntity) {
        viewModelScope.launch {
            val saved = repository.exportAiSuperRes(photo)
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Upscaled 2x with crisp neural detail! Saved to 'AI Upscaled' album")
            } else {
                postMessage("Unable to upscale photo")
            }
        }
    }

    fun createAdvancedCollage(
        photoPaths: List<String>,
        layoutMode: com.example.ui.studio.CollageLayoutMode,
        aspectRatio: CropAspectRatio,
        spacingDp: Float,
        cornerRadiusDp: Float,
        backgroundColorHex: String
    ) {
        if (photoPaths.size < 2) {
            postMessage("Select at least 2 photos to create a collage")
            return
        }
        val id = photoPaths
        viewModelScope.launch {
            val saved = repository.createAdvancedCollage(
                photoPaths = id,
                layoutMode = layoutMode,
                aspectRatio = aspectRatio,
                spacingDp = spacingDp,
                cornerRadiusDp = cornerRadiusDp,
                backgroundColorHex = backgroundColorHex
            )
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Saved high-res collage to 'Collages' album!")
            } else {
                postMessage("Unable to generate collage")
            }
        }
    }

    fun openCombineWithPhoto(photo: PhotoEntity) {
        _activeLightboxPhotoId.value = null
        _editingPhoto.value = null
        _preselectedStudioPhotoId.value = photo.id
        _studioSubScreenName.value = StudioSubScreen.COMBINE_SCREENSHOTS.name
        _currentTab.value = GalleryTab.STUDIO
    }

    fun openAiMagicWithPhoto(photo: PhotoEntity) {
        _activeLightboxPhotoId.value = null
        _editingPhoto.value = null
        _preselectedStudioPhotoId.value = photo.id
        _studioSubScreenName.value = StudioSubScreen.AI_MAGIC.name
        _currentTab.value = GalleryTab.STUDIO
    }

    fun openStudioEditorWithPhoto(photo: PhotoEntity, recipeJson: String? = null) {
        _activeLightboxPhotoId.value = null
        _editingPhoto.value = null
        _pendingEditorRecipeJson.value = recipeJson
        _preselectedStudioPhotoId.value = photo.id
        _studioSubScreenName.value = StudioSubScreen.PHOTO_EDITOR.name
        _currentTab.value = GalleryTab.STUDIO
    }

    fun consumePreselectedStudioPhoto() {
        _preselectedStudioPhotoId.value = null
    }

    fun consumePendingEditorRecipe() {
        _pendingEditorRecipeJson.value = null
    }

    fun sendBitmapToPhotoEditor(bitmap: Bitmap, sourcePhoto: PhotoEntity, toolTitle: String) {
        viewModelScope.launch {
            val saved = repository.saveStudioBitmapAndRegisterProject(
                bitmap = bitmap,
                title = "${sourcePhoto.title} • $toolTitle",
                albumName = "Studio AI",
                filePrefix = "AI_EDIT",
                projectType = CreativeProjectTypes.AI,
                toolName = toolTitle,
                sourcePhotoPath = sourcePhoto.filePath,
                mimeType = "image/jpeg",
                quality = 94
            )
            if (saved != null) {
                openStudioEditorWithPhoto(saved.first)
                postMessage("Opened AI result in Photo Editor")
            } else {
                postMessage("Unable to hand off image to Photo Editor")
            }
        }
    }

    fun combineScreenshots(
        selectedPhotos: List<PhotoEntity>,
        config: com.example.ui.studio.StitchConfig
    ) {
        if (selectedPhotos.size < 2) {
            postMessage("Select at least 2 screenshots to combine")
            return
        }
        if (_isCombiningScreenshots.value) return
        viewModelScope.launch {
            _isCombiningScreenshots.value = true
            try {
                val saved = repository.combineScreenshots(
                    selectedPhotos = selectedPhotos,
                    config = config
                )
                if (saved != null) {
                    postMessage("Saved combined copy (${saved.width}×${saved.height}) to Combined Screenshots")
                } else {
                    postMessage("Could not combine selected screenshots")
                }
            } finally {
                _isCombiningScreenshots.value = false
            }
        }
    }

    fun exportRawDevelopedPhoto(
        photo: PhotoEntity,
        kelvinTemp: Int,
        tint: Float,
        exposureEv: Float,
        highlightRecovery: Float,
        shadowRecovery: Float,
        chromaDenoise: Float
    ) {
        viewModelScope.launch {
            val saved = repository.exportRawDevelopedPhoto(
                photo = photo,
                kelvinTemp = kelvinTemp,
                tint = tint,
                exposureEv = exposureEv,
                highlightRecovery = highlightRecovery,
                shadowRecovery = shadowRecovery,
                chromaDenoise = chromaDenoise
            )
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                postMessage("Developed master photograph to 'RAW Develop' album!")
            } else {
                postMessage("Unable to process and develop RAW photo")
            }
        }
    }

    fun executeBatchStudioAction(
        targets: List<PhotoEntity>,
        mode: com.example.ui.studio.BatchActionMode,
        presetId: String?,
        cropRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
        filterIntensity: Float = 1f,
        rotationDegrees: Int = 0
    ) {
        if (targets.isEmpty()) return
        val outputAlbum = when (mode) {
            com.example.ui.studio.BatchActionMode.BATCH_EDIT,
            com.example.ui.studio.BatchActionMode.APPLY_FILTER -> "Batch Edits"
            else -> "Compressed"
        }
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            _batchProgress.value = BatchProgressState(
                isRunning = true,
                modeLabel = mode.label,
                total = targets.size,
                outputAlbum = outputAlbum
            )
            try {
                val count = repository.executeBatchStudioAction(
                    targets = targets,
                    mode = mode,
                    presetId = presetId,
                    cropRatio = cropRatio,
                    filterIntensity = filterIntensity,
                    rotationDegrees = rotationDegrees,
                    onProgress = { completed, succeeded, failed ->
                        _batchProgress.value = _batchProgress.value.copy(
                            completed = completed,
                            succeeded = succeeded,
                            failed = failed
                        )
                    }
                )
                val failedCount = (targets.size - count).coerceAtLeast(0)
                val summary = "Processed $count of ${targets.size} photo(s) into '$outputAlbum' album."
                _batchProgress.value = BatchProgressState(
                    isRunning = false,
                    isFinished = true,
                    wasCancelled = false,
                    modeLabel = mode.label,
                    total = targets.size,
                    completed = targets.size,
                    succeeded = count,
                    failed = failedCount,
                    outputAlbum = outputAlbum,
                    summaryMessage = summary
                )
                postMessage(summary)
            } catch (_: CancellationException) {
                val current = _batchProgress.value
                val summary = "Cancelled batch job (${current.succeeded}/${targets.size} saved)."
                _batchProgress.value = current.copy(
                    isRunning = false,
                    isFinished = true,
                    wasCancelled = true,
                    summaryMessage = summary
                )
                postMessage(summary)
            }
        }
    }

    fun batchShrinkPhotos(
        ids: List<Long>,
        scaleFactor: Float = 0.75f,
        jpegQuality: Int = 80
    ) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = repository.batchShrinkPhotos(ids, scaleFactor, jpegQuality)
            clearSelection()
            postMessage("Optimized $count photo(s) into 'Optimized Archive' album!")
        }
    }

    fun quickRotatePhoto90(photo: PhotoEntity) {
        viewModelScope.launch {
            val saved = repository.applyStudioEdits(
                original = photo,
                preset = PhotoFilterPreset.ORIGINAL,
                brightness = 0f,
                contrast = 1f,
                saturation = 1f,
                rotationDegrees = 90,
                flipHorizontal = false,
                flipVertical = false,
                cropRatio = CropAspectRatio.ORIGINAL,
                saveAsCopy = false
            )
            if (saved != null) {
                loadHistogramForPhoto(saved)
                postMessage("Rotated '${saved.title}' 90° clockwise")
            }
        }
    }

    fun duplicatePhoto(photo: PhotoEntity) {
        viewModelScope.launch {
            val copy = repository.duplicatePhoto(photo)
            if (copy != null) {
                postMessage("Duplicated '${copy.title}' in '${copy.albumName}'")
            }
        }
    }

    fun startAiAnalyzePhotosByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        AiPhotoOrganizerService.startOrganizePhotosByIds(
            context = appContext,
            photoIds = ids,
            moveIntoCategoryAlbums = _aiMoveIntoCategoryAlbums.value
        )
        clearSelection()
        postMessage("Analyzing ${ids.size} selected photo(s) offline (100% Free AI)...")
    }

    fun createFramedPhoto(
        photo: PhotoEntity,
        frameStyleName: String,
        showExifSignature: Boolean,
        customBadgeText: String = ""
    ) {
        viewModelScope.launch {
            val saved = repository.createFramedPhoto(
                original = photo,
                frameStyleName = frameStyleName,
                showExifSignature = showExifSignature,
                customBadgeText = customBadgeText
            )
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage("Saved framed gallery print '${saved.title}'!")
            } else {
                postMessage("Unable to render framed print")
            }
        }
    }

    fun renamePerson(personId: Long, newName: String) {
        viewModelScope.launch {
            repository.renamePerson(personId, newName)
            val label = newName.trim().ifEmpty { "Unnamed" }
            postMessage("Updated profile name to '$label'")
        }
    }

    fun hidePerson(personId: Long) {
        viewModelScope.launch {
            repository.hidePerson(personId)
            postMessage("Hidden from People")
        }
    }

    fun mergePersons(sourcePersonId: Long, targetPersonId: Long, targetName: String) {
        viewModelScope.launch {
            repository.mergePersons(sourcePersonId, targetPersonId)
            postMessage("Merged into '$targetName'")
        }
    }

    fun removePhotosFromPerson(personId: Long, photoIds: List<Long>) {
        if (photoIds.isEmpty()) return
        viewModelScope.launch {
            repository.removePhotosFromPerson(personId, photoIds)
            postMessage(
                if (photoIds.size == 1) "Removed photo from person"
                else "Removed ${photoIds.size} photos from person"
            )
        }
    }

    fun setupGrowthTimeline(personId: Long, childName: String, dobMs: Long) {
        viewModelScope.launch {
            repository.setupGrowthTimeline(personId, childName, dobMs)
            postMessage("Activated Growth Timeline for '${childName.trim().ifEmpty { "Little One" }}'")
        }
    }

    fun togglePhotoMilestoneSticker(photo: PhotoEntity, sticker: String) {
        viewModelScope.launch {
            val next = if (photo.milestoneSticker == sticker) "" else sticker
            repository.updatePhotoMilestoneSticker(photo.id, next)
            postMessage(
                if (next.isNotEmpty()) "Added '$next' milestone sticker"
                else "Removed milestone sticker"
            )
        }
    }

    fun prepareExifStrippedShare(photo: PhotoEntity, onFileReady: (java.io.File?) -> Unit) {
        viewModelScope.launch {
            val file = repository.createExifStrippedShareFile(photo)
            onFileReady(file)
        }
    }

    fun applyQuickLutPreset(
        photo: PhotoEntity,
        preset: PhotoFilterPreset,
        saveAsCopy: Boolean = false
    ) {
        viewModelScope.launch {
            val saved = repository.applyStudioEdits(
                original = photo,
                preset = preset,
                brightness = 0f,
                contrast = 1f,
                saturation = 1f,
                rotationDegrees = 0,
                flipHorizontal = false,
                flipVertical = false,
                cropRatio = CropAspectRatio.ORIGINAL,
                saveAsCopy = saveAsCopy
            )
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage("Applied '${preset.displayName}' LUT grade to '${saved.title}'")
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.update { it.copy(searchQuery = query) }
    }

    fun selectTagFilter(tag: String) {
        _filterState.update { current ->
            val nextTag = if (current.selectedTag.equals(tag, ignoreCase = true) &&
                !tag.equals("All", ignoreCase = true)
            ) {
                "All"
            } else {
                tag
            }
            current.copy(selectedTag = nextTag)
        }
    }

    fun openAlbumDetail(albumName: String?) {
        _filterState.update { it.copy(selectedAlbumName = albumName) }
        clearSelection()
    }

    fun updateSortOption(option: SortOption) {
        _filterState.update { it.copy(sortOption = option) }
        prefs.edit().putString("preferred_photo_sort", option.name).commit()
    }

    fun cycleGridDensity() {
        val values = GridDensity.entries
        val nextIndex = (values.indexOf(_filterState.value.gridDensity) + 1) % values.size
        setGridDensity(values[nextIndex])
    }

    fun toggleSelectionMode() {
        val next = !_isSelectionMode.value
        _isSelectionMode.value = next
        if (!next) {
            _selectedPhotoIds.value = emptySet()
        } else {
            postMessage("Multi-Select Mode active: tap photos to select")
        }
    }

    fun togglePhotoSelection(photoId: Long) {
        _isSelectionMode.value = true
        _selectedPhotoIds.update { current ->
            if (current.contains(photoId)) current - photoId else current + photoId
        }
    }

    fun selectAllCurrentPhotos(photos: List<PhotoEntity>) {
        _isSelectionMode.value = true
        _selectedPhotoIds.value = photos.map { it.id }.toSet()
        postMessage("Selected all ${photos.size} photos")
    }

    fun toggleDateGroupSelection(groupPhotos: List<PhotoEntity>, groupTitle: String) {
        if (groupPhotos.isEmpty()) return
        val groupIds = groupPhotos.map { it.id }.toSet()
        val current = _selectedPhotoIds.value
        val allAlreadySelected = groupIds.all { it in current }
        if (allAlreadySelected) {
            val next = current - groupIds
            _selectedPhotoIds.value = next
            if (next.isEmpty()) {
                _isSelectionMode.value = false
            }
            postMessage("Deselected $groupTitle (${groupIds.size})")
        } else {
            _isSelectionMode.value = true
            _selectedPhotoIds.value = current + groupIds
            postMessage("Selected ${groupIds.size} item${if (groupIds.size > 1) "s" else ""} from $groupTitle")
        }
    }

    fun selectFavoritePhotos(photos: List<PhotoEntity>) {
        _isSelectionMode.value = true
        val favIds = photos.filter { it.isFavorite }.map { it.id }.toSet()
        _selectedPhotoIds.value = favIds
        postMessage("Selected ${favIds.size} favorite photos")
    }

    fun invertPhotoSelection(photos: List<PhotoEntity>) {
        _isSelectionMode.value = true
        val current = _selectedPhotoIds.value
        val inverted = photos.map { it.id }.filter { it !in current }.toSet()
        _selectedPhotoIds.value = inverted
        postMessage("Inverted selection (${inverted.size} selected)")
    }

    fun clearSelection() {
        _isSelectionMode.value = false
        _selectedPhotoIds.value = emptySet()
    }

    fun openLightbox(photo: PhotoEntity, startSlideshow: Boolean = false) {
        _activeLightboxPhotoId.value = photo.id
        _isSlideshowPlaying.value = startSlideshow
    }

    fun closeLightbox() {
        _activeLightboxPhotoId.value = null
        _isSlideshowPlaying.value = false
    }

    fun openExifSheetForPhoto(photo: PhotoEntity) {
        _editingPhoto.value = null
        _inspectedExifPhotoId.value = photo.id
        loadHistogramForPhoto(photo)
    }

    fun closeExifSheet() {
        _inspectedExifPhotoId.value = null
    }

    fun toggleSlideshow() {
        _isSlideshowPlaying.update { !it }
    }

    fun cycleSlideshowInterval() {
        val next = when (_slideshowIntervalSec.value) {
            2 -> 4
            4 -> 6
            else -> 2
        }
        _slideshowIntervalSec.value = next
    }

    fun loadHistogramForPhoto(photo: PhotoEntity) {
        viewModelScope.launch {
            _activeHistogram.value = PhotoImageProcessor.computeLuminanceHistogram(
                filePath = photo.filePath,
                context = appContext
            )
        }
    }

    fun openPhotoEditor(photo: PhotoEntity, initialTab: Int = 0) {
        _inspectedExifPhotoId.value = null
        _editorInitialTab.value = initialTab.coerceIn(0, 2)
        _editingPhoto.value = photo
        _isSlideshowPlaying.value = false
        loadHistogramForPhoto(photo)
    }

    fun openPhotoCropStudio(photo: PhotoEntity) {
        openPhotoEditor(photo, initialTab = 2)
    }

    fun closePhotoEditor() {
        _editingPhoto.value = null
    }

    fun openMemoryComposerWithPhoto(photo: PhotoEntity) {
        _photoForMemoryComposer.value = photo
        _activeLightboxPhotoId.value = null
        _currentTab.value = GalleryTab.STUDIO
    }

    fun consumePhotoForMemoryComposer() {
        _photoForMemoryComposer.value = null
    }

    fun saveLittleMemory(memory: MemoryEntryEntity) {
        viewModelScope.launch {
            repository.saveMemoryEntry(memory)
            postMessage(
                if (memory.isTimeCapsule) "Sealed '${memory.title}' in a Time Capsule!"
                else "Saved '${memory.title}' to Keepsakes journal"
            )
        }
    }

    fun deleteLittleMemory(memoryId: Long) {
        viewModelScope.launch {
            repository.deleteMemoryEntry(memoryId)
            postMessage("Removed memory entry from journal")
        }
    }

    fun toggleMemoryPinned(memory: MemoryEntryEntity) {
        viewModelScope.launch {
            repository.toggleMemoryPinned(memory)
            postMessage(
                if (!memory.isPinnedHighlight) "Pinned to Curated Highlights"
                else "Unpinned from Highlights"
            )
        }
    }

    fun unlockTimeCapsule(memory: MemoryEntryEntity) {
        viewModelScope.launch {
            repository.unlockTimeCapsule(memory.id)
            postMessage("Unlocked Time Capsule: '${memory.title}'!")
        }
    }

    fun exportPolaroidKeepsake(memory: MemoryEntryEntity) {
        viewModelScope.launch {
            val savedPhoto = repository.exportMemoryAsPolaroidToGallery(memory)
            if (savedPhoto != null) {
                postMessage("Saved printed Polaroid card to 'Keepsakes' album!")
            } else {
                postMessage("Unable to generate Polaroid keepsake card")
            }
        }
    }

    fun saveMilestoneReminder(milestone: MilestoneReminderEntity) {
        viewModelScope.launch {
            repository.saveMilestoneReminder(milestone)
            postMessage("Saved milestone '${milestone.title}'")
        }
    }

    fun toggleMilestoneCompleted(milestone: MilestoneReminderEntity) {
        viewModelScope.launch {
            repository.toggleMilestoneCompleted(milestone)
            postMessage(
                if (!milestone.isCompleted) "Marked '${milestone.title}' as completed! 🎉"
                else "Reopened milestone '${milestone.title}'"
            )
        }
    }

    fun deleteMilestone(id: Long) {
        viewModelScope.launch {
            repository.deleteMilestone(id)
            postMessage("Deleted milestone entry")
        }
    }

    fun applyPhotoEdits(
        original: PhotoEntity,
        preset: PhotoFilterPreset,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        rotationDegrees: Int,
        flipHorizontal: Boolean,
        flipVertical: Boolean,
        cropRatio: CropAspectRatio,
        saveAsCopy: Boolean,
        customCropBounds: android.graphics.RectF? = null
    ) {
        viewModelScope.launch {
            val saved = repository.applyStudioEdits(
                original = original,
                preset = preset,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                rotationDegrees = rotationDegrees,
                flipHorizontal = flipHorizontal,
                flipVertical = flipVertical,
                cropRatio = cropRatio,
                saveAsCopy = saveAsCopy,
                customCropBounds = customCropBounds
            )
            _editingPhoto.value = null
            if (saved != null) {
                _activeLightboxPhotoId.value = saved.id
                loadHistogramForPhoto(saved)
                postMessage(
                    if (saveAsCopy) "Saved edited print '${saved.title}' (${saved.resolutionText})"
                    else "Updated '${saved.title}' (${saved.resolutionText})"
                )
            } else {
                postMessage("Unable to process image file")
            }
        }
    }

    fun createNewAlbum(name: String, description: String) {
        viewModelScope.launch {
            repository.createCustomAlbum(name, description)
            postMessage("Created album '${name.trim()}'")
        }
    }

    fun renameAlbum(oldName: String, newName: String) {
        viewModelScope.launch {
            if (repository.renameCustomAlbum(oldName, newName)) {
                if (_filterState.value.selectedAlbumName.equals(oldName, ignoreCase = true)) {
                    _filterState.update { it.copy(selectedAlbumName = newName.trim()) }
                }
                postMessage("Renamed album to '${newName.trim()}'")
            }
        }
    }

    fun deleteAlbumPreservingPhotos(albumName: String) {
        viewModelScope.launch {
            repository.deleteCustomAlbumPreservingPhotos(albumName)
            if (_filterState.value.selectedAlbumName.equals(albumName, ignoreCase = true)) {
                _filterState.update { it.copy(selectedAlbumName = null) }
            }
            postMessage("Deleted album '$albumName' (original photos kept in Camera Roll)")
        }
    }

    fun importDevicePhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val targetAlbum = _filterState.value.selectedAlbumName ?: "Camera Roll"
        viewModelScope.launch {
            val importedIds = repository.importPhotosFromUris(uris, targetAlbum)
            val count = importedIds.size
            if (count > 0) {
                if (_aiAutoTagOnImport.value) {
                    AiPhotoOrganizerService.startOrganizePhotosByIds(
                        context = appContext,
                        photoIds = importedIds,
                        moveIntoCategoryAlbums = _aiMoveIntoCategoryAlbums.value
                    )
                    postMessage("Imported $count photo${if (count > 1) "s" else ""}")
                } else {
                    postMessage("Imported $count photo${if (count > 1) "s" else ""} into $targetAlbum")
                }
                triggerBackgroundFaceIndexing()
            } else {
                postMessage("Could not import selected media")
            }
        }
    }

    fun saveCameraCapture(bitmap: Bitmap?) {
        if (bitmap == null) return
        val targetAlbum = _filterState.value.selectedAlbumName ?: "Camera Roll"
        viewModelScope.launch {
            val photo = repository.saveCapturedBitmap(bitmap, targetAlbum)
            if (_aiAutoTagOnImport.value) {
                AiPhotoOrganizerService.startOrganizePhotosByIds(
                    context = appContext,
                    photoIds = listOf(photo.id),
                    moveIntoCategoryAlbums = _aiMoveIntoCategoryAlbums.value
                )
            }
            triggerBackgroundFaceIndexing()
            postMessage("Saved '${photo.title}' to $targetAlbum")
        }
    }

    fun clearDefaultSamplePhotos() {
        viewModelScope.launch {
            val removed = repository.clearDefaultSamplePhotos()
            postMessage(
                if (removed > 0) "Removed $removed default sample photos"
                else "Default sample photos already cleared"
            )
        }
    }

    fun loadSampleDemoPhotos() {
        viewModelScope.launch {
            val added = repository.loadSampleDemoPhotos()
            if (added > 0) {
                triggerBackgroundFaceIndexing()
            }
            postMessage(
                if (added > 0) "Loaded $added sample demo photos"
                else "Sample demo photos are already loaded"
            )
        }
    }

    fun startAiOrganizeAllPhotos(onlyUntagged: Boolean = false) {
        AiPhotoOrganizerService.startOrganizeLibrary(
            context = appContext,
            moveIntoCategoryAlbums = _aiMoveIntoCategoryAlbums.value,
            onlyUntagged = onlyUntagged
        )
        postMessage("Started AI Background Photo Organizer (Food, Travel, Portraits & more)")
    }

    fun startAiAnalyzeSinglePhoto(photo: PhotoEntity) {
        AiPhotoOrganizerService.startOrganizePhotosByIds(
            context = appContext,
            photoIds = listOf(photo.id),
            moveIntoCategoryAlbums = _aiMoveIntoCategoryAlbums.value
        )
        postMessage("Analyzing '${photo.title}' on-device (100% Free AI)...")
    }

    fun cancelAiOrganizerService() {
        AiPhotoOrganizerService.cancelRunningService(appContext)
        postMessage("Cancelled background AI photo organizer")
    }

    fun toggleAiMoveIntoCategoryAlbums() {
        val next = !_aiMoveIntoCategoryAlbums.value
        _aiMoveIntoCategoryAlbums.value = next
        prefs.edit().putBoolean("ai_move_into_albums", next).apply()
        postMessage(
            if (next) "AI Organizer will move photos into Category Albums (Food, Travel, Portraits…)"
            else "AI Organizer set to Tag-Only mode (keeps existing albums)"
        )
    }

    fun toggleAiAutoTagOnImport() {
        val next = !_aiAutoTagOnImport.value
        _aiAutoTagOnImport.value = next
        prefs.edit().putBoolean("ai_auto_tag_on_import", next).apply()
        postMessage(
            if (next) "Background AI Auto-Tagging enabled for new imports & captures"
            else "Background AI Auto-Tagging on import paused"
        )
    }

    fun dismissAiOrganizerBanner() {
        AiOrganizerStatusBus.resetToIdle()
    }

    fun toggleFavorite(photo: PhotoEntity) {
        viewModelScope.launch {
            val isNowFavorite = repository.toggleFavorite(photo)
            val msg = if (isNowFavorite) {
                "Added '${photo.title}' to Favorites ♥"
            } else {
                "Removed '${photo.title}' from Favorites"
            }
            postMessage(msg)
        }
    }

    fun assignPhotoCategory(photo: PhotoEntity, categoryName: String) {
        viewModelScope.launch {
            repository.assignPhotoCategory(photo, categoryName)
            postMessage("Categorized '${photo.title}' under '$categoryName'")
        }
    }

    fun favoriteAllInList(photos: List<PhotoEntity>, label: String = "Section") {
        if (photos.isEmpty()) return
        viewModelScope.launch {
            val allAlreadyFav = photos.all { it.isFavorite }
            val nextFav = !allAlreadyFav
            repository.setFavoriteBatch(photos.map { it.id }, nextFav)
            postMessage(
                if (nextFav) "Favorited ${photos.size} photo(s) in $label ♥"
                else "Unfavorited ${photos.size} photo(s) in $label"
            )
        }
    }

    fun updatePhotoMetadata(
        photo: PhotoEntity,
        title: String,
        album: String,
        tags: String,
        notes: String,
        location: String,
        cameraModel: String = photo.cameraModel,
        aperture: String = photo.aperture,
        shutterSpeed: String = photo.shutterSpeed,
        iso: String = photo.iso,
        focalLength: String = photo.focalLength
    ) {
        viewModelScope.launch {
            repository.updateMetadata(
                photo = photo,
                newTitle = title,
                newAlbum = album,
                newTags = tags,
                newNotes = notes,
                newLocation = location,
                newCameraModel = cameraModel,
                newAperture = aperture,
                newShutterSpeed = shutterSpeed,
                newIso = iso,
                newFocalLength = focalLength
            )
            postMessage("Updated EXIF & archival metadata for '${title.trim().ifEmpty { photo.title }}'")
        }
    }

    fun batchFavoriteSelected(favorite: Boolean) {
        val ids = _selectedPhotoIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.setFavoriteBatch(ids, favorite)
            clearSelection()
            postMessage("${ids.size} photo(s) ${if (favorite) "favorited ♥" else "unfavorited"}")
        }
    }

    fun toggleBatchFavoriteSelected(selectedPhotos: List<PhotoEntity>) {
        if (selectedPhotos.isEmpty()) return
        val nextFavorite = !selectedPhotos.all { it.isFavorite }
        batchFavoriteSelected(nextFavorite)
    }

    fun movePhotosToAlbum(ids: List<Long>, targetAlbum: String, copyInsteadOfMove: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            if (copyInsteadOfMove) {
                repository.copyPhotosToAlbum(ids, targetAlbum)
                postMessage("Copied ${ids.size} photo(s) to '$targetAlbum'")
            } else {
                repository.movePhotosToAlbum(ids, targetAlbum)
                postMessage("Moved ${ids.size} photo(s) to '$targetAlbum'")
            }
            clearSelection()
        }
    }

    fun setVaultLocked(ids: List<Long>, locked: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.setVaultLockedBatch(ids, locked)
            clearSelection()
            if (_activeLightboxPhotoId.value in ids) {
                closeLightbox()
            }
            postMessage(
                if (locked) "Moved ${ids.size} photo(s) to Private Vault"
                else "Restored ${ids.size} photo(s) to Public Gallery"
            )
        }
    }

    fun moveToTrash(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.moveToTrashBatch(ids)
            clearSelection()
            if (_activeLightboxPhotoId.value in ids) {
                closeLightbox()
            }
            postMessage("Moved ${ids.size} photo(s) to Recycle Bin")
        }
    }

    fun restoreFromTrash(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.restoreFromTrashBatch(ids)
            clearSelection()
            postMessage("Restored ${ids.size} photo(s) from Recycle Bin")
        }
    }

    fun permanentlyDelete(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = repository.permanentlyDeleteBatch(ids)
            clearSelection()
            if (_activeLightboxPhotoId.value in ids) {
                closeLightbox()
            }
            postMessage("Permanently deleted $count photo${if (count > 1) "s" else ""} from local storage")
        }
    }

    fun deleteSelectedPhotosFromLocalStorage() {
        val ids = _selectedPhotoIds.value.toList()
        if (ids.isEmpty()) return
        permanentlyDelete(ids)
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            val count = repository.emptyTrash()
            if (count > 0) {
                postMessage("Emptied Recycle Bin ($count file${if (count > 1) "s" else ""} removed)")
            }
        }
    }

    fun attemptUnlockVault(enteredPin: String): Boolean {
        val valid = VaultSecurityManager.verifyPin(appContext, enteredPin)
        if (valid) {
            _isVaultUnlocked.value = true
        }
        return valid
    }

    fun quickUnlockVault() {
        if (_vaultBiometricEnabled.value) {
            _isVaultUnlocked.value = true
        }
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
    }

    fun updateVaultPin(newPin: String) {
        if (VaultSecurityManager.updatePin(appContext, newPin)) {
            _hasCustomVaultPin.value = true
            postMessage("Updated Private Vault 4-digit PIN (secured locally)")
        }
    }

    fun toggleVaultBiometric() {
        val next = !_vaultBiometricEnabled.value
        _vaultBiometricEnabled.value = next
        prefs.edit().putBoolean("vault_biometric_enabled", next).apply()
        postMessage(
            if (next) "Biometric & Passkey unlock enabled for Private Vault"
            else "Biometric quick-unlock disabled (PIN required)"
        )
    }

    fun saveCreativeProject(
        title: String,
        type: String,
        sourcePhotoPath: String,
        outputPhotoPath: String = "",
        recipeJson: String = "",
        status: String = CreativeProjectStatuses.SAVED,
        toolName: String = ""
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.saveCreativeProject(
                CreativeProjectEntity(
                    title = title,
                    type = type,
                    sourcePhotoPath = sourcePhotoPath,
                    outputPhotoPath = outputPhotoPath,
                    recipeJson = recipeJson,
                    status = status,
                    toolName = toolName,
                    createdAt = now,
                    updatedAt = now
                )
            )
            postMessage("Saved \"$title\" to My Creations")
        }
    }

    fun renameCreativeProject(id: Long, newTitle: String) {
        viewModelScope.launch {
            repository.renameCreativeProject(id, newTitle)
            postMessage("Renamed creation to \"$newTitle\"")
        }
    }

    fun duplicateCreativeProject(project: CreativeProjectEntity) {
        viewModelScope.launch {
            repository.duplicateCreativeProject(project)
            postMessage("Duplicated \"${project.title}\"")
        }
    }

    fun deleteCreativeProject(id: Long) {
        viewModelScope.launch {
            repository.deleteCreativeProject(id)
            postMessage("Removed creation from My Creations")
        }
    }

    fun saveStudioCreationBitmap(
        bitmap: Bitmap,
        title: String,
        albumName: String,
        filePrefix: String,
        projectType: String,
        toolName: String,
        sourcePhotoPath: String,
        recipeJson: String = "",
        mimeType: String = "image/jpeg",
        quality: Int = 94,
        onSaved: ((PhotoEntity) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val saved = repository.saveStudioBitmapAndRegisterProject(
                bitmap = bitmap,
                title = title,
                albumName = albumName,
                filePrefix = filePrefix,
                projectType = projectType,
                toolName = toolName,
                sourcePhotoPath = sourcePhotoPath,
                recipeJson = recipeJson,
                mimeType = mimeType,
                quality = quality
            )
            if (saved != null) {
                postMessage("Saved \"$title\" to $albumName & My Creations")
                onSaved?.invoke(saved.first)
            } else {
                postMessage("Could not save creation. Please check available storage.")
            }
        }
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbarMessage() {
        _snackbarMessage.value = null
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val db = GalleryDatabase.getInstance(context.applicationContext)
            val repo = GalleryRepository(context.applicationContext, db.photoDao())
            return GalleryViewModel(repo, context.applicationContext) as T
        }
    }
}
