package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.os.StatFs

enum class DevicePerformanceTier(
    val label: String,
    val badge: String,
    val maxPreviewEdge: Int,
    val maxUpscalePixels: Long,
    val recommendedThreads: Int
) {
    BUDGET(
        label = "Budget • Lightweight Engine",
        badge = "LIGHTWEIGHT",
        maxPreviewEdge = 1024,
        maxUpscalePixels = 4_000_000L,
        recommendedThreads = 2
    ),
    MID_RANGE(
        label = "Mid-Range • Balanced AI",
        badge = "BALANCED",
        maxPreviewEdge = 1440,
        maxUpscalePixels = 8_500_000L,
        recommendedThreads = 4
    ),
    FLAGSHIP(
        label = "Flagship • Full Neural AI",
        badge = "FULL AI",
        maxPreviewEdge = 2048,
        maxUpscalePixels = 16_000_000L,
        recommendedThreads = 4
    )
}

data class DeviceAiCapabilities(
    val tier: DevicePerformanceTier,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val heapLimitMb: Long,
    val isLowRamDevice: Boolean,
    val cpuCores: Int,
    val primaryAbi: String,
    val supportsGpuAccelerator: Boolean,
    val isOnUnmeteredWifi: Boolean,
    val hasInternetConnection: Boolean,
    val activeNetworkSummary: String,
    val freeStorageMb: Long = 2048L,
    val isPowerSaveMode: Boolean = false,
    val isThermalThrottled: Boolean = false
) {
    fun canRunModelComfortably(minTier: DevicePerformanceTier, estimatedRamMb: Int): Boolean {
        val tierOk = tier.ordinal >= minTier.ordinal
        val memOk = !isLowRamDevice && availableRamMb >= (estimatedRamMb * 2L + 96L)
        return tierOk && memOk && !isThermalThrottled
    }

    fun shouldThrottleBackgroundAi(): Boolean {
        return isPowerSaveMode || isThermalThrottled || availableRamMb < 220L
    }

    fun hasStorageForModel(modelSizeBytes: Long): Boolean {
        val requiredMb = (modelSizeBytes / (1024L * 1024L)) + 64L
        return freeStorageMb >= requiredMb
    }
}

object DeviceCapabilityProfiler {

    fun classifyTier(
        totalRamMb: Long,
        isLowRamDevice: Boolean,
        cpuCores: Int
    ): DevicePerformanceTier {
        return when {
            isLowRamDevice || totalRamMb < 3600L || cpuCores <= 4 -> DevicePerformanceTier.BUDGET
            totalRamMb < 7200L || cpuCores < 6 -> DevicePerformanceTier.MID_RANGE
            else -> DevicePerformanceTier.FLAGSHIP
        }
    }

    fun profile(context: Context): DeviceAiCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1024L)
        val availableRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(256L)
        val isLowRam = am?.isLowRamDevice == true
        val heapLimitMb = (Runtime.getRuntime().maxMemory() / (1024L * 1024L)).coerceAtLeast(128L)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }

        val glesVersion = runCatching {
            am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
        }.getOrDefault(0)
        // OpenGL ES 3.0+ is required for stable LiteRT GPU shader acceleration
        val supportsGpu = glesVersion >= 0x30000 && !isLowRam && totalRamMb >= 3200L

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
        val isThermalThrottled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                (pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) >= PowerManager.THERMAL_STATUS_MODERATE
            }.getOrDefault(false)
        } else {
            false
        }

        val freeStorageMb = runCatching {
            val stat = StatFs(context.noBackupFilesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(2048L)

        val (hasNet, isUnmetered, netSummary) = inspectNetwork(context)
        val tier = classifyTier(totalRamMb, isLowRam, cpuCores)

        return DeviceAiCapabilities(
            tier = tier,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            heapLimitMb = heapLimitMb,
            isLowRamDevice = isLowRam,
            cpuCores = cpuCores,
            primaryAbi = primaryAbi,
            supportsGpuAccelerator = supportsGpu,
            isOnUnmeteredWifi = isUnmetered,
            hasInternetConnection = hasNet,
            activeNetworkSummary = netSummary,
            freeStorageMb = freeStorageMb,
            isPowerSaveMode = isPowerSave,
            isThermalThrottled = isThermalThrottled
        )
    }

    fun inspectNetwork(context: Context): Triple<Boolean, Boolean, String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return Triple(false, false, "Offline")
        val network = cm.activeNetwork ?: return Triple(false, false, "Offline")
        val caps = cm.getNetworkCapabilities(network) ?: return Triple(false, false, "Offline")
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val summary = when {
            !hasInternet -> "Offline"
            isUnmetered || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi (Unmetered)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data (Metered)"
            else -> "Connected"
        }
        return Triple(hasInternet, isUnmetered, summary)
    }

    fun hasMemoryHeadroom(context: Context, estimatedRamMb: Int): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.lowMemory) return false
        val availMb = info.availMem / (1024L * 1024L)
        return availMb >= (estimatedRamMb + 128L)
    }
}
