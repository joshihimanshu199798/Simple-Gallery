package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.components.AuroraAmbientHeroGradient
import com.example.ui.components.AuroraDefaults
import com.example.ui.components.AuroraEmptyState
import com.example.ui.theme.CompleteUiThemeSpec

@Composable
fun MemoriesTabScreen(
    activeTheme: CompleteUiThemeSpec,
    collections: List<MemoryCollection>,
    allPhotos: List<PhotoEntity>,
    persons: List<PersonClusterEntity>,
    faceTags: List<PhotoFaceTagEntity>,
    memories: List<MemoryEntryEntity>,
    milestones: List<MilestoneReminderEntity>,
    faceClusteringEnabled: Boolean,
    onToggleFaceClustering: () -> Unit,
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
    val heroCollection = collections.firstOrNull {
        it.kind == MemoryCollectionKind.ON_THIS_DAY || it.kind == MemoryCollectionKind.THIS_WEEK
    } ?: collections.firstOrNull()
    val secondaryCollections = collections.filter { it.id != heroCollection?.id }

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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Editorial Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Memories",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = activeTheme.textPrimary
                )
                Text(
                    text = if (collections.isNotEmpty()) {
                        "${collections.size} curated collection${if (collections.size == 1) "" else "s"} from your real photo timeline"
                    } else {
                        "Your timeline stories appear automatically as photos are added"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = activeTheme.textSecondary
                )
            }
        }

        // Hero Highlight Story
        if (heroCollection != null) {
            item {
                val heroModel = remember(heroCollection.coverPhotoPath) {
                    PhotoImageProcessor.buildThumbnailRequest(context, heroCollection.coverPhotoPath, 720, 720)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { selectedCollection = heroCollection }
                        .testTag("memory_hero_card")
                ) {
                    AsyncImage(
                        model = heroModel,
                        contentDescription = heroCollection.title,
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
                                imageVector = if (heroCollection.kind == MemoryCollectionKind.ON_THIS_DAY)
                                    Icons.Default.History else Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = activeTheme.onPrimaryAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = heroCollection.kind.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = activeTheme.onPrimaryAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp)
                    ) {
                        Text(
                            text = heroCollection.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = heroCollection.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
            }
        } else {
            item {
                AuroraEmptyState(
                    icon = Icons.Default.CalendarMonth,
                    title = "No Memories Yet",
                    subtitle = "Allow photo access or capture moments to automatically group On This Day, This Week, Monthly Memories, and Yearly Recaps.",
                    activeTheme = activeTheme
                )
            }
        }

        // Curated Collections Row (On This Day / This Week / Monthly / Yearly / Travel)
        if (secondaryCollections.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Curated Collections",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = activeTheme.textPrimary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(secondaryCollections, key = { it.id }) { collection ->
                            val thumb = remember(collection.coverPhotoPath) {
                                PhotoImageProcessor.buildThumbnailRequest(context, collection.coverPhotoPath, 380, 380)
                            }
                            Surface(
                                shape = RoundedCornerShape(AuroraDefaults.AlbumCorner),
                                color = activeTheme.surfaceVariant,
                                modifier = Modifier
                                    .width(168.dp)
                                    .height(206.dp)
                                    .clip(RoundedCornerShape(AuroraDefaults.AlbumCorner))
                                    .border(0.8.dp, activeTheme.borderStroke.copy(alpha = 0.7f), RoundedCornerShape(AuroraDefaults.AlbumCorner))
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
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFF100E16).copy(alpha = 0.56f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = "${collection.photos.size}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(12.dp),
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
                                            text = collection.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // People & Pets Section (explicit opt-in)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = activeTheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, activeTheme.borderStroke, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (faceClusteringEnabled) Icons.Default.Face else Icons.Default.Lock,
                                contentDescription = null,
                                tint = activeTheme.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "People & Pets",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = activeTheme.textPrimary
                            )
                        }
                        if (faceClusteringEnabled) {
                            Text(
                                text = "View all",
                                style = MaterialTheme.typography.labelLarge,
                                color = activeTheme.primaryAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenPeopleDirectory() }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!faceClusteringEnabled) {
                        Text(
                            text = "On-device face grouping is paused. Enable it to browse People & Growth Timelines privately on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = activeTheme.textSecondary
                        )
                        OutlinedButton(
                            onClick = onToggleFaceClustering,
                            modifier = Modifier.testTag("enable_face_clustering_button")
                        ) {
                            Text("Enable On-Device Grouping")
                        }
                    } else if (persons.isEmpty()) {
                        Text(
                            text = "No people or pets grouped yet. Tap View all to manage groups or add growth timelines.",
                            style = MaterialTheme.typography.bodySmall,
                            color = activeTheme.textSecondary
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(persons, key = { it.id }) { person ->
                                val avatar = remember(person.avatarPhotoPath) {
                                    PhotoImageProcessor.buildThumbnailRequest(context, person.avatarPhotoPath, 160, 160)
                                }
                                val count = remember(faceTags, person.id) {
                                    faceTags.count { it.personId == person.id }
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(72.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenPerson(person) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    AsyncImage(
                                        model = avatar,
                                        contentDescription = person.name.ifBlank { "Unnamed" },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .border(2.dp, activeTheme.primaryAccent.copy(alpha = 0.5f), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = person.name.ifBlank { "Unnamed" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = activeTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
        }

        // Keepsake Diary & Time Capsules Entry Card
        item {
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
                                text = "Keepsake Diary & Time Capsules",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = activeTheme.textPrimary
                            )
                            Text(
                                text = "${memories.size} journal entries • ${milestones.size} milestones",
                                style = MaterialTheme.typography.bodySmall,
                                color = activeTheme.textSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open diary",
                        tint = activeTheme.textSecondary
                    )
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
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(rows) { rowPhotos ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowPhotos.forEach { photo ->
                        val thumb = remember(photo.id, photo.filePath) {
                            PhotoImageProcessor.buildThumbnailRequest(context, photo.filePath, 260, 260)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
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
