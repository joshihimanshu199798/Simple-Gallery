package com.example.ai

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

sealed interface ModelInstallState {
    data object NotDownloaded : ModelInstallState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ModelInstallState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class Paused(
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ModelInstallState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data object Verifying : ModelInstallState

    data class Ready(
        val localFilePath: String,
        val sha256: String,
        val sizeBytes: Long
    ) : ModelInstallState

    data class Error(val message: String) : ModelInstallState
}

/**
 * 100% Free Local AI Model Manager.
 * - Zero paid APIs, zero subscriptions, zero automatic mobile-data background downloads.
 * - Verifies SPDX commercial license, binary format header, and SHA-256 integrity.
 * - Supports HTTP Range Pause/Resume, Cancel, Delete, and existing-file cache reuse.
 */
object FreeModelManager {
    private const val PREFS_NAME = "simple_gallery_free_ai_prefs_v1"
    private const val KEY_WIFI_ONLY = "wifi_only_large_models"
    private const val MODEL_DIR_NAME = "free_ai_models"

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, AtomicBoolean>()

    private val _modelStates = MutableStateFlow<Map<String, ModelInstallState>>(emptyMap())
    val modelStates: StateFlow<Map<String, ModelInstallState>> = _modelStates.asStateFlow()

    private val _wifiOnlyForLargeModels = MutableStateFlow(true)
    val wifiOnlyForLargeModels: StateFlow<Boolean> = _wifiOnlyForLargeModels.asStateFlow()

    @Volatile
    private var initialized = false

    fun getModelsDirectory(context: Context): File {
        val dir = File(context.noBackupFilesDir, MODEL_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun refreshState(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _wifiOnlyForLargeModels.value = prefs.getBoolean(KEY_WIFI_ONLY, true)
        val dir = getModelsDirectory(appCtx)

        val next = LinkedHashMap<String, ModelInstallState>()
        FreeModelCatalog.MODELS.forEach { spec ->
            val currentActive = activeJobs[spec.id]?.isActive == true
            if (currentActive) {
                next[spec.id] = _modelStates.value[spec.id] ?: ModelInstallState.Downloading(0L, spec.sizeBytes)
                return@forEach
            }
            val finalFile = File(dir, spec.fileName)
            val partFile = File(dir, "${spec.fileName}.part")
            val shaFile = File(dir, "${spec.fileName}.sha256")
            next[spec.id] = when {
                finalFile.isFile && finalFile.length() > 1024L && isFormatHeaderValid(spec, finalFile) -> {
                    val savedHash = if (shaFile.isFile) shaFile.readText().trim() else ""
                    val expected = spec.expectedSha256
                    if (expected != null && savedHash.isNotBlank() && !expected.equals(savedHash, ignoreCase = true)) {
                        finalFile.delete()
                        shaFile.delete()
                        ModelInstallState.NotDownloaded
                    } else {
                        val resolvedHash = savedHash.ifBlank { computeSha256(finalFile) }
                        if (expected != null && !expected.equals(resolvedHash, ignoreCase = true)) {
                            finalFile.delete()
                            shaFile.delete()
                            ModelInstallState.NotDownloaded
                        } else {
                            if (!shaFile.isFile) shaFile.writeText(resolvedHash)
                            ModelInstallState.Ready(finalFile.absolutePath, resolvedHash, finalFile.length())
                        }
                    }
                }
                partFile.isFile && partFile.length() > 0L -> {
                    ModelInstallState.Paused(partFile.length(), spec.sizeBytes)
                }
                else -> ModelInstallState.NotDownloaded
            }
        }
        _modelStates.value = next
        initialized = true
    }

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            refreshState(context)
        }
    }

    fun setWifiOnlyForLargeModels(context: Context, enabled: Boolean) {
        _wifiOnlyForLargeModels.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WIFI_ONLY, enabled)
            .apply()
    }

    fun getReadyModelFile(context: Context, modelId: String): File? {
        ensureInitialized(context)
        val state = _modelStates.value[modelId] as? ModelInstallState.Ready ?: return null
        val f = File(state.localFilePath)
        return if (f.isFile && f.length() > 0L) f else null
    }

    fun pickBestInstalledModelForTool(
        context: Context,
        toolId: String,
        capabilities: DeviceAiCapabilities
    ): FreeAiModelSpec? {
        ensureInitialized(context)
        val candidates = FreeModelCatalog.modelsForTool(toolId)
            .filter { capabilities.canRunModelComfortably(it.minTier, it.estimatedRamMb) }
            .filter { getReadyModelFile(context, it.id) != null }
        // Prefer ONNX / multiclass higher accuracy when device has headroom, else lightweight LiteRT
        return candidates.maxByOrNull { it.minTier.ordinal * 1000L + it.sizeBytes }
    }

