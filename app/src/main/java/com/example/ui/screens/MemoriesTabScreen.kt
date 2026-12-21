package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.MemoryCollection
import com.example.data.MemoryCollectionKind
import com.example.data.MemoryEntryEntity
import com.example.data.MilestoneReminderEntity
import com.example.data.PersonClusterEntity
import com.example.data.PhotoEntity
import com.example.data.PhotoFaceTagEntity
import com.example.data.PhotoImageProcessor
import com.example.face.FaceIndexingUiState
import com.example.ui.components.MinimalDefaults
import com.example.ui.components.MinimalDivider
import com.example.ui.components.MinimalEmptyState
import com.example.ui.components.minimalPhotoScrim
import com.example.ui.theme.MinimalThemeSpec

/**
 * Minimal chronological storytelling Memories tab.
 * Contains ONLY the four essential sections:
 * 1. On This Day (featured photo + subtle timeline dot/date)
 * 2. Curated Memories (compact highlight thumbnails)
 * 3. People (human faces only, automatic background discovery)
 * 4. Keepsake Diary (clean hairline row)
 */
@Composable
fun MemoriesTabScreen(
    activeTheme: MinimalThemeSpec,
    collections: List<MemoryCollection>,
    allPhotos: List<PhotoEntity>,
    persons: List<PersonClusterEntity>,
    faceTags: List<PhotoFaceTagEntity>,
    memories: List<MemoryEntryEntity>,
    milestones: List<MilestoneReminderEntity>,
    faceIndexingState: FaceIndexingUiState = FaceIndexingUiState(),
    onPhotoClick: (PhotoEntity) -> Unit,
    onOpenPeopleDirectory: () -> Unit,
    onOpenPerson: (PersonClusterEntity) -> Unit,
    onOpenDiary: () -> Unit
) {
    var selectedCollection by remember { mutableStateOf<MemoryCollection?>(null) }

    if (selectedCollection != null) {
        MemoryCollectionDetailView(
            activeTheme = activeTheme,
            collection = selectedCollection!!,
            onBack = { selectedCollection = null },
            onPhotoClick = onPhotoClick
        )
        return
    }

    val context = LocalContext.current
    val onThisDayCollection = remember(collections) {
        collections.firstOrNull { it.kind == MemoryCollectionKind.ON_THIS_DAY }
            ?: collections.firstOrNull { it.kind == MemoryCollectionKind.THIS_WEEK }
            ?: collections.firstOrNull()
    }
    val curatedCollections = remember(collections, onThisDayCollection) {
        collections.filter { it.id != onThisDayCollection?.id }
    }
    val visiblePeople = remember(persons) {
        persons.filter { !it.isPet && !it.isHidden && it.mergedIntoPersonId == null }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(activeTheme.background)
            .testTag("memories_tab_screen"),
        contentPadding = PaddingValues(
            start = MinimalDefaults.HorizontalPadding,
            end = MinimalDefaults.HorizontalPadding,
            top = 12.dp,
            bottom = 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Minimal Header
        item(key = "memories_header", contentType = "header") {
            Text(
                text = "Memories",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                color = activeTheme.textPrimary
            )
        }

        // 1. On This Day — featured borderless photography with subtle timeline indicator
        item(key = "memories_on_this_day", contentType = "hero") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(activeTheme.textPrimary)
                    )
                    Text(
                        text = onThisDayCollection?.kind?.label ?: "On This Day",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = activeTheme.textSecondary
                    )
                }

                if (onThisDayCollection != null) {
                    val heroModel = remember(onThisDayCollection.coverPhotoPath) {
                        PhotoImageProcessor.buildThumbnailRequest(
                            context,
                            onThisDayCollection.coverPhotoPath,
                            960,
                            960
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(MinimalDefaults.MediaCorner))
                            .background(activeTheme.placeholder)
                            .clickable { selectedCollection = onThisDayCollection }
                            .testTag("memory_hero_card")
                    ) {
                        AsyncImage(
                            model = heroModel,
                            contentDescription = onThisDayCollection.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(minimalPhotoScrim())
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = onThisDayCollection.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = onThisDayCollection.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    MinimalEmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = "No Memories Yet",
                        subtitle = "Highlights from your library will appear here automatically.",
                        theme = activeTheme
                    )
                }
            }
        }

        // 2. Curated Memories — compact borderless thumbnails with calm typography below
        if (curatedCollections.isNotEmpty()) {
            item(key = "memories_curated", contentType = "carousel") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MinimalDivider(activeTheme)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Highlights",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = activeTheme.textPrimary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("curated_memories_row")
                    ) {
                        items(
                            items = curatedCollections,
                            key = { it.id },
                            contentType = { "memory_highlight" }
                        ) { collection ->
                            val thumb = remember(collection.coverPhotoPath) {
                                PhotoImageProcessor.buildThumbnailRequest(
                                    context,
                                    collection.coverPhotoPath,
                                    400,
                                    400
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .width(156.dp)
                                    .clickable { selectedCollection = collection }
                                    .testTag("memory_card_${collection.id}"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = collection.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(176.dp)
                                        .clip(RoundedCornerShape(MinimalDefaults.SmallCorner))
                                        .background(activeTheme.placeholder)
                                )
                                Text(
                                    text = collection.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = activeTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${collection.photos.size} photos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. People (automatic background discovery, no Pets, no controls)
        item(key = "memories_people", contentType = "people") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memories_people_section"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MinimalDivider(activeTheme)
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "People",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = activeTheme.textPrimary
                    )
                    if (visiblePeople.isNotEmpty()) {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge,
                            color = activeTheme.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenPeopleDirectory() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("memories_people_see_all")
                        )
                    }
                }

                AnimatedVisibility(
                    visible = faceIndexingState.isScanning && faceIndexingState.isInitialScan,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    LinearProgressIndicator(
                        progress = { faceIndexingState.progress },
                        color = activeTheme.textPrimary,
                        trackColor = activeTheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .testTag("people_initial_scan_indicator")
                    )
                }

                if (visiblePeople.isEmpty()) {
                    Text(
                        text = if (faceIndexingState.isScanning) {
                            "Finding people in your photos…"
                        } else {
                            "People from your photos will appear here automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = activeTheme.textSecondary
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.testTag("memories_people_row")
                    ) {
                        items(
                            items = visiblePeople,
                            key = { it.id },
                            contentType = { "person_avatar" }
                        ) { person ->
                            val avatar = remember(person.avatarPhotoPath) {
                                PhotoImageProcessor.buildThumbnailRequest(
                                    context,
                                    person.avatarPhotoPath,
                                    180,
                                    180
                                )
                            }
                            val count = remember(faceTags, person.id) {
                                faceTags.count { it.personId == person.id }
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(70.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenPerson(person) }
                                    .padding(vertical = 2.dp)
                                    .testTag("memory_person_item_${person.id}")
                            ) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = person.name.ifBlank { "Person" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(activeTheme.placeholder)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                if (person.name.isNotBlank()) {
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = activeTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Keepsake Diary — restrained minimal row with hairline separator
        item(key = "memories_diary", contentType = "diary_row") {
            Column {
                MinimalDivider(activeTheme)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDiary)
                        .padding(vertical = 16.dp)
                        .testTag("open_memories_diary_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = activeTheme.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "Keepsake Diary",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = activeTheme.textPrimary
                            )
                            Text(
                                text = "${memories.size} saved entries",
                                style = MaterialTheme.typography.bodySmall,
                                color = activeTheme.textSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open Keepsake Diary",
                        tint = activeTheme.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                MinimalDivider(activeTheme)
            }
        }
    }
}

@Composable
private fun MemoryCollectionDetailView(
    activeTheme: MinimalThemeSpec,
    collection: MemoryCollection,
    onBack: () -> Unit,
    onPhotoClick: (PhotoEntity) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(activeTheme.background)
            .testTag("memory_collection_detail")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to memories",
                    tint = activeTheme.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = collection.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = collection.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            }
        }
        MinimalDivider(activeTheme)

        val rows = remember(collection.photos) { collection.photos.chunked(3) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(
                items = rows,
                key = { it.firstOrNull()?.id ?: it.hashCode().toLong() },
                contentType = { "memory_photo_row" }
            ) { rowPhotos ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    rowPhotos.forEach { photo ->
                        val thumb = remember(photo.id, photo.filePath, photo.sizeBytes, photo.dateTaken) {
                            PhotoImageProcessor.buildThumbnailRequest(
                                context,
                                photo.filePath,
                                260,
                                260,
                                cacheVersion = "${photo.sizeBytes}_${photo.dateTaken}"
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .background(activeTheme.placeholder)
                                .clickable { onPhotoClick(photo) }
                        ) {
                            AsyncImage(
                                model = thumb,
                                contentDescription = photo.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (photo.isVideo) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            if (photo.isFavorite) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = "Favorite",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(13.dp)
                                )
                            }
                        }
                    }
                    repeat(3 - rowPhotos.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
