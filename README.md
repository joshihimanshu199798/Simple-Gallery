# Simple Gallery

A native Android photo and video gallery built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **MediaStore**, **Coil**, and **Kotlin Coroutines & Flow**.

## Highlights

- **4-Tab Navigation**: `Photos`, `Albums`, `Memories`, and `Studio` in a frosted edge-to-edge bottom dock with smooth transitions and preserved state.
- **Themes & Customization**: Warm Light Mode, Darkroom Charcoal Dark Mode, **Follow System**, customizable accent color swatches, 11+ complete editorial theme specs, adjustable grid density (2–5 columns + List), and rounded or square thumbnails.
- **Fast MediaStore Browsing**: Android 10+ `ContentResolver.loadThumbnail` fetcher, LRU in-memory thumbnail cache, Coil memory/disk caching, non-destructive Room indexes (`MIGRATION_4_5`), and `ContentObserver` monitoring for both images and videos.
- **Smart Albums**: Real-time MediaStore-backed collections (`Favorites`, `Recently Added`, `Camera`, `Screenshots`, `Videos`, `Downloads`, `WhatsApp Images`, `WhatsApp Videos`, `Instagram`, `Large Files`, `Edited Photos`) with accurate dynamic counts plus custom album creation, renaming, and non-destructive deletion (original photos stay safe in `Camera Roll`).
- **Memories Experience**: Auto-curated real-timestamp memory collections (**On This Day**, **This Week**, **Favorite Highlights**, **Travel Memories**, **Recently Captured**, **Monthly Memories**, **Yearly Recap**), opt-in **People & Pets** grouping with growth timelines, and a built-in **Keepsake Diary & Time Capsules**.
- **Native Video Playback**: Full-screen `VideoView` / `MediaPlayer` playback inside the Lightbox with play/pause, interactive seek bar, elapsed/total duration, speed control (`0.5x–2.0x`), loop, mute, resume position, and lifecycle cleanup.
- **Studio Suite**: Darkroom & Color editor, Film LUTs, Creative & Batch tools, Storage & Format Utilities, Combine Screenshots stitcher, EXIF Frame studio, Private Vault, and Recycle Bin.
- **Local-First Smart Search**: On-device natural-language query parsing (e.g., `"december 2025"`, `"screenshots"`, `"videos"`, `"large files"`, `"favorites"`, `"receipts"`, `"last week"`, `"edited"`).
- **Privacy & Vault Security**: Vault PINs are protected with salted **PBKDF2WithHmacSHA256** (120,000 iterations) and constant-time comparison. Custom PINs are never stored in plaintext or displayed in the UI, and legacy plaintext PIN preferences are automatically migrated and removed. Cloud AI features remain strictly optional.

## Architecture

```
app/src/main/java/com/example/
├── MainActivity.kt                  # App shell, Coil ImageLoader, permissions, 4-tab navigation
├── data/
│   ├── GalleryDatabase.kt           # Room DB (v5) with non-destructive MIGRATION_4_5 indexes
│   ├── PhotoEntity.kt               # Indexed Room entity & metadata formatters
│   ├── GalleryRepository.kt         # MediaStore sync, Smart Albums, album management, edits
│   ├── MediaStoreThumbnailFetcher.kt# Fast OS thumbnail loading + LRU cache
│   ├── SmartSearchEngine.kt         # Local natural-language search parser
│   ├── MemoryCollectionEngine.kt    # Real-timestamp auto memory collections
│   └── VaultSecurityManager.kt      # Salted PBKDF2 PIN hashing & legacy migration
├── service/
│   └── AiPhotoOrganizerService.kt   # Optional background AI categorization
└── ui/
    ├── GalleryViewModel.kt          # StateFlow orchestration, prefs, search, vault, cache
    ├── components/
    │   └── NativeVideoPlayer.kt     # Full-screen native video player controls
    ├── screens/
    │   ├── TimelineAndAlbumsScreen.kt
    │   ├── MemoriesTabScreen.kt
    │   ├── LittleMemoriesScreen.kt
    │   ├── PhotoLightboxScreen.kt
    │   ├── StudioTabScreen.kt
    │   ├── VaultAndTrashScreens.kt
    │   └── SettingsBottomSheet.kt
    └── theme/
        └── AppThemeEngine.kt        # ThemeMode, AccentPaletteCatalog & theme specs
```

## Permissions & Compatibility

- Android 14+ (API 34–35): `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED` (full or selected-photo partial access)
- Android 13 (API 33): `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`
- Android 12 and below: `READ_EXTERNAL_STORAGE`
- Zero-permission Android Photo Picker (`PickMultipleVisualMedia`) and Camera capture supported alongside MediaStore sync.

## Testing

Run local JVM unit tests:

```bash
./gradlew :app:testDebugUnitTest
```
