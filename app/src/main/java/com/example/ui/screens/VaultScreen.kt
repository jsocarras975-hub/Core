package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BenchmarkRunResult
import com.example.data.model.SavedSnapshotSummary
import com.example.ui.components.CockpitCard
import com.example.ui.components.SignalPill
import com.example.ui.components.TelemetrySparklineChart
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall
import com.example.ui.theme.TelemetryNumberMedium
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultScreen(
    snapshots: List<SavedSnapshotSummary>,
    benchmarks: List<BenchmarkRunResult>,
    onCaptureSnapshot: () -> Unit,
    onDeleteSnapshot: (Long) -> Unit,
    onDeleteBenchmark: (Long) -> Unit,
    onShareMarkdown: () -> Unit,
    onShareJson: () -> Unit,
    onSaveJsonFile: () -> Unit,
    onShareSnapshotJson: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    var previewSnapshot by remember { mutableStateOf<SavedSnapshotSummary?>(null) }
    val dateFmt = remember { SimpleDateFormat("MMM d • HH:mm", Locale.US) }

    previewSnapshot?.let { snap ->
        AlertDialog(
            onDismissRequest = { previewSnapshot = null },
            title = { Text(snap.title, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Health ${snap.healthScore}/100 • CPU ${snap.cpuUsagePercent.toInt()}% • RAM ${snap.ramUsagePercent.toInt()}% • Battery ${snap.batteryLevel}% (${String.format(Locale.US, "%.1f°C", snap.batteryTempC)})",
                        style = TelemetryMonoSmall,
                        color = palette.cyan
                    )
                    Text(
                        text = snap.payloadJson.take(900) + if (snap.payloadJson.length > 900) "\n..." else "",
                        style = TelemetryMonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onShareSnapshotJson(snap.title, snap.payloadJson)
                    previewSnapshot = null
                }) {
                    Text("Share JSON", color = palette.cyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { previewSnapshot = null }) {
                    Text("Close")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("vault_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SNAPSHOTS, BENCHMARKS & EXPORTS", style = MaterialTheme.typography.labelMedium, color = palette.cyan)
                Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineMedium)
            }
        }

        // Export Spec Sheet Actions Card
        item {
            CockpitCard(accentGlow = palette.cyan, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("EXPORT LIVE SPEC SHEET", style = MaterialTheme.typography.labelMedium, color = palette.cyan)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onShareMarkdown,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_markdown_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.cyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Markdown", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onShareJson,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_json_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.emerald)
                            Spacer(Modifier.width(6.dp))
                            Text("JSON", maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSaveJsonFile,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_save_file_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.amber)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.export_save_file), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onCaptureSnapshot,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("vault_capture_snapshot_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.cyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Snapshot", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Empty State when both snapshots and benchmarks are empty
        if (snapshots.isEmpty() && benchmarks.isEmpty()) {
            item {
                CockpitCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_vault_radar_1797059289913),
                            contentDescription = "Diagnostics Vault Radar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Text(
                            text = stringResource(R.string.vault_empty_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.vault_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Benchmark History Section
        if (benchmarks.isNotEmpty()) {
            item {
                Text(
                    text = "BENCHMARK HISTORY (${benchmarks.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.emerald
                )
            }
            if (benchmarks.size >= 2) {
                item {
                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("COMPOSITE SCORE TREND", style = MaterialTheme.typography.labelSmall, color = palette.cyan)
                            TelemetrySparklineChart(
                                samples = benchmarks.reversed().map { it.compositeScore.toFloat() },
                                lineColor = palette.emerald,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(68.dp)
                            )
                        }
                    }
                }
            }
            items(benchmarks, key = { "bench_${it.id}" }) { run ->
                CockpitCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "%,d".format(run.compositeScore),
                                    style = TelemetryNumberMedium,
                                    color = palette.emerald
                                )
                                SignalPill(dateFmt.format(Date(run.timestampMs)), palette.cyan)
                            }
                            Text(
                                text = "1C: ${run.singleCoreScore} • MC: ${run.multiCoreScore} • MEM: ${run.memoryScore} • Peak ${String.format(Locale.US, "%.1f°C", run.peakTempC)}",
                                style = TelemetryMonoSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteBenchmark(run.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete benchmark run",
                                tint = palette.mutedText
                            )
                        }
                    }
                }
            }
        }

        // Saved Snapshots Section
        if (snapshots.isNotEmpty()) {
            item {
                Text(
                    text = "SAVED SPEC SNAPSHOTS (${snapshots.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.cyan
                )
            }
            items(snapshots, key = { "snap_${it.id}" }) { snap ->
                CockpitCard(
                    onClick = { previewSnapshot = snap },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_card_${snap.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = snap.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Health ${snap.healthScore} • CPU ${snap.cpuUsagePercent.toInt()}% • RAM ${snap.ramUsagePercent.toInt()}% • Batt ${snap.batteryLevel}% (${String.format(Locale.US, "%.1f°C", snap.batteryTempC)})",
                                style = TelemetryMonoSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteSnapshot(snap.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete snapshot",
                                tint = palette.mutedText
                            )
                        }
                    }
                }
            }
        }
    }
}
