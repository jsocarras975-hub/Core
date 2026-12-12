package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BatterySessionStats
import com.example.data.model.LiveTelemetrySnapshot
import com.example.ui.components.CockpitCard
import com.example.ui.components.HealthScoreRing
import com.example.ui.components.SignalPill
import com.example.ui.components.TelemetrySparklineChart
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall
import com.example.ui.theme.TelemetryNumberLarge
import com.example.ui.theme.TelemetryNumberMedium
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun BatteryHealthScreen(
    live: LiveTelemetrySnapshot,
    stats: BatterySessionStats,
    powerHistory: List<Float>,
    tempHistory: List<Float>,
    onThresholdChange: (Float) -> Unit,
    onAlertsEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val palette = LocalTelemetryPalette.current
    val b = live.battery
    val isCharging = b.isCharging
    val powerAccent = if (isCharging) palette.emerald else palette.amber
    val tempAccent = when {
        stats.isAlertActive || b.temperatureC >= stats.alertThresholdC -> palette.crimson
        b.temperatureC >= stats.alertThresholdC - 3.5f -> palette.amber
        else -> palette.emerald
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("battery_health_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top App Bar Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("battery_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        Text(
                            text = "POWER & THERMAL MONITOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.cyan
                        )
                        Text(
                            text = stringResource(R.string.battery_screen_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                SignalPill(
                    text = b.statusLabel.uppercase(),
                    color = powerAccent
                )
            }
        }

        // Hero Overall Battery Capacity & Health Ring Card
        item {
            CockpitCard(
                accentGlow = powerAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("battery_capacity_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        HealthScoreRing(
                            score = b.levelPercent,
                            statusLabel = if (isCharging) "CHARGING" else "CAPACITY",
                            size = 126.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "OVERALL CAPACITY",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.cyan
                            )
                            Text(
                                text = b.estimatedCapacityHealthPercent?.let { "$it% Est. Health" }
                                    ?: "Health: ${b.healthLabel}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append(b.plugTypeLabel)
                                    b.designCapacityMah?.let { append(" • ~${it} mAh") }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            b.currentChargeMah?.let { currentMah ->
                                val cap = (b.designCapacityMah ?: (currentMah * 100 / b.levelPercent.coerceAtLeast(1))).coerceAtLeast(1)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "$currentMah / $cap mAh stored",
                                    style = TelemetryMonoSmall,
                                    color = palette.emerald
                                )
                                LinearProgressIndicator(
                                    progress = { (currentMah.toFloat() / cap.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = powerAccent,
                                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Discharge Rate & Charging Speed Card
        item {
            CockpitCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("battery_power_flow_card")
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
                                imageVector = Icons.Default.Bolt,
                                contentDescription = "Power Flow",
                                tint = powerAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (isCharging) "CHARGING SPEED" else "DISCHARGE RATE",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SignalPill(text = b.chargingSpeedTier, color = powerAccent)
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%+.2f W", b.powerWatts),
                                style = TelemetryNumberLarge,
                                color = powerAccent
                            )
                            Text(
                                text = b.estimatedDischargeRatePercentPerHr?.let {
                                    String.format(Locale.US, "Est. %.1f%%/hr drain rate", it)
                                } ?: if (isCharging) "Active power intake" else "Real-time power flow",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "%+.0f mA", b.currentMa),
                                style = TelemetryNumberMedium,
                                color = palette.cyan
                            )
                            Text(
                                text = String.format(Locale.US, "%d mV (%.2fV)", b.voltageMv, b.voltageMv / 1000f),
                                style = TelemetryMonoSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    TelemetrySparklineChart(
                        samples = powerHistory,
                        lineColor = powerAccent,
                        showZeroAxis = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SessionStatPill(
                            label = "PEAK CHARGE",
                            value = String.format(Locale.US, "%.1f W", stats.peakChargeWatts),
                            color = palette.emerald,
                            modifier = Modifier.weight(1f)
                        )
                        SessionStatPill(
                            label = "PEAK DRAIN",
                            value = String.format(Locale.US, "%.1f W", stats.peakDischargeWatts),
                            color = palette.amber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Thermal Envelope & Configurable Temperature Alerts Card
        item {
            CockpitCard(
                accentGlow = if (stats.isAlertActive) palette.crimson else tempAccent.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("battery_temperature_alerts_card")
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
                                imageVector = if (stats.isAlertActive) Icons.Default.Warning else Icons.Default.DeviceThermostat,
                                contentDescription = "Temperature Alerts",
                                tint = tempAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = if (stats.isAlertActive) {
                                        stringResource(R.string.battery_alert_active)
                                    } else {
                                        stringResource(R.string.battery_alert_nominal)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tempAccent
                                )
                                Text(
                                    text = "SoC Thermal: ${live.thermalStatusLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = String.format(Locale.US, "%.1f°C", b.temperatureC),
                            style = TelemetryNumberMedium,
                            color = tempAccent
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    TelemetrySparklineChart(
                        samples = tempHistory,
                        lineColor = tempAccent,
                        minValue = 20f,
                        maxValue = 52f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                    )

                    Spacer(Modifier.height(14.dp))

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
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = palette.cyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.battery_alert_threshold_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Switch(
                            checked = stats.alertsEnabled,
                            onCheckedChange = onAlertsEnabledChange,
                            modifier = Modifier.testTag("battery_alert_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = palette.cyan
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Slider(
                            value = stats.alertThresholdC,
                            onValueChange = onThresholdChange,
                            valueRange = 32f..50f,
                            steps = 17,
                            enabled = stats.alertsEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("battery_alert_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = tempAccent,
                                activeTrackColor = tempAccent
                            )
                        )
                        Text(
                            text = String.format(Locale.US, "%.0f°C", stats.alertThresholdC),
                            style = TelemetryNumberMedium,
                            color = if (stats.alertsEnabled) tempAccent else palette.mutedText
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SessionStatPill(
                            label = "SESSION MIN",
                            value = if (stats.minTempC < 100f) String.format(Locale.US, "%.1f°C", stats.minTempC) else "--",
                            color = palette.cyan,
                            modifier = Modifier.weight(1f)
                        )
                        SessionStatPill(
                            label = "SESSION PEAK",
                            value = if (stats.maxTempC > -50f) String.format(Locale.US, "%.1f°C", stats.maxTempC) else "--",
                            color = palette.amber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (stats.alertHistory.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "RECENT THERMAL ALERTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.crimson
                        )
                        Spacer(Modifier.height(6.dp))
                        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
                        stats.alertHistory.take(4).forEach { evt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${fmt.format(Date(evt.timestampMs))} • ${evt.statusNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f°C (>%.0f°C)", evt.temperatureC, evt.thresholdC),
                                    style = TelemetryMonoSmall,
                                    color = palette.crimson
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hardware Cell Diagnostics Card
        item {
            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryChargingFull,
                            contentDescription = null,
                            tint = palette.cyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "CELL HARDWARE DIAGNOSTICS",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.cyan
                        )
                    }
                    CellSpecLine("Reported Health", b.healthLabel)
                    CellSpecLine("Cell Chemistry", b.technology)
                    CellSpecLine("Power Saver Mode", if (b.isLowPowerMode) "Active" else "Off")
                    CellSpecLine("Charge Cycles", b.cycleCount?.let { "$it cycles" } ?: "Not exposed by OEM")
                    live.thermalHeadroom?.let {
                        CellSpecLine("Thermal Headroom (10s)", String.format(Locale.US, "%.0f%%", (it * 100f).coerceIn(0f, 100f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionStatPill(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column {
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
}

@Composable
private fun CellSpecLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TelemetryMonoSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