    fun totalInstalledBytes(context: Context): Long {
        ensureInitialized(context)
        return _modelStates.value.values
            .filterIsInstance<ModelInstallState.Ready>()
            .sumOf { it.sizeBytes }
    }

    fun startOrResumeDownload(
        context: Context,
        modelId: String,
        allowMeteredCellular: Boolean = false
    ) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        val spec = FreeModelCatalog.findById(modelId) ?: return

        // License verification before downloading anything
        if (!FreeModelCatalog.isLicensePermitted(spec.licenseSpdx)) {
            updateState(modelId, ModelInstallState.Error("Blocked: license '${spec.licenseSpdx}' is not verified free/commercial-safe."))
            return
        }

        // Do not redownload if already verified and present on disk
        if (getReadyModelFile(appCtx, modelId) != null) {
            return
        }

        if (activeJobs[modelId]?.isActive == true) {
            return
        }

        val (_, isUnmetered, _) = DeviceCapabilityProfiler.inspectNetwork(appCtx)
        if (_wifiOnlyForLargeModels.value && spec.isLargeDownload && !isUnmetered && !allowMeteredCellular) {
            updateState(
                modelId,
                ModelInstallState.Error("Wi-Fi guard active: connect to Wi-Fi or confirm Mobile Data to download ${spec.formattedSize}.")
            )
            return
        }

        val pauseFlag = AtomicBoolean(false)
        pauseFlags[modelId] = pauseFlag

