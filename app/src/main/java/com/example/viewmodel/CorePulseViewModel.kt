package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiHealthService
import com.example.data.local.CorePulseDatabase
import com.example.data.local.SpecExporter
import com.example.data.local.VaultRepository
import com.example.data.model.AiChatMessage
import com.example.data.model.AiChatStreamState
import com.example.data.model.AiReportUiState
import com.example.data.model.BatterySessionStats
import com.example.data.model.BenchmarkReferenceDevice
import com.example.data.model.BenchmarkRunResult
import com.example.data.model.BenchmarkUiState
import com.example.data.model.DeviceSpecProfile
import com.example.data.model.HardwareSensorInfo
import com.example.data.model.HardwareTestId
import com.example.data.model.HardwareTestItem
import com.example.data.model.HardwareTestStatus
import com.example.data.model.HealthScoreBreakdown
import com.example.data.model.LiveTelemetrySnapshot
import com.example.data.model.SavedSnapshotSummary
import com.example.data.model.SensorSample
import com.example.data.model.ThermalAlertEvent
import com.example.data.probe.DeviceTelemetryProbe
import com.example.data.probe.HardwareLabEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "CorePulseViewModel"
private const val RING_BUFFER_SIZE = 48
private const val PREFS_NAME = "corepulse_prefs"
private const val KEY_TEMP_THRESHOLD = "battery_temp_alert_c"
private const val KEY_TEMP_ALERTS_ENABLED = "battery_temp_alerts_enabled"

class CorePulseViewModel(application: Application) : AndroidViewModel(application) {

    private val probe = DeviceTelemetryProbe(application)
    private val labEngine = HardwareLabEngine(application)
    private val repository = VaultRepository(CorePulseDatabase.getInstance(application).dao())
    private val aiService = AiHealthService()
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _liveTelemetry = MutableStateFlow(LiveTelemetrySnapshot())
    val liveTelemetry: StateFlow<LiveTelemetrySnapshot> = _liveTelemetry.asStateFlow()

    private val _cpuHistory = MutableStateFlow<List<Float>>(emptyList())
    val cpuHistory: StateFlow<List<Float>> = _cpuHistory.asStateFlow()

    private val _ramHistory = MutableStateFlow<List<Float>>(emptyList())
    val ramHistory: StateFlow<List<Float>> = _ramHistory.asStateFlow()

    private val _powerHistory = MutableStateFlow<List<Float>>(emptyList())
    val powerHistory: StateFlow<List<Float>> = _powerHistory.asStateFlow()

    private val _tempHistory = MutableStateFlow<List<Float>>(emptyList())
    val tempHistory: StateFlow<List<Float>> = _tempHistory.asStateFlow()

    private val _batteryStats = MutableStateFlow(
        BatterySessionStats(
            alertThresholdC = prefs.getFloat(KEY_TEMP_THRESHOLD, 40.0f),
            alertsEnabled = prefs.getBoolean(KEY_TEMP_ALERTS_ENABLED, true)
        )
    )
    val batteryStats: StateFlow<BatterySessionStats> = _batteryStats.asStateFlow()

    private val _deviceProfile = MutableStateFlow(DeviceSpecProfile())
    val deviceProfile: StateFlow<DeviceSpecProfile> = _deviceProfile.asStateFlow()

    private val _sensors = MutableStateFlow<List<HardwareSensorInfo>>(emptyList())
    val sensors: StateFlow<List<HardwareSensorInfo>> = _sensors.asStateFlow()

    private val _selectedSensor = MutableStateFlow<HardwareSensorInfo?>(null)
    val selectedSensor: StateFlow<HardwareSensorInfo?> = _selectedSensor.asStateFlow()

    private val _sensorSamples = MutableStateFlow<List<SensorSample>>(emptyList())
    val sensorSamples: StateFlow<List<SensorSample>> = _sensorSamples.asStateFlow()

    private var sensorJob: Job? = null

