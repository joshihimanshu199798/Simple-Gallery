package com.example.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.CreativeProjectEntity
import com.example.data.CreativeProjectTypes
import com.example.data.PhotoEntity
import com.example.data.PhotoImageProcessor
import com.example.ui.theme.CompleteUiThemeSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CreationsFilter(val label: String) {
    ALL("All"),
    AI("AI Creations"),
    EDITS("Edits"),
    DESIGNS("Designs"),
    COLLAGES("Collages"),
    BATCH("Batch"),
    PRESETS("Presets")
}

/**
 * Studio 2.0 — My Creations Screen.
 * Persisted via Room v6 (`creative_projects`) + StudioPreferenceStore custom presets.
 * Supports Resume/Open, Rename, Duplicate, Delete, Compare with Original, and Share.
 */
@Composable
fun MyCreationsScreen(
    projects: List<CreativeProjectEntity>,
    photos: List<PhotoEntity>,
    activeTheme: CompleteUiThemeSpec,
    onOpenProjectOutput: (CreativeProjectEntity) -> Unit,
    onResumeProject: ((CreativeProjectEntity) -> Unit)? = null,
    onRenameProject: (Long, String) -> Unit,
    onDuplicateProject: (CreativeProjectEntity) -> Unit,
    onDeleteProject: (Long) -> Unit,
    onShareOutputPath: (String) -> Unit,
    onStartCreating: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(CreationsFilter.ALL) }
    var renameTarget by remember { mutableStateOf<CreativeProjectEntity?>(null) }
    var compareTarget by remember { mutableStateOf<CreativeProjectEntity?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<CreativeProjectEntity?>(null) }
    var customRecipes by remember { mutableStateOf(StudioPreferenceStore.loadUserRecipes(context)) }
    val dateFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }

    BackHandler { onBack() }

    val filteredProjects = remember(projects, activeFilter) {
        when (activeFilter) {
            CreationsFilter.ALL -> projects
            CreationsFilter.AI -> projects.filter { it.type == CreativeProjectTypes.AI }
            CreationsFilter.EDITS -> projects.filter { it.type == CreativeProjectTypes.EDIT }
            CreationsFilter.DESIGNS -> projects.filter { it.type == CreativeProjectTypes.DESIGN }
            CreationsFilter.COLLAGES -> projects.filter { it.type == CreativeProjectTypes.COLLAGE }
            CreationsFilter.BATCH -> projects.filter { it.type == CreativeProjectTypes.BATCH }
            CreationsFilter.PRESETS -> emptyList()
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("my_creations_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = activeTheme.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "My Creations",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = activeTheme.textPrimary
                )
                Text(
                    text = "${projects.size} saved projects & ${customRecipes.size} presets",
                    style = MaterialTheme.typography.labelSmall,
                    color = activeTheme.textSecondary
                )
            }
        }

        // Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            items(CreationsFilter.entries) { filter ->
                val selected = activeFilter == filter
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) activeTheme.primaryAccent else activeTheme.surface,
                    border = BorderStroke(1.dp, if (selected) activeTheme.primaryAccent else activeTheme.borderStroke),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { activeFilter = filter }
                ) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) activeTheme.onPrimaryAccent else activeTheme.textPrimary
                        )
                    }
                }
            }
        }

        if (activeFilter == CreationsFilter.PRESETS) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(customRecipes, key = { it.id }) { recipe ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = recipe.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = activeTheme.textPrimary
                                )
                                Text(
                                    text = "EV ${recipe.exposure} • Contrast ${String.format(Locale.US, "%.2f", recipe.contrast)} • Sat ${String.format(Locale.US, "%.2f", recipe.saturation)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeTheme.textSecondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    customRecipes = StudioPreferenceStore.deleteUserRecipe(context, recipe.id)
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Preset", tint = activeTheme.textSecondary)
                            }
                        }
                    }
                }
            }
        } else if (filteredProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Collections,
                        contentDescription = null,
                        tint = activeTheme.primaryAccent,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No saved creations yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = activeTheme.textPrimary
                    )
                    Text(
                        text = "Every photo edit, AI creation, collage, or design you export is organized here automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeTheme.textSecondary
                    )
                    Button(
                        onClick = onStartCreating,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open AI Magic")
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredProjects, key = { it.id }) { project ->
                    val displayPath = project.outputPhotoPath.ifBlank { project.sourcePhotoPath }
                    val thumbReq = remember(project.id, displayPath) {
                        PhotoImageProcessor.buildThumbnailRequest(context, displayPath, 300, 300)
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = activeTheme.surface,
                        border = BorderStroke(1.dp, activeTheme.borderStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onOpenProjectOutput(project) }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = thumbReq,
                                    contentDescription = project.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = project.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${project.toolName.ifBlank { project.type }} • ${project.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.primaryAccent
                                    )
                                    Text(
                                        text = dateFmt.format(Date(project.updatedAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.textSecondary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (onResumeProject != null && project.sourcePhotoPath.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = { onResumeProject(project) },
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("my_creations_resume_${project.id}")
                                        ) {
                                            Text("Resume", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { compareTarget = project },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        enabled = project.outputPhotoPath.isNotBlank() && project.sourcePhotoPath.isNotBlank(),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Compare", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Row {
                                    IconButton(onClick = { renameTarget = project }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Rename", tint = activeTheme.textPrimary)
                                    }
                                    IconButton(onClick = { onDuplicateProject(project) }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", tint = activeTheme.textPrimary)
                                    }
                                    IconButton(onClick = { onShareOutputPath(displayPath) }) {
                                        Icon(Icons.Default.Share, contentDescription = "Share", tint = activeTheme.textPrimary)
                                    }
                                    IconButton(
                                        onClick = { deleteConfirmTarget = project },
                                        modifier = Modifier.testTag("my_creations_delete_${project.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = activeTheme.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = activeTheme.surface,
            title = { Text("Rename Creation", color = activeTheme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameProject(target.id, text)
                        renameTarget = null
                    },
                    enabled = text.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = activeTheme.textSecondary)
                }
            }
        )
    }

    compareTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { compareTarget = null },
            containerColor = activeTheme.surface,
            title = { Text("Before & After", color = activeTheme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = target.sourcePhotoPath,
                            contentDescription = "Original",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.8f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Original", style = MaterialTheme.typography.labelSmall, color = activeTheme.textSecondary)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = target.outputPhotoPath,
                            contentDescription = "Edited",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.8f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Creation", style = MaterialTheme.typography.labelSmall, color = activeTheme.primaryAccent)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { compareTarget = null }) {
                    Text("Done")
                }
            }
        )
    }

    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            containerColor = activeTheme.surface,
            title = {
                Text(
                    text = "Delete Creation?",
                    color = activeTheme.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Remove \"${target.title}\" from your My Creations project list? Saved gallery copies will remain intact.",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeTheme.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(target.id)
                        deleteConfirmTarget = null
                    },
                    modifier = Modifier.testTag("my_creations_confirm_delete_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text("Cancel", color = activeTheme.textSecondary)
                }
            }
        )
    }
}
