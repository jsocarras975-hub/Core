package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class LiveTelemetrySnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val cpuUsagePercent: Float = 0f,
    val coreFrequenciesMhz: List<Int> = emptyList(),
    val coreMaxFrequenciesMhz: List<Int> = emptyList(),
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 1L,
    val ramUsagePercent: Float = 0f,
    val storageUsedGb: Float = 0f,
    val storageTotalGb: Float = 1f,
    val storageUsagePercent: Float = 0f,
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val thermalStatusLabel: String = "Nominal",
    val thermalStatusCode: Int = 0,
    val thermalHeadroom: Float? = null,
    val networkTransport: String = "Offline",
    val networkDownMbps: Int = 0,
    val networkUpMbps: Int = 0,
    val wifiRssiDbm: Int? = null,
    val wifiLinkSpeedMbps: Int? = null,
    val uptimeLabel: String = "0m"
)

@Immutable
data class BatteryTelemetry(
    val levelPercent: Int = 0,
    val isCharging: Boolean = false,
    val statusLabel: String = "Unknown",
    val plugTypeLabel: String = "Unplugged",
    val healthLabel: String = "Good",
    val technology: String = "Li-ion",
    val temperatureC: Float = 0f,
    val voltageMv: Int = 0,
    val currentMa: Float = 0f, // Positive when charging, negative when discharging
    val powerWatts: Float = 0f, // Positive when charging, negative when discharging
    val chargingSpeedTier: String = "Idle",
    val estimatedDischargeRatePercentPerHr: Float? = null,
    val designCapacityMah: Int? = null,
    val currentChargeMah: Int? = null,
    val estimatedCapacityHealthPercent: Int? = null,
    val cycleCount: Int? = null,
    val isLowPowerMode: Boolean = false
)

@Immutable
data class BatterySessionStats(
    val minTempC: Float = Float.MAX_VALUE,
    val maxTempC: Float = Float.MIN_VALUE,
    val peakChargeWatts: Float = 0f,
    val peakDischargeWatts: Float = 0f,
    val alertThresholdC: Float = 40.0f,
    val alertsEnabled: Boolean = true,
    val isAlertActive: Boolean = false,
    val alertHistory: List<ThermalAlertEvent> = emptyList()
)

@Immutable
data class ThermalAlertEvent(
    val timestampMs: Long,
    val temperatureC: Float,
    val thresholdC: Float,
    val statusNote: String
)

@Immutable
data class HealthScoreBreakdown(
    val overallScore: Int = 92,
    val statusLabel: String = "Optimal",
    val memoryScore: Int = 90,
    val thermalScore: Int = 95,
    val batteryScore: Int = 92,
    val storageScore: Int = 90,
    val diagnosticsScore: Int = 100
)

@Immutable
data class SpecRow(
    val label: String,
    val value: String,
    val accent: Boolean = false
)

@Immutable
data class SpecSection(
    val category: InspectCategory,
    val title: String,
    val subtitle: String,
    val rows: List<SpecRow>
)

enum class InspectCategory(val label: String) {
    SOC_SYSTEM("SoC & OS"),
    DISPLAY("Display"),
    CAMERA("Camera"),
    GPU_CODECS("GPU & Codecs"),
    BATTERY("Power"),
    NETWORK("Network")
}

@Immutable
data class CameraLensInfo(
    val cameraId: String,
    val facing: String,
    val megapixels: String,
    val maxResolution: String,
    val apertures: String,
    val focalLengths: String,
    val sensorSizeMm: String,
    val hardwareLevel: String,
    val supportsRaw: Boolean,
    val supportsOis: Boolean,
    val hasFlash: Boolean,
    val maxDigitalZoom: String
)

@Immutable
data class DeviceSpecProfile(
    val deviceName: String = "",
    val manufacturer: String = "",
    val model: String = "",
    val socSummary: String = "",
    val androidVersionLabel: String = "",
    val apiLevel: Int = 0,
    val cpuCores: Int = 0,
    val primaryAbi: String = "",
    val gpuRenderer: String = "",
    val displaySummary: String = "",
    val cameraLenses: List<CameraLensInfo> = emptyList(),
    val sections: List<SpecSection> = emptyList()
)

