package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.data.model.HardwareTestId
import com.example.data.model.InspectCategory
import com.example.ui.screens.AiPulseScreen
import com.example.ui.screens.BatteryHealthScreen
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.InspectScreen
import com.example.ui.screens.InteractiveHardwareTestOverlay
import com.example.ui.screens.LabScreen
import com.example.ui.screens.LabSectionTab
import com.example.ui.screens.SensorOscilloscopeOverlay
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.CorePulseTheme
import com.example.ui.theme.LocalTelemetryPalette
import com.example.viewmodel.CorePulseViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            CorePulseTheme {
                CorePulseApp()
            }
        }
    }
}

private enum class CorePulseTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    COCKPIT(R.string.nav_cockpit, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    INSPECT(R.string.nav_inspect, Icons.Filled.Memory, Icons.Outlined.Memory),
    LAB(R.string.nav_lab, Icons.Filled.Science, Icons.Outlined.Science),
    AI(R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    VAULT(R.string.nav_vault, Icons.Filled.FolderSpecial, Icons.Outlined.FolderSpecial)
}

@Composable
private fun CorePulseApp(
    viewModel: CorePulseViewModel = viewModel()
) {
    val context = LocalContext.current
    val palette = LocalTelemetryPalette.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val profile by viewModel.deviceProfile.collectAsStateWithLifecycle()
    val live by viewModel.liveTelemetry.collectAsStateWithLifecycle()
    val health by viewModel.healthScore.collectAsStateWithLifecycle()
    val batteryStats by viewModel.batteryStats.collectAsStateWithLifecycle()
    val cpuHistory by viewModel.cpuHistory.collectAsStateWithLifecycle()
    val ramHistory by viewModel.ramHistory.collectAsStateWithLifecycle()
    val powerHistory by viewModel.powerHistory.collectAsStateWithLifecycle()
    val tempHistory by viewModel.tempHistory.collectAsStateWithLifecycle()
    val sensors by viewModel.sensors.collectAsStateWithLifecycle()
    val selectedSensor by viewModel.selectedSensor.collectAsStateWithLifecycle()
    val sensorSamples by viewModel.sensorSamples.collectAsStateWithLifecycle()
    val hardwareTests by viewModel.hardwareTests.collectAsStateWithLifecycle()
    val benchmarkState by viewModel.benchmarkState.collectAsStateWithLifecycle()
    val benchmarkHistory by viewModel.benchmarkHistory.collectAsStateWithLifecycle()
    val comparisonDevices by viewModel.comparisonDevices.collectAsStateWithLifecycle()
    val savedSnapshots by viewModel.savedSnapshots.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()
    val torchError by viewModel.torchError.collectAsStateWithLifecycle()
    val audioPlayingChannel by viewModel.audioPlayingChannel.collectAsStateWithLifecycle()
    val aiReportState by viewModel.aiReportState.collectAsStateWithLifecycle()
    val aiChatMessages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
    val aiChatStreamState by viewModel.aiChatStreamState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(CorePulseTab.COCKPIT) }
    var inspectCategory by remember { mutableStateOf<InspectCategory?>(null) }
    var labInitialTab by remember { mutableStateOf(LabSectionTab.BENCHMARK) }
    var showBatteryHealth by remember { mutableStateOf(false) }
    var activeHardwareTest by remember { mutableStateOf<HardwareTestId?>(null) }

    fun showToast(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun shareText(subject: String, body: String, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.buildLiveJsonReport()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                showToast("Spec sheet saved successfully")
            }.onFailure {
                showToast("Failed to save file: ${it.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    // Full-screen overlays (Hardware Test or Live Sensor Oscilloscope)
    val runningTest = activeHardwareTest
    val activeOscSensor = selectedSensor
    when {
        runningTest != null -> {
            InteractiveHardwareTestOverlay(
                testId = runningTest,
                torchEnabled = torchEnabled,
                torchError = torchError,
                audioPlayingChannel = audioPlayingChannel,
                onTriggerHaptic = { viewModel.triggerHaptic(it) },
                onPlayAudio = { viewModel.playAudioSweep(it) },
                onToggleTorch = { viewModel.toggleTorch() },
                onTurnOffTorch = { viewModel.turnOffTorchIfOn() },
                onObserveOrientation = { cb -> viewModel.observeOrientationSensors(cb) },
                onRecordResult = { id, status ->
                    viewModel.recordHardwareTest(id, status)
                    showToast("${id.title}: ${status.name}")
                },
                onClose = { activeHardwareTest = null }
            )
            return
        }

        activeOscSensor != null -> {
            SensorOscilloscopeOverlay(
                sensor = activeOscSensor,
                samples = sensorSamples,
                onClose = { viewModel.closeSensorOscilloscope() }
            )
            return
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && !showBatteryHealth) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        CorePulseTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.cyan,
                                    selectedTextColor = palette.cyan,
                                    indicatorColor = palette.cyan.copy(alpha = 0.14f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !showBatteryHealth) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        CorePulseTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.cyan,
                                    selectedTextColor = palette.cyan,
                                    indicatorColor = palette.cyan.copy(alpha = 0.14f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentMod = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)

                    if (showBatteryHealth) {
                        BatteryHealthScreen(
                            live = live,
                            stats = batteryStats,
                            powerHistory = powerHistory,
                            tempHistory = tempHistory,
                            onThresholdChange = { viewModel.updateBatteryAlertThreshold(it) },
                            onAlertsEnabledChange = { viewModel.setBatteryAlertsEnabled(it) },
                            onBack = { showBatteryHealth = false },
                            modifier = contentMod
                        )
                    } else {
                        when (currentTab) {
                            CorePulseTab.COCKPIT -> CockpitScreen(
                                profile = profile,
                                live = live,
                                health = health,
                                batteryStats = batteryStats,
                                cpuHistory = cpuHistory,
                                ramHistory = ramHistory,
                                powerHistory = powerHistory,
                                tempHistory = tempHistory,
                                onOpenBatteryHealth = { showBatteryHealth = true },
                                onOpenInspectCategory = { cat ->
                                    inspectCategory = cat
                                    currentTab = CorePulseTab.INSPECT
                                },
                                onOpenLabBenchmark = {
                                    labInitialTab = LabSectionTab.BENCHMARK
                                    currentTab = CorePulseTab.LAB
                                },
                                onRunAiAudit = {
                                    currentTab = CorePulseTab.AI
                                    viewModel.generateAiHealthAudit()
                                },
                                onCaptureSnapshot = {
                                    viewModel.captureSnapshot {
                                        showToast("Telemetry snapshot saved to Vault")
                                    }
                                },
                                modifier = contentMod
                            )

                            CorePulseTab.INSPECT -> InspectScreen(
                                profile = profile,
                                selectedCategory = inspectCategory,
                                onSelectCategory = { inspectCategory = it },
                                onOpenBatteryHealth = { showBatteryHealth = true },
                                onShowMessage = { showToast(it) },
                                modifier = contentMod
                            )

                            CorePulseTab.LAB -> LabScreen(
                                initialTab = labInitialTab,
                                benchmarkState = benchmarkState,
                                latestBenchmark = benchmarkHistory.firstOrNull(),
                                comparisonDevices = comparisonDevices,
                                hardwareTests = hardwareTests,
                                sensors = sensors,
                                onRunBenchmark = { viewModel.runBenchmark() },
                                onLaunchTest = { activeHardwareTest = it },
                                onSelectSensor = { viewModel.selectSensorForOscilloscope(it) },
                                modifier = contentMod
                            )

                            CorePulseTab.AI -> AiPulseScreen(
                                reportState = aiReportState,
                                chatMessages = aiChatMessages,
                                chatStreamState = aiChatStreamState,
                                onGenerateAudit = { viewModel.generateAiHealthAudit() },
                                onAskQuestion = { viewModel.askAiHardwareQuestion(it) },
                                modifier = contentMod
                            )

                            CorePulseTab.VAULT -> VaultScreen(
                                snapshots = savedSnapshots,
                                benchmarks = benchmarkHistory,
                                onCaptureSnapshot = {
                                    viewModel.captureSnapshot {
                                        showToast("Telemetry snapshot saved to Vault")
                                    }
                                },
                                onDeleteSnapshot = { viewModel.deleteSnapshot(it) },
                                onDeleteBenchmark = { viewModel.deleteBenchmark(it) },
                                onShareMarkdown = {
                                    shareText(
                                        subject = "CorePulse Spec Sheet — ${profile.model}",
                                        body = viewModel.buildLiveMarkdownReport(),
                                        mimeType = "text/plain"
                                    )
                                },
                                onShareJson = {
                                    shareText(
                                        subject = "CorePulse JSON — ${profile.model}",
                                        body = viewModel.buildLiveJsonReport(),
                                        mimeType = "application/json"
                                    )
                                },
                                onSaveJsonFile = {
                                    val safeName = profile.model.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "device" }
                                    saveFileLauncher.launch("corepulse_${safeName}_specs.json")
                                },
                                onShareSnapshotJson = { title, json ->
                                    shareText(subject = "CorePulse Snapshot — $title", body = json, mimeType = "application/json")
                                },
                                modifier = contentMod
                            )
                        }
                    }
                }
            }
        }
    }
}
