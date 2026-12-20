package com.example.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.formatBytes
import com.example.ui.theme.CompleteUiThemeSpec

/**
 * 100% Free Local AI Model Manager Sheet.
 * - Shows automatic device capability tier (Budget / Mid-Range / Flagship), RAM, CPU & GPU status.
 * - Displays open-source SPDX license, exact size, checksum status & Wi-Fi protection.
 * - Supports Download, Pause, Resume (HTTP Range), and Delete with zero cloud fees or accounts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiModelManagerSheet(
    activeTheme: CompleteUiThemeSpec,
    highlightToolId: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        FreeModelManager.ensureInitialized(context)
    }

    val modelStates by FreeModelManager.modelStates.collectAsStateWithLifecycle()
    val wifiOnly by FreeModelManager.wifiOnlyForLargeModels.collectAsStateWithLifecycle()
    val capabilities = remember(modelStates) { DeviceCapabilityProfiler.profile(context) }
    val totalInstalledBytes = remember(modelStates) { FreeModelManager.totalInstalledBytes(context) }

    var pendingMeteredSpec by remember { mutableStateOf<FreeAiModelSpec?>(null) }

    val orderedModels = remember(highlightToolId) {
        if (highlightToolId == null) {
            FreeModelCatalog.MODELS
        } else {
            val matching = FreeModelCatalog.MODELS.filter { highlightToolId in it.supportedToolIds }
            val others = FreeModelCatalog.MODELS.filterNot { highlightToolId in it.supportedToolIds }
            matching + others
        }
    }

    fun requestModelDownload(spec: FreeAiModelSpec) {
        val (_, isUnmetered, _) = DeviceCapabilityProfiler.inspectNetwork(context)
        if (wifiOnly && spec.isLargeDownload && !isUnmetered) {
            pendingMeteredSpec = spec
        } else {
            FreeModelManager.startOrResumeDownload(context, spec.id, allowMeteredCellular = !wifiOnly)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = activeTheme.surface,
        contentColor = activeTheme.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .testTag("ai_model_manager_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Free On-Device AI Models",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = activeTheme.textPrimary
                    )
                    Text(
                        text = "100% Free • Apache-2.0 & BSD-3 • Zero Subscriptions",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeTheme.primaryAccent
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ai_model_manager_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close model manager",
                        tint = activeTheme.textSecondary
                    )
                }
            }

            // Device Capability Profile Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = activeTheme.backgroundSecondary,
                border = BorderStroke(1.dp, activeTheme.borderStroke),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_capability_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = activeTheme.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = capabilities.tier.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = activeTheme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = activeTheme.primaryAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = capabilities.tier.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = activeTheme.primaryAccent,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = "RAM: ${capabilities.totalRamMb} MB total (${capabilities.availableRamMb} MB free) • " +
                            "${capabilities.cpuCores} CPU cores • " +
                            if (capabilities.supportsGpuAccelerator) "GLES 3.0 GPU Ready" else "XNNPACK CPU Mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeTheme.textSecondary
                    )

                    Text(
                        text = "Network: ${capabilities.activeNetworkSummary} • Local AI Storage: ${formatBytes(totalInstalledBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeTheme.textSecondary
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = activeTheme.primaryAccent.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = activeTheme.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "All 15 AI tools work immediately without downloads via built-in offline engines. Optional open-source neural packs boost accuracy on-device with SHA-256 verification.",
                                style = MaterialTheme.typography.labelSmall,
                                color = activeTheme.textPrimary
                            )
                        }
                    }
                }
            }

            // Wi-Fi Only Guard Toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = activeTheme.backgroundSecondary,
                border = BorderStroke(1.dp, activeTheme.borderStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = activeTheme.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Wi-Fi Only for Large Models",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = activeTheme.textPrimary
                            )
                            Text(
                                text = "Prevents accidental mobile-data charges on packs ≥ 3 MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = activeTheme.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = { FreeModelManager.setWifiOnlyForLargeModels(context, it) },
                        modifier = Modifier.testTag("ai_model_wifi_only_switch")
                    )
                }
            }

            // Model Catalog Rows
            orderedModels.forEach { spec ->
                val installState = modelStates[spec.id] ?: ModelInstallState.NotDownloaded
                val isHighlighted = highlightToolId != null && highlightToolId in spec.supportedToolIds
                val tierCompatible = capabilities.canRunModelComfortably(spec.minTier, spec.estimatedRamMb)

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = activeTheme.backgroundSecondary,
                    border = BorderStroke(
                        1.dp,
                        if (isHighlighted) activeTheme.primaryAccent else activeTheme.borderStroke
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("model_card_${spec.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = spec.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = activeTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (installState is ModelInstallState.Ready) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Verified installed",
                                            tint = Color(0xFF22C55E),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${spec.framework.label} • ${spec.formattedSize} • ${spec.licenseSpdx} • FREE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = activeTheme.primaryAccent
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = activeTheme.surfaceVariant
                            ) {
                                Text(
                                    text = spec.minTier.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = activeTheme.textSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = spec.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = activeTheme.textSecondary
                        )

                        if (!tierCompatible && installState !is ModelInstallState.Ready) {
                            Text(
                                text = "Heavy pack for current RAM (${spec.estimatedRamMb} MB estimated). Built-in offline fallback runs safely instead.",
                                style = MaterialTheme.typography.labelSmall,
                                color = activeTheme.textSecondary
                            )
                        }

                        when (installState) {
                            is ModelInstallState.Downloading -> {
                                val pct = (installState.progress * 100).toInt()
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { installState.progress },
                                        color = activeTheme.primaryAccent,
                                        trackColor = activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                    )
                                    Text(
                                        text = "Downloading ${formatBytes(installState.bytesDownloaded)} / ${formatBytes(installState.totalBytes)} ($pct%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.textSecondary
                                    )
                                }
                            }
                            is ModelInstallState.Paused -> {
                                val pct = (installState.progress * 100).toInt()
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { installState.progress },
                                        color = activeTheme.secondaryAccent,
                                        trackColor = activeTheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                    )
                                    Text(
                                        text = "Paused at ${formatBytes(installState.bytesDownloaded)} ($pct%) • Resume anytime",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.textSecondary
                                    )
                                }
                            }
                            ModelInstallState.Verifying -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = activeTheme.primaryAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Verifying SHA-256 checksum & SPDX license...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeTheme.primaryAccent
                                    )
                                }
                            }
                            is ModelInstallState.Ready -> {
                                Text(
                                    text = "Installed offline (${formatBytes(installState.sizeBytes)}) • SHA-256 ${installState.sha256.take(12)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF22C55E)
                                )
                            }
                            is ModelInstallState.Error -> {
                                Text(
                                    text = installState.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            ModelInstallState.NotDownloaded -> Unit
                        }

                        // Action Buttons (>= 48.dp touch targets)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (installState) {
                                ModelInstallState.NotDownloaded, is ModelInstallState.Error -> {
                                    Button(
                                        onClick = { requestModelDownload(spec) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = activeTheme.primaryAccent,
                                            contentColor = activeTheme.onPrimaryAccent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("model_action_btn_${spec.id}")
                                    ) {
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Download Free (${spec.formattedSize})",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                is ModelInstallState.Downloading -> {
                                    OutlinedButton(
                                        onClick = { FreeModelManager.pauseDownload(context, spec.id) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("model_action_btn_${spec.id}")
                                    ) {
                                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pause")
                                    }
                                    IconButton(
                                        onClick = { FreeModelManager.deleteModel(context, spec.id) },
                                        modifier = Modifier.testTag("model_delete_btn_${spec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Cancel and delete partial download",
                                            tint = activeTheme.textSecondary
                                        )
                                    }
                                }
                                is ModelInstallState.Paused -> {
                                    Button(
                                        onClick = { requestModelDownload(spec) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = activeTheme.primaryAccent,
                                            contentColor = activeTheme.onPrimaryAccent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("model_action_btn_${spec.id}")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Resume")
                                    }
                                    IconButton(
                                        onClick = { FreeModelManager.deleteModel(context, spec.id) },
                                        modifier = Modifier.testTag("model_delete_btn_${spec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete partial download",
                                            tint = activeTheme.textSecondary
                                        )
                                    }
                                }
                                ModelInstallState.Verifying -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .background(activeTheme.surfaceVariant, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Verifying checksum...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = activeTheme.textSecondary
                                        )
                                    }
                                }
                                is ModelInstallState.Ready -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF22C55E).copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = Color(0xFF22C55E),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Verified Ready Offline",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFF22C55E)
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { FreeModelManager.deleteModel(context, spec.id) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("model_delete_btn_${spec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete model ${spec.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val meteredCandidate = pendingMeteredSpec
    if (meteredCandidate != null) {
        AlertDialog(
            onDismissRequest = { pendingMeteredSpec = null },
            containerColor = activeTheme.surface,
            title = {
                Text(
                    text = "Mobile Data Download Confirmation",
                    fontWeight = FontWeight.Bold,
                    color = activeTheme.textPrimary
                )
            },
            text = {
                Text(
                    text = "You are currently on Mobile Data. '${meteredCandidate.name}' is ${meteredCandidate.formattedSize} (${meteredCandidate.licenseSpdx} • 100% Free). Would you like to download now or wait for Wi-Fi?",
                    color = activeTheme.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        FreeModelManager.startOrResumeDownload(
                            context = context,
                            modelId = meteredCandidate.id,
                            allowMeteredCellular = true
                        )
                        pendingMeteredSpec = null
                    }
                ) {
                    Text("Download on Mobile Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMeteredSpec = null }) {
                    Text("Wait for Wi-Fi", color = activeTheme.textSecondary)
                }
            }
        )
    }
}