        val job = managerScope.launch {
            try {
                downloadAndVerifyModel(appCtx, spec, pauseFlag)
            } catch (_: CancellationException) {
                val partFile = File(getModelsDirectory(appCtx), "${spec.fileName}.part")
                if (partFile.isFile && partFile.length() > 0L) {
                    updateState(modelId, ModelInstallState.Paused(partFile.length(), spec.sizeBytes))
                } else {
                    updateState(modelId, ModelInstallState.NotDownloaded)
                }
            } finally {
                activeJobs.remove(modelId)
            }
        }
        activeJobs[modelId] = job
    }

    fun pauseDownload(context: Context, modelId: String) {
        pauseFlags[modelId]?.set(true)
        activeJobs[modelId]?.cancel()
        val partFile = File(getModelsDirectory(context.applicationContext), "${FreeModelCatalog.findById(modelId)?.fileName ?: return}.part")
        val spec = FreeModelCatalog.findById(modelId) ?: return
        if (partFile.isFile && partFile.length() > 0L) {
            updateState(modelId, ModelInstallState.Paused(partFile.length(), spec.sizeBytes))
        }
    }

    fun deleteModel(context: Context, modelId: String) {
        val appCtx = context.applicationContext
        pauseFlags[modelId]?.set(true)
        activeJobs[modelId]?.cancel()
        val spec = FreeModelCatalog.findById(modelId) ?: return
        val dir = getModelsDirectory(appCtx)
        File(dir, spec.fileName).delete()
        File(dir, "${spec.fileName}.part").delete()
        File(dir, "${spec.fileName}.sha256").delete()
        // Remove any XNNPACK packed cache associated with this model
        appCtx.codeCacheDir.listFiles()?.forEach { cacheFile ->
            if (cacheFile.name.startsWith("${spec.id}-") && cacheFile.name.endsWith(".xnnpack_cache")) {
                cacheFile.delete()
            }
        }
        updateState(modelId, ModelInstallState.NotDownloaded)
    }

    private suspend fun downloadAndVerifyModel(
        context: Context,
        spec: FreeAiModelSpec,
        pauseFlag: AtomicBoolean
    ) = withContext(Dispatchers.IO) {
        val dir = getModelsDirectory(context)
        val finalFile = File(dir, spec.fileName)
        val partFile = File(dir, "${spec.fileName}.part")
        val shaFile = File(dir, "${spec.fileName}.sha256")

        var existingBytes = if (partFile.isFile) partFile.length() else 0L
        updateState(spec.id, ModelInstallState.Downloading(existingBytes, spec.sizeBytes))

        val connection = (URL(spec.downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SimpleGallery-Android/1.0")
            if (existingBytes > 0L) {
                setRequestProperty("Range", "bytes=$existingBytes-")
            }
        }

        try {
            val code = connection.responseCode
            val appendMode: Boolean
            val expectedTotal: Long

            when (code) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    appendMode = true
                    val remaining = connection.contentLengthLongCompat()
                    expectedTotal = if (remaining > 0L) existingBytes + remaining else spec.sizeBytes
                }
                HttpURLConnection.HTTP_OK -> {
                    appendMode = false
                    existingBytes = 0L
                    if (partFile.exists()) partFile.delete()
                    val full = connection.contentLengthLongCompat()
                    expectedTotal = if (full > 0L) full else spec.sizeBytes
                }
                416 -> {
                    // Range already complete
                    appendMode = false
                    expectedTotal = existingBytes.coerceAtLeast(spec.sizeBytes)
                    verifyAndPromote(spec, partFile, finalFile, shaFile)
                    return@withContext
                }
                else -> {
                    updateState(spec.id, ModelInstallState.Error("Download failed (HTTP $code). Check internet connection."))
                    return@withContext
                }
            }

            connection.inputStream.use { input ->
                FileOutputStream(partFile, appendMode).use { output ->
                    val buf = ByteArray(32 * 1024)
                    var downloaded = existingBytes
                    var lastReportTime = System.currentTimeMillis()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (pauseFlag.get()) {
                            updateState(spec.id, ModelInstallState.Paused(downloaded, expectedTotal))
                            return@withContext
                        }
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportTime >= 150L) {
                            lastReportTime = now
                            updateState(spec.id, ModelInstallState.Downloading(downloaded, expectedTotal))
                        }
                    }
                    output.flush()
                }
            }

            if (pauseFlag.get()) {
                updateState(spec.id, ModelInstallState.Paused(partFile.length(), expectedTotal))
                return@withContext
            }

            verifyAndPromote(spec, partFile, finalFile, shaFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (partFile.isFile && partFile.length() > 0L) {
                updateState(spec.id, ModelInstallState.Paused(partFile.length(), spec.sizeBytes))
            } else {
                updateState(spec.id, ModelInstallState.Error(e.localizedMessage ?: "Download interrupted."))
            }
        } finally {
            connection.disconnect()
        }
    }

    internal fun verifyAndPromote(
        spec: FreeAiModelSpec,
        partFile: File,
        finalFile: File,
        shaFile: File
    ): ModelInstallState {
        updateState(spec.id, ModelInstallState.Verifying)
        if (!FreeModelCatalog.isLicensePermitted(spec.licenseSpdx)) {
            partFile.delete()
            return ModelInstallState.Error("Disallowed license '${spec.licenseSpdx}'.").also {
                updateState(spec.id, it)
            }
        }
        if (!partFile.isFile || partFile.length() < 1024L) {
            partFile.delete()
            return ModelInstallState.Error("Downloaded file is empty or incomplete.").also {
                updateState(spec.id, it)
            }
        }
        if (!isFormatHeaderValid(spec, partFile)) {
            partFile.delete()
            return ModelInstallState.Error("Invalid ${spec.framework.label} binary format header.").also {
                updateState(spec.id, it)
            }
        }
        val actualHash = computeSha256(partFile)
        val pinned = spec.expectedSha256
        if (pinned != null && !pinned.equals(actualHash, ignoreCase = true)) {
            partFile.delete()
            return ModelInstallState.Error("SHA-256 checksum mismatch! Corrupt file removed.").also {
                updateState(spec.id, it)
            }
        }
        if (finalFile.exists()) finalFile.delete()
        check(partFile.renameTo(finalFile)) { "Failed to move verified model into local storage." }
        shaFile.writeText(actualHash)
        val ready = ModelInstallState.Ready(
            localFilePath = finalFile.absolutePath,
            sha256 = actualHash,
            sizeBytes = finalFile.length()
        )
        updateState(spec.id, ready)
        return ready
    }

    fun isFormatHeaderValid(spec: FreeAiModelSpec, file: File): Boolean {
        if (!file.isFile || file.length() < 64L) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(16)
                val read = raf.read(header)
                if (read < 8) return false
                when (spec.framework) {
                    AiRuntimeFramework.LITERT -> {
                        // FlatBuffer TFLite file identifier at offset 4..7 is "TFL3"
                        header[4] == 'T'.code.toByte() &&
                            header[5] == 'F'.code.toByte() &&
                            header[6] == 'L'.code.toByte() &&
                            header[7] == '3'.code.toByte()
                    }
                    AiRuntimeFramework.ONNX_RUNTIME -> {
                        // Reject HTML error pages mistakenly returned with HTTP 200
                        val headStr = String(header, Charsets.US_ASCII).lowercase()
                        !headStr.startsWith("<!doc") && !headStr.startsWith("<html")
                    }
                    AiRuntimeFramework.BUILTIN_CV -> true
                }
            }
        }.getOrDefault(false)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun HttpURLConnection.contentLengthLongCompat(): Long {
        val raw = getHeaderField("Content-Length")?.trim()?.toLongOrNull()
        return raw ?: contentLength.toLong()
    }

    private fun updateState(modelId: String, state: ModelInstallState) {
        val mutable = _modelStates.value.toMutableMap()
        mutable[modelId] = state
        _modelStates.value = mutable
    }
}
