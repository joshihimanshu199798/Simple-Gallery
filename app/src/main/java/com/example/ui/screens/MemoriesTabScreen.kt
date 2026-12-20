package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.ui.components.AuroraAmbientHeroGradient
import com.example.ui.components.AuroraDefaults
import com.example.ui.components.AuroraEmptyState
import com.example.ui.theme.CompleteUiThemeSpec
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Simplified, Google Photos-inspired Memories tab.
 * Contains ONLY the four essential sections:
 * 1. On This Day
 * 2. Curated Memories
 * 3. People (human faces only, automatically indexed in background)
 * 4. Keepsake Diary
 */
@Composable
fun MemoriesTabScreen(
    activeTheme: CompleteUiThemeSpec,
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
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 128.dp
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Minimal Header
        item {
            Text(
                text = "Memories",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = activeTheme.textPrimary
            )
        }

        // 1. On This Day
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "On This Day",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = activeTheme.textPrimary
                )

                if (onThisDayCollection != null) {
                    val heroModel = remember(onThisDayCollection.coverPhotoPath) {
                        PhotoImageProcessor.buildThumbnailRequest(
                            context,
                            onThisDayCollection.coverPhotoPath,
                            720,
                            720
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(256.dp)
                            .clip(RoundedCornerShape(24.dp))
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
                                .background(AuroraAmbientHeroGradient(activeTheme))
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = activeTheme.primaryAccent,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = activeTheme.onPrimaryAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = onThisDayCollection.kind.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.onPrimaryAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(20.dp)
                        ) {
                            Text(
                                text = onThisDayCollection.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = onThisDayCollection.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.86f)
                            )
                        }
                    }
                } else {
                    AuroraEmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = "No Memories Yet",
                        subtitle = "Highlights from your photo library will appear here automatically.",
                        activeTheme = activeTheme
                    )
                }
            }
        }

        // 2. Curated Memories
        if (curatedCollections.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Curated Memories",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = activeTheme.textPrimary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("curated_memories_row")
                    ) {
                        items(curatedCollections, key = { it.id }) { collection ->
                            val thumb = remember(collection.coverPhotoPath) {
                                PhotoImageProcessor.buildThumbnailRequest(
                                    context,
                                    collection.coverPhotoPath,
                                    380,
                                    380
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(AuroraDefaults.AlbumCorner),
                                color = activeTheme.surfaceVariant,
                                modifier = Modifier
                                    .width(164.dp)
                                    .height(206.dp)
                                    .clip(RoundedCornerShape(AuroraDefaults.AlbumCorner))
                                    .border(
                                        0.8.dp,
                                        activeTheme.borderStroke.copy(alpha = 0.6f),
                                        RoundedCornerShape(AuroraDefaults.AlbumCorner)
                                    )
                                    .clickable { selectedCollection = collection }
                                    .testTag("memory_card_${collection.id}")
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = thumb,
                                        contentDescription = collection.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(AuroraAmbientHeroGradient(activeTheme))
                                    )
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = collection.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${collection.photos.size} photos",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.8f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. People (automatic background discovery, no Pets, no controls or toggles)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memories_people_section"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            color = activeTheme.primaryAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenPeopleDirectory() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("memories_people_see_all")
                        )
                    }
                }

                // Subtle progress indicator shown only during initial background scanning
                AnimatedVisibility(
                    visible = faceIndexingState.isScanning && faceIndexingState.isInitialScan,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    LinearProgressIndicator(
                        progress = { faceIndexingState.progress },
                        color = activeTheme.primaryAccent,
                        trackColor = activeTheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = activeTheme.textSecondary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.testTag("memories_people_row")
                    ) {
                        items(visiblePeople, key = { it.id }) { person ->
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
                                    .width(76.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenPerson(person) }
                                    .padding(vertical = 4.dp)
                                    .testTag("memory_person_item_${person.id}")
                            ) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = person.name.ifBlank { "Person" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(activeTheme.surfaceVariant)
                                        .border(
                                            1.5.dp,
                                            activeTheme.borderStroke.copy(alpha = 0.7f),
                                            CircleShape
                                        )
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

        // 4. Keepsake Diary
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Keepsake Diary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = activeTheme.textPrimary
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = activeTheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, activeTheme.borderStroke, RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenDiary)
                        .testTag("open_memories_diary_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = activeTheme.primaryAccent.copy(alpha = 0.14f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.MenuBook,
                                        contentDescription = null,
                                        tint = activeTheme.primaryAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "Keepsake Diary",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activeTheme.textPrimary
                                )
                                Text(
                                    text = "${memories.size} entries",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = activeTheme.textSecondary
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Keepsake Diary",
                            tint = activeTheme.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryCollectionDetailView(
    activeTheme: CompleteUiThemeSpec,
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
                .padding(horizontal = 8.dp, vertical = 10.dp),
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
                    fontWeight = FontWeight.Bold,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = collection.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            }
        }

        val rows = remember(collection.photos) { collection.photos.chunked(3) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(rows) { rowPhotos ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    rowPhotos.forEach { photo ->
                        val thumb = remember(photo.id, photo.filePath) {
                            PhotoImageProcessor.buildThumbnailRequest(context, photo.filePath, 260, 260)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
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
                                    color = Color.Black.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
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
                                        .size(14.dp)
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