    val hardwareTests: StateFlow<List<HardwareTestItem>> = repository.hardwareTests
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = HardwareTestId.entries.map { HardwareTestItem(it) }
        )

    val savedSnapshots: StateFlow<List<SavedSnapshotSummary>> = repository.snapshots
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val benchmarkHistory: StateFlow<List<BenchmarkRunResult>> = repository.benchmarks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _benchmarkState = MutableStateFlow<BenchmarkUiState>(BenchmarkUiState.Idle)
    val benchmarkState: StateFlow<BenchmarkUiState> = _benchmarkState.asStateFlow()

    val healthScore: StateFlow<HealthScoreBreakdown> = combine(
        _liveTelemetry,
        hardwareTests
    ) { live, tests ->
        computeHealthScore(live, tests)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HealthScoreBreakdown()
    )

    val comparisonDevices: StateFlow<List<BenchmarkReferenceDevice>> = combine(
        benchmarkHistory,
        _benchmarkState,
        _deviceProfile
    ) { history, benchState, profile ->
        val latest = (benchState as? BenchmarkUiState.Completed)?.result ?: history.firstOrNull()
        val list = labEngine.popularReferenceDevices.toMutableList()
        if (latest != null) {
            list.add(
                BenchmarkReferenceDevice(
                    name = "${profile.model.ifBlank { "This Device" }} (You)",
                    chipset = profile.socSummary.ifBlank { "Current Device" },
                    singleCoreScore = latest.singleCoreScore,
                    multiCoreScore = latest.multiCoreScore,
                    memoryScore = latest.memoryScore,
                    isCurrentDevice = true
                )
            )
        }
        list.sortedByDescending { it.compositeScore }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = labEngine.popularReferenceDevices
    )

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    private val _torchError = MutableStateFlow<String?>(null)
    val torchError: StateFlow<String?> = _torchError.asStateFlow()

    private val _audioPlayingChannel = MutableStateFlow<Int?>(null)
    val audioPlayingChannel: StateFlow<Int?> = _audioPlayingChannel.asStateFlow()

    private val _aiReportState = MutableStateFlow<AiReportUiState>(AiReportUiState.Idle)
    val aiReportState: StateFlow<AiReportUiState> = _aiReportState.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()

    private val _aiChatStreamState = MutableStateFlow<AiChatStreamState>(AiChatStreamState.Idle)
    val aiChatStreamState: StateFlow<AiChatStreamState> = _aiChatStreamState.asStateFlow()

    private var lastAlertLoggedMs: Long = 0L

    init {
        loadStaticProfile()
        startLiveTelemetryLoop()
    }

    private fun loadStaticProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            val profile = probe.inspectStaticHardware()
            val sensorList = probe.getHardwareSensors()
            _deviceProfile.value = profile
            _sensors.value = sensorList
        }
    }

    private fun startLiveTelemetryLoop() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val sample = probe.sampleLiveTelemetry()
                _liveTelemetry.value = sample
                _cpuHistory.update { (it + sample.cpuUsagePercent).takeLast(RING_BUFFER_SIZE) }
                _ramHistory.update { (it + sample.ramUsagePercent).takeLast(RING_BUFFER_SIZE) }
                _powerHistory.update { (it + sample.battery.powerWatts).takeLast(RING_BUFFER_SIZE) }
                _tempHistory.update { (it + sample.battery.temperatureC).takeLast(RING_BUFFER_SIZE) }
                updateBatterySessionStats(sample)
                delay(1000L)
            }
        }
    }

    private fun updateBatterySessionStats(sample: LiveTelemetrySnapshot) {
        val temp = sample.battery.temperatureC
        val watts = sample.battery.powerWatts
        _batteryStats.update { current ->
            val minT = if (temp > 0f) minOf(current.minTempC, temp) else current.minTempC
            val maxT = if (temp > 0f) maxOf(current.maxTempC, temp) else current.maxTempC
            val peakChg = if (watts > 0f) maxOf(current.peakChargeWatts, watts) else current.peakChargeWatts
            val peakDis = if (watts < 0f) maxOf(current.peakDischargeWatts, abs(watts)) else current.peakDischargeWatts
            val alertNow = current.alertsEnabled && temp >= current.alertThresholdC

            val updatedHistory = if (alertNow && (sample.timestampMs - lastAlertLoggedMs > 30_000L)) {
                lastAlertLoggedMs = sample.timestampMs
                val evt = ThermalAlertEvent(
                    timestampMs = sample.timestampMs,
                    temperatureC = temp,
                    thresholdC = current.alertThresholdC,
                    statusNote = "${sample.battery.statusLabel} • ${sample.thermalStatusLabel}"
                )
                (listOf(evt) + current.alertHistory).take(12)
            } else {
                current.alertHistory
            }

            current.copy(
                minTempC = minT,
                maxTempC = maxT,
                peakChargeWatts = peakChg,
                peakDischargeWatts = peakDis,
                isAlertActive = alertNow,
                alertHistory = updatedHistory
            )
        }
    }

    fun updateBatteryAlertThreshold(thresholdC: Float) {
        val clamped = thresholdC.coerceIn(32f, 50f)
        prefs.edit().putFloat(KEY_TEMP_THRESHOLD, clamped).apply()
        _batteryStats.update { current ->
            val currentTemp = _liveTelemetry.value.battery.temperatureC
            current.copy(
                alertThresholdC = clamped,
                isAlertActive = current.alertsEnabled && currentTemp >= clamped
            )
        }
    }

    fun setBatteryAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TEMP_ALERTS_ENABLED, enabled).apply()
        _batteryStats.update { current ->
            val currentTemp = _liveTelemetry.value.battery.temperatureC
            current.copy(
                alertsEnabled = enabled,
                isAlertActive = enabled && currentTemp >= current.alertThresholdC
            )
        }
    }

    fun selectSensorForOscilloscope(sensor: HardwareSensorInfo) {
        sensorJob?.cancel()
        _selectedSensor.value = sensor
        _sensorSamples.value = emptyList()
        sensorJob = viewModelScope.launch {
            labEngine.observeSensor(sensor.type).collect { sample ->
                _sensorSamples.update { (it + sample).takeLast(72) }
            }
        }
    }

    fun closeSensorOscilloscope() {
        sensorJob?.cancel()
        sensorJob = null
        _selectedSensor.value = null
        _sensorSamples.value = emptyList()
    }

    fun observeOrientationSensors(onSample: (accel: SensorSample?, mag: SensorSample?) -> Unit): Job {
        return viewModelScope.launch {
            var latestAccel: SensorSample? = null
            var latestMag: SensorSample? = null
            launch {
                labEngine.observeSensor(android.hardware.Sensor.TYPE_ACCELEROMETER).collect {
                    latestAccel = it
                    onSample(latestAccel, latestMag)
                }
            }
            launch {
                labEngine.observeSensor(android.hardware.Sensor.TYPE_MAGNETIC_FIELD).collect {
                    latestMag = it
                    onSample(latestAccel, latestMag)
                }
            }
        }
    }

    fun recordHardwareTest(testId: HardwareTestId, status: HardwareTestStatus) {
        viewModelScope.launch {
            repository.recordTestResult(testId, status)
        }
    }

    fun triggerHaptic(patternIndex: Int): Boolean = labEngine.triggerHapticPattern(patternIndex)

    fun playAudioSweep(channel: Int) {
        if (_audioPlayingChannel.value != null) return
        viewModelScope.launch {
            _audioPlayingChannel.value = channel
            try {
                labEngine.playStereoToneSweep(channel)
            } finally {
                _audioPlayingChannel.value = null
            }
        }
    }

    fun toggleTorch() {
        val next = !_torchEnabled.value
        val result = labEngine.setTorchEnabled(next)
        result.onSuccess {
            _torchEnabled.value = it
            _torchError.value = null
        }.onFailure { err ->
            _torchEnabled.value = false
            _torchError.value = err.localizedMessage ?: "Torch unavailable on this device."
        }
    }

    fun turnOffTorchIfOn() {
        if (_torchEnabled.value) {
            labEngine.setTorchEnabled(false)
            _torchEnabled.value = false
        }
    }

    fun runBenchmark() {
        if (_benchmarkState.value is BenchmarkUiState.Running) return
        viewModelScope.launch {
            _benchmarkState.value = BenchmarkUiState.Running("Initializing Compute Kernels", 0.05f)
            val result = labEngine.runQuickBenchmark(
                readCurrentTempC = { _liveTelemetry.value.battery.temperatureC },
                onProgress = { stage, progress ->
                    _benchmarkState.value = BenchmarkUiState.Running(stage, progress)
                }
            )
            val savedId = withContext(Dispatchers.IO) { repository.saveBenchmark(result) }
            _benchmarkState.value = BenchmarkUiState.Completed(result.copy(id = savedId))
        }
    }

    fun captureSnapshot(onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveSnapshot(
                    profile = _deviceProfile.value,
                    live = _liveTelemetry.value,
                    healthScore = healthScore.value.overallScore
                )
            }
            onSaved()
        }
    }

    fun deleteSnapshot(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteSnapshot(id) }
    }

    fun deleteBenchmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteBenchmark(id) }
    }

    fun buildLiveMarkdownReport(): String {
        return SpecExporter.buildMarkdownReport(
            profile = _deviceProfile.value,
            live = _liveTelemetry.value,
            healthScore = healthScore.value.overallScore,
            latestBenchmark = benchmarkHistory.value.firstOrNull()
        )
    }

    fun buildLiveJsonReport(): String {
        return SpecExporter.buildJsonReport(
            profile = _deviceProfile.value,
            live = _liveTelemetry.value,
            healthScore = healthScore.value.overallScore
        )
    }

    fun generateAiHealthAudit() {
        if (_aiReportState.value is AiReportUiState.Loading) return
        viewModelScope.launch {
            _aiReportState.value = AiReportUiState.Loading
            try {
                val report = aiService.generateHealthAudit(
                    profile = _deviceProfile.value,
                    live = _liveTelemetry.value,
                    health = healthScore.value,
                    tests = hardwareTests.value,
                    latestBenchmark = benchmarkHistory.value.firstOrNull()
                )
                _aiReportState.value = AiReportUiState.Success(report)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Health Audit timed out after fallback", e)
                _aiReportState.value = AiReportUiState.Error(
                    "AI diagnostic audit timed out. Please check connectivity and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Health Audit failed", e)
                _aiReportState.value = AiReportUiState.Error(
                    e.localizedMessage ?: "Unable to complete AI Health Audit."
                )
            }
        }
    }

    fun askAiHardwareQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _aiChatStreamState.value is AiChatStreamState.Loading || _aiChatStreamState.value is AiChatStreamState.Streaming) {
            return
        }
        val historyBefore = _aiChatMessages.value
        _aiChatMessages.update { it + AiChatMessage(isUser = true, text = trimmed) }
        _aiChatStreamState.value = AiChatStreamState.Loading

        viewModelScope.launch {
            try {
                val reply = aiService.streamHardwareQuestion(
                    question = trimmed,
                    history = historyBefore,
                    profile = _deviceProfile.value,
                    live = _liveTelemetry.value,
                    health = healthScore.value,
                    tests = hardwareTests.value,
                    latestBenchmark = benchmarkHistory.value.firstOrNull(),
                    onChunk = { accumulated ->
                        _aiChatStreamState.value = AiChatStreamState.Streaming(accumulated)
                    }
                )
                if (reply.isNotBlank()) {
                    _aiChatMessages.update { it + AiChatMessage(isUser = false, text = reply) }
                    _aiChatStreamState.value = AiChatStreamState.Idle
                } else {
                    _aiChatStreamState.value = AiChatStreamState.Error("AI returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _aiChatStreamState.value = AiChatStreamState.Error("Request timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiChatStreamState.value = AiChatStreamState.Error(
                    e.localizedMessage ?: "Failed to get AI response."
                )
            }
        }
    }

    private fun computeHealthScore(
        live: LiveTelemetrySnapshot,
        tests: List<HardwareTestItem>
    ): HealthScoreBreakdown {
        val memScore = when {
            live.ramUsagePercent <= 65f -> 98
            live.ramUsagePercent <= 80f -> (98 - (live.ramUsagePercent - 65f) * 1.4f).roundToInt()
            else -> (77 - (live.ramUsagePercent - 80f) * 2.2f).roundToInt()
        }.coerceIn(35, 100)

        val temp = live.battery.temperatureC
        val thermalScore = when {
            live.thermalStatusCode >= 3 || temp >= 45f -> 45
            live.thermalStatusCode == 2 || temp >= 41f -> 72
            live.thermalStatusCode == 1 || temp >= 37.5f -> 86
            else -> 98
        }

        val batteryScore = when {
            live.battery.healthLabel.equals("Overheat", true) || live.battery.healthLabel.equals("Degraded", true) -> 55
            live.battery.levelPercent <= 12 && !live.battery.isCharging -> 74
            live.battery.estimatedCapacityHealthPercent != null -> live.battery.estimatedCapacityHealthPercent.coerceIn(60, 100)
            else -> 94
        }

        val storageScore = when {
            live.storageUsagePercent <= 75f -> 98
            live.storageUsagePercent <= 90f -> (98 - (live.storageUsagePercent - 75f) * 1.8f).roundToInt()
            else -> 58
        }.coerceIn(40, 100)

        val completedTests = tests.filter { it.status != HardwareTestStatus.UNTESTED }
        val diagScore = if (completedTests.isEmpty()) {
            95
        } else {
            val passed = completedTests.count { it.status == HardwareTestStatus.PASSED }
            (passed.toFloat() / completedTests.size.toFloat() * 100f).roundToInt().coerceIn(40, 100)
        }

        val overall = (
            memScore * 0.24f +
                thermalScore * 0.26f +
                batteryScore * 0.24f +
                storageScore * 0.14f +
                diagScore * 0.12f
            ).roundToInt().coerceIn(1, 100)

        val statusLabel = when {
            overall >= 88 -> "Optimal"
            overall >= 74 -> "Healthy"
            overall >= 58 -> "Elevated Load"
            else -> "Attention Needed"
        }

        return HealthScoreBreakdown(
            overallScore = overall,
            statusLabel = statusLabel,
            memoryScore = memScore,
            thermalScore = thermalScore,
            batteryScore = batteryScore,
            storageScore = storageScore,
            diagnosticsScore = diagScore
        )
    }

    override fun onCleared() {
        super.onCleared()
        sensorJob?.cancel()
        turnOffTorchIfOn()
    }
}