@Immutable
data class HardwareSensorInfo(
    val id: String,
    val name: String,
    val type: Int,
    val typeLabel: String,
    val vendor: String,
    val powerMa: Float,
    val maxRange: Float,
    val resolution: Float
)

@Immutable
data class SensorSample(
    val timestampNs: Long,
    val x: Float,
    val y: Float,
    val z: Float
)

enum class HardwareTestStatus {
    UNTESTED, PASSED, FAILED
}

enum class HardwareTestId(
    val title: String,
    val subtitle: String
) {
    DISPLAY("Display & Dead Pixels", "RGB, contrast & gradient uniformity check"),
    MULTITOUCH("Multi-Touch Matrix", "Simultaneous finger tracking & grid verify"),
    HAPTICS("Haptics & Vibration", "Tick, heavy pulse & harmonic wave check"),
    AUDIO("Stereo Audio Sweep", "Synthesized Left / Right PCM tone check"),
    ORIENTATION("Bubble Level & Compass", "Live accelerometer & magnetometer check"),
    TORCH("Camera Flash / Torch", "Hardware LED torch toggle verification")
}

@Immutable
data class HardwareTestItem(
    val id: HardwareTestId,
    val status: HardwareTestStatus = HardwareTestStatus.UNTESTED,
    val updatedAtMs: Long? = null
)

@Immutable
data class BenchmarkReferenceDevice(
    val name: String,
    val chipset: String,
    val singleCoreScore: Int,
    val multiCoreScore: Int,
    val memoryScore: Int,
    val isCurrentDevice: Boolean = false
) {
    val compositeScore: Int get() = ((singleCoreScore * 0.3f) + (multiCoreScore * 0.45f) + (memoryScore * 0.25f)).toInt()
}

@Immutable
data class BenchmarkRunResult(
    val id: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val singleCoreScore: Int,
    val multiCoreScore: Int,
    val memoryScore: Int,
    val memoryBandwidthMbSec: Float,
    val storageReadWriteMbSec: Float,
    val compositeScore: Int,
    val durationMs: Long,
    val startTempC: Float,
    val peakTempC: Float
)

sealed interface BenchmarkUiState {
    data object Idle : BenchmarkUiState
    data class Running(val stageLabel: String, val progress: Float) : BenchmarkUiState
    data class Completed(val result: BenchmarkRunResult) : BenchmarkUiState
}

@Immutable
data class AiOptimizationTip(
    val title: String,
    val detail: String,
    val category: String,
    val impact: String // High, Medium, Low
)

@Immutable
data class AiHealthReport(
    val overallVerdict: String,
    val headlineGrade: String,
    val batteryAnalysis: String,
    val thermalAnalysis: String,
    val performanceBottlenecks: String,
    val tips: List<AiOptimizationTip>,
    val generatedAtMs: Long = System.currentTimeMillis(),
    val modelUsed: String = "gemini-4-hydrogen"
)

sealed interface AiReportUiState {
    data object Idle : AiReportUiState
    data object Loading : AiReportUiState
    data class Success(val report: AiHealthReport) : AiReportUiState
    data class Error(val message: String) : AiReportUiState
}

@Immutable
data class AiChatMessage(
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

sealed interface AiChatStreamState {
    data object Idle : AiChatStreamState
    data object Loading : AiChatStreamState
    data class Streaming(val partialText: String) : AiChatStreamState
    data class Error(val message: String) : AiChatStreamState
}

@Immutable
data class SavedSnapshotSummary(
    val id: Long,
    val title: String,
    val timestampMs: Long,
    val healthScore: Int,
    val cpuUsagePercent: Float,
    val ramUsagePercent: Float,
    val batteryLevel: Int,
    val batteryTempC: Float,
    val payloadJson: String
)
