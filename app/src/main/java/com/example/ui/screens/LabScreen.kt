package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BenchmarkReferenceDevice
import com.example.data.model.BenchmarkRunResult
import com.example.data.model.BenchmarkUiState
import com.example.data.model.HardwareSensorInfo
import com.example.data.model.HardwareTestId
import com.example.data.model.HardwareTestItem
import com.example.data.model.HardwareTestStatus
import com.example.ui.components.BenchmarkComparisonChart
import com.example.ui.components.BenchmarkMetricFilter
import com.example.ui.components.CockpitCard
import com.example.ui.components.SignalPill
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall
import com.example.ui.theme.TelemetryNumberLarge
import com.example.ui.theme.TelemetryNumberMedium
import java.util.Locale

enum class LabSectionTab(val label: String) {
    BENCHMARK("Benchmark"),
    TESTS("Self-Tests"),
    SENSORS("Sensors")
}

@Composable
fun LabScreen(
    initialTab: LabSectionTab,
    benchmarkState: BenchmarkUiState,
    latestBenchmark: BenchmarkRunResult?,
    comparisonDevices: List<BenchmarkReferenceDevice>,
    hardwareTests: List<HardwareTestItem>,
    sensors: List<HardwareSensorInfo>,
    onRunBenchmark: () -> Unit,
    onLaunchTest: (HardwareTestId) -> Unit,
    onSelectSensor: (HardwareSensorInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedMetric by remember { mutableStateOf(BenchmarkMetricFilter.COMPOSITE) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("lab_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "DIAGNOSTIC & BENCHMARK SUITE",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.cyan
                )
                Text(
                    text = stringResource(R.string.lab_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LabSectionTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, LabSectionTab.entries.size),
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            modifier = Modifier.testTag("lab_tab_${tab.name.lowercase()}")
                        ) {
                            Text(tab.label, maxLines = 1)
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            LabSectionTab.BENCHMARK -> {
                // Hero Benchmark Runner Card
                item {
                    val activeResult = (benchmarkState as? BenchmarkUiState.Completed)?.result ?: latestBenchmark
                    CockpitCard(
                        accentGlow = palette.cyan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("benchmark_runner_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Speed, contentDescription = null, tint = palette.cyan)
                                    Text(
                                        text = "COREPULSE COMPUTE BENCHMARK",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.cyan
                                    )
                                }
                                if (activeResult != null) {
                                    SignalPill(
                                        text = String.format(
                                            Locale.US,
                                            "Δ %.1f°C",
                                            (activeResult.peakTempC - activeResult.startTempC).coerceAtLeast(0f)
                                        ),
                                        color = palette.amber
                                    )
                                }
                            }

                            if (benchmarkState is BenchmarkUiState.Running) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = benchmarkState.stageLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.emerald
                                    )
                                    LinearProgressIndicator(
                                        progress = { benchmarkState.progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = palette.cyan,
                                        trackColor = palette.bezel,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            } else if (activeResult != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column {
                                        Text("COMPOSITE SCORE", style = MaterialTheme.typography.labelSmall, color = palette.mutedText)
                                        Text(
                                            text = "%,d".format(activeResult.compositeScore),
                                            style = TelemetryNumberLarge,
                                            color = palette.emerald
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "MEM ${String.format(Locale.US, "%.0f MB/s", activeResult.memoryBandwidthMbSec)}",
                                            style = TelemetryMonoSmall,
                                            color = palette.cyan
                                        )
                                        Text(
                                            text = "I/O ${String.format(Locale.US, "%.0f MB/s", activeResult.storageReadWriteMbSec)}",
                                            style = TelemetryMonoSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ScoreMiniTile("SINGLE-CORE", activeResult.singleCoreScore, palette.cyan, Modifier.weight(1f))
                                    ScoreMiniTile("MULTI-CORE", activeResult.multiCoreScore, palette.emerald, Modifier.weight(1f))
                                    ScoreMiniTile("MEMORY", activeResult.memoryScore, palette.violet, Modifier.weight(1f))
                                }
                            } else {
                                Text(
                                    text = "Run a quick multi-threaded CPU compute, memory bandwidth, and storage I/O benchmark (~3s) to see how your device ranks against flagship Android models.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Button(
                                onClick = onRunBenchmark,
                                enabled = benchmarkState !is BenchmarkUiState.Running,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("run_benchmark_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.cyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (benchmarkState is BenchmarkUiState.Running) {
                                        stringResource(R.string.benchmark_running)
                                    } else {
                                        stringResource(R.string.benchmark_run_button)
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                // Sleek Popular Device Comparison Graph Card
                item {
                    CockpitCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("benchmark_comparison_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.benchmark_comparison_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (comparisonDevices.none { it.isCurrentDevice }) {
                                    SignalPill("RUN TO RANK", palette.amber)
                                } else {
                                    SignalPill("RANKED", palette.emerald)
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(BenchmarkMetricFilter.entries) { filter ->
                                    FilterChip(
                                        selected = selectedMetric == filter,
                                        onClick = { selectedMetric = filter },
                                        label = { Text(filter.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.cyan.copy(alpha = 0.2f),
                                            selectedLabelColor = palette.cyan
                                        ),
                                        modifier = Modifier.testTag("bench_metric_${filter.name.lowercase()}")
                                    )
                                }
                            }

                            BenchmarkComparisonChart(
                                devices = comparisonDevices,
                                metric = selectedMetric
                            )
                        }
                    }
                }
            }

            LabSectionTab.TESTS -> {
                item {
                    val passedCount = hardwareTests.count { it.status == HardwareTestStatus.PASSED }
                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("HARDWARE VERIFICATION", style = MaterialTheme.typography.labelMedium, color = palette.cyan)
                                Text(
                                    text = "$passedCount of ${hardwareTests.size} subsystems verified",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            SignalPill(
                                text = "${(passedCount * 100 / hardwareTests.size.coerceAtLeast(1))}%",
                                color = palette.emerald
                            )
                        }
                    }
                }

                items(hardwareTests, key = { it.id.name }) { test ->
                    val statusColor = when (test.status) {
                        HardwareTestStatus.PASSED -> palette.emerald
                        HardwareTestStatus.FAILED -> palette.crimson
                        HardwareTestStatus.UNTESTED -> palette.mutedText
                    }
                    val statusIcon = when (test.status) {
                        HardwareTestStatus.PASSED -> Icons.Default.CheckCircle
                        HardwareTestStatus.FAILED -> Icons.Default.Error
                        HardwareTestStatus.UNTESTED -> Icons.Default.RadioButtonUnchecked
                    }

                    CockpitCard(
                        accentGlow = if (test.status == HardwareTestStatus.UNTESTED) null else statusColor.copy(alpha = 0.5f),
                        onClick = { onLaunchTest(test.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hardware_test_card_${test.id.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = test.status.name,
                                tint = statusColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = test.id.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = test.id.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Launch ${test.id.title}",
                                tint = palette.cyan
                            )
                        }
                    }
                }
            }

            LabSectionTab.SENSORS -> {
                item {
                    Text(
                        text = "${sensors.size} ONBOARD SENSORS • TAP FOR LIVE OSCILLOSCOPE",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.emerald
                    )
                }

                items(sensors, key = { it.id }) { sensor ->
                    CockpitCard(
                        onClick = { onSelectSensor(sensor) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sensor_card_${sensor.type}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sensors,
                                contentDescription = sensor.typeLabel,
                                tint = palette.cyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sensor.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${sensor.typeLabel} • ${sensor.vendor}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.2fmA", sensor.powerMa),
                                style = TelemetryMonoSmall,
                                color = palette.amber
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreMiniTile(
    label: String,
    score: Int,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    CockpitCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "%,d".format(score),
                style = TelemetryNumberMedium.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1
            )
        }
    }
}
