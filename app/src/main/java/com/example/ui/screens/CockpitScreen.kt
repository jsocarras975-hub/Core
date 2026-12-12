package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.model.BatterySessionStats
import com.example.data.model.DeviceSpecProfile
import com.example.data.model.HealthScoreBreakdown
import com.example.data.model.InspectCategory
import com.example.data.model.LiveTelemetrySnapshot
import com.example.ui.components.CockpitCard
import com.example.ui.components.CoreEqualizerBars
import com.example.ui.components.HealthScoreRing
import com.example.ui.components.SignalPill
import com.example.ui.components.TelemetrySparklineChart
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall
import com.example.ui.theme.TelemetryNumberMedium
import java.util.Locale
import kotlin.math.abs

@Composable
fun CockpitScreen(
    profile: DeviceSpecProfile,
    live: LiveTelemetrySnapshot,
    health: HealthScoreBreakdown,
    batteryStats: BatterySessionStats,
    cpuHistory: List<Float>,
    ramHistory: List<Float>,
    powerHistory: List<Float>,
    tempHistory: List<Float>,
    onOpenBatteryHealth: () -> Unit,
    onOpenInspectCategory: (InspectCategory) -> Unit,
    onOpenLabBenchmark: () -> Unit,
    onRunAiAudit: () -> Unit,
    onCaptureSnapshot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("cockpit_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Identity Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cockpit_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.cyan
                    )
                    Text(
                        text = profile.deviceName.ifBlank { "CorePulse Cockpit" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${profile.socSummary.ifBlank { "Android Hardware" }} • ${profile.androidVersionLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SignalPill(
                    text = "LIVE 1Hz",
                    color = palette.emerald
                )
            }
        }

        // Active Temperature Alert Banner if triggered
        item {
            AnimatedVisibility(visible = batteryStats.isAlertActive) {
                CockpitCard(
                    accentGlow = palette.crimson,
                    onClick = onOpenBatteryHealth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cockpit_temp_alert_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Temperature alert",
                            tint = palette.crimson,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.battery_alert_active),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.crimson
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Battery at %.1f°C (threshold %.1f°C) — tap for thermal controls",
                                    live.battery.temperatureC,
                                    batteryStats.alertThresholdC
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Battery Health",
                            tint = palette.crimson
                        )
                    }
                }
            }
        }

        // Hero Bento Card: System Health Score Ring + Instant Actions
        item {
            CockpitCard(
                accentGlow = palette.cyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hero_health_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HealthScoreRing(
                            score = health.overallScore,
                            statusLabel = health.statusLabel,
                            size = 128.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.health_score_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.cyan
                            )
                            SubScoreBar("Memory", health.memoryScore, palette.cyan)
                            SubScoreBar("Thermal", health.thermalScore, palette.emerald)
                            SubScoreBar("Battery", health.batteryScore, palette.amber)
                            SubScoreBar("Storage", health.storageScore, palette.violet)
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRunAiAudit,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cockpit_ai_audit_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.cyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_run_ai_audit),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        OutlinedButton(
                            onClick = onCaptureSnapshot,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cockpit_snapshot_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = palette.emerald
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_capture_snapshot),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Bento Row 1: CPU Live Telemetry + Per-Core Equalizer
        item {
            CockpitCard(
                onClick = { onOpenInspectCategory(InspectCategory.SOC_SYSTEM) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bento_cpu_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = "CPU Load",
                                tint = palette.cyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "CPU TELEMETRY",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${live.cpuUsagePercent.toInt()}%",
                            style = TelemetryNumberMedium,
                            color = palette.cyan
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    TelemetrySparklineChart(
                        samples = cpuHistory,
                        lineColor = palette.cyan,
                        minValue = 0f,
                        maxValue = 100f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                    )

                    if (live.coreFrequenciesMhz.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        CoreEqualizerBars(
                            curFreqsMhz = live.coreFrequenciesMhz.take(8),
                            maxFreqsMhz = live.coreMaxFrequenciesMhz.take(8)
                        )
                    }
                }
            }
        }

        // Bento Row 2: Paired RAM + Storage Modules
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // RAM Bento Tile
                CockpitCard(
                    onClick = { onOpenInspectCategory(InspectCategory.SOC_SYSTEM) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_ram_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = "RAM",
                                tint = palette.emerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "MEMORY",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${live.ramUsagePercent.toInt()}%",
                            style = TelemetryNumberMedium,
                            color = palette.emerald
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.1f / %.1f GB",
                                live.ramUsedMb / 1024f,
                                live.ramTotalMb / 1024f
                            ),
                            style = TelemetryMonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        TelemetrySparklineChart(
                            samples = ramHistory,
                            lineColor = palette.emerald,
                            minValue = 0f,
                            maxValue = 100f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        )
                    }
                }

                // Storage & Thermal Mini Bento Tile
                CockpitCard(
                    onClick = onOpenBatteryHealth,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_storage_thermal_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeviceThermostat,
                                contentDescription = "Thermals",
                                tint = if (live.battery.temperatureC >= batteryStats.alertThresholdC) palette.crimson else palette.amber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "THERMAL",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f°C", live.battery.temperatureC),
                            style = TelemetryNumberMedium,
                            color = if (live.battery.temperatureC >= batteryStats.alertThresholdC) palette.crimson else palette.amber
                        )
                        Text(
                            text = live.thermalStatusLabel,
                            style = TelemetryMonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        TelemetrySparklineChart(
                            samples = tempHistory,
                            lineColor = palette.amber,
                            minValue = 20f,
                            maxValue = 50f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        )
                    }
                }
            }
        }

        // Bento Row 3: Detailed Battery & Drain Tracker Card (Taps directly to BatteryHealthScreen)
        item {
            val b = live.battery
            val powerColor = if (b.isCharging) palette.emerald else palette.amber
            CockpitCard(
                accentGlow = if (batteryStats.isAlertActive) palette.crimson else powerColor.copy(alpha = 0.6f),
                onClick = onOpenBatteryHealth,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bento_battery_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatteryChargingFull,
                                contentDescription = "Battery Health",
                                tint = powerColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "BATTERY & POWER DRAIN",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${b.chargingSpeedTier} • ${b.healthLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = powerColor
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${b.levelPercent}%",
                                style = TelemetryNumberMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open Battery Health Screen",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricMiniChip(
                            label = if (b.isCharging) "CHARGE" else "DRAIN",
                            value = String.format(Locale.US, "%.1f W", abs(b.powerWatts)),
                            color = powerColor
                        )
                        MetricMiniChip(
                            label = "CURRENT",
                            value = String.format(Locale.US, "%.0f mA", b.currentMa),
                            color = palette.cyan
                        )
                        MetricMiniChip(
                            label = "VOLTAGE",
                            value = String.format(Locale.US, "%.2f V", b.voltageMv / 1000f),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    TelemetrySparklineChart(
                        samples = powerHistory,
                        lineColor = powerColor,
                        showZeroAxis = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    )
                }
            }
        }

        // Bento Row 4: Storage + Network + Quick Benchmark Launch
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CockpitCard(
                    onClick = { onOpenInspectCategory(InspectCategory.NETWORK) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_network_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Wifi,
                                contentDescription = "Network",
                                tint = palette.cyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "NETWORK",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = live.networkTransport,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = live.wifiRssiDbm?.let { "$it dBm • ${live.wifiLinkSpeedMbps ?: 0} Mbps" }
                                ?: "${live.networkDownMbps} Mbps cap",
                            style = TelemetryMonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = "Storage",
                                tint = palette.violet,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.0f / %.0f GB", live.storageUsedGb, live.storageTotalGb),
                                style = TelemetryMonoSmall,
                                color = palette.violet
                            )
                        }
                    }
                }

                CockpitCard(
                    accentGlow = palette.violet,
                    onClick = onOpenLabBenchmark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_benchmark_shortcut")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Science,
                                contentDescription = "Benchmark Lab",
                                tint = palette.violet,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "BENCHMARK",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.violet
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "CPU & RAM",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Compare vs flagship models & run self-tests",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "OPEN LAB →",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.cyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubScoreBar(label: String, score: Int, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$score",
                style = TelemetryMonoSmall,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
        LinearProgressIndicator(
            progress = { (score / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun MetricMiniChip(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TelemetryMonoSmall.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}
