package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CameraLensInfo
import com.example.data.model.DeviceSpecProfile
import com.example.data.model.InspectCategory
import com.example.ui.components.CockpitCard
import com.example.ui.components.SignalPill
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall

@Composable
fun InspectScreen(
    profile: DeviceSpecProfile,
    selectedCategory: InspectCategory?,
    onSelectCategory: (InspectCategory?) -> Unit,
    onOpenBatteryHealth: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }

    val filteredSections = remember(profile, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        profile.sections
            .filter { selectedCategory == null || it.category == selectedCategory }
            .mapNotNull { section ->
                if (q.isEmpty()) {
                    section
                } else {
                    val matchedRows = section.rows.filter {
                        it.label.lowercase().contains(q) || it.value.lowercase().contains(q)
                    }
                    if (matchedRows.isNotEmpty() || section.title.lowercase().contains(q)) {
                        section.copy(rows = matchedRows.ifEmpty { section.rows })
                    } else null
                }
            }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("inspect_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "HARDWARE SPECIFICATION PROBE",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.cyan
                )
                Text(
                    text = "Deep Inspector",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.inspect_search_hint),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search specs",
                            tint = palette.cyan
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.cyan,
                        unfocusedBorderColor = palette.bezel,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inspect_search_field")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.cyan.copy(alpha = 0.2f),
                                selectedLabelColor = palette.cyan
                            ),
                            modifier = Modifier.testTag("inspect_chip_all")
                        )
                    }
                    items(InspectCategory.entries) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { onSelectCategory(if (selectedCategory == category) null else category) },
                            label = { Text(category.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.cyan.copy(alpha = 0.2f),
                                selectedLabelColor = palette.cyan
                            ),
                            modifier = Modifier.testTag("inspect_chip_${category.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Camera Lens Visual Cards when viewing Camera or All (without active narrow search)
        if ((selectedCategory == null || selectedCategory == InspectCategory.CAMERA) &&
            searchQuery.isBlank() &&
            profile.cameraLenses.isNotEmpty()
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "OPTICAL LENS ARRAY (${profile.cameraLenses.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.emerald
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(profile.cameraLenses) { lens ->
                            CameraLensCard(lens)
                        }
                    }
                }
            }
        }

        // Deep Battery Health Shortcut when viewing Power
        if (selectedCategory == InspectCategory.BATTERY) {
            item {
                CockpitCard(
                    accentGlow = palette.emerald,
                    onClick = onOpenBatteryHealth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inspect_open_battery_health")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LIVE POWER & THERMAL MONITOR",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.emerald
                            )
                            Text(
                                text = "Open real-time wattage graphs, discharge rate & temperature alerts →",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        items(filteredSections, key = { it.category.name }) { section ->
            CockpitCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inspect_section_${section.category.name.lowercase()}")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = iconForCategory(section.category),
                            contentDescription = section.title,
                            tint = palette.cyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = section.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    section.rows.forEachIndexed { idx, row ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = palette.bezel.copy(alpha = 0.45f),
                                thickness = 0.5.dp
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboard.setText(AnnotatedString("${row.label.trim()}: ${row.value}"))
                                    onShowMessage("Copied ${row.label.trim()}")
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.45f)
                            )
                            Row(
                                modifier = Modifier.weight(0.55f),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.value,
                                    style = TelemetryMonoSmall.copy(
                                        fontWeight = if (row.accent) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (row.accent) palette.cyan else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy ${row.label}",
                                    tint = palette.mutedText.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraLensCard(lens: CameraLensInfo) {
    val palette = LocalTelemetryPalette.current
    CockpitCard(
        accentGlow = if (lens.facing == "Rear") palette.cyan else palette.emerald,
        modifier = Modifier.size(width = 196.dp, height = 148.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SignalPill(
                    text = "${lens.facing.uppercase()} #${lens.cameraId}",
                    color = if (lens.facing == "Rear") palette.cyan else palette.emerald
                )
                Text(
                    text = lens.apertures,
                    style = TelemetryMonoSmall,
                    color = palette.amber
                )
            }
            Column {
                Text(
                    text = lens.megapixels,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${lens.focalLengths} • ${lens.maxDigitalZoom} zoom",
                    style = TelemetryMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${lens.hardwareLevel}${if (lens.supportsRaw) " • RAW" else ""}${if (lens.supportsOis) " • OIS" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.cyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun iconForCategory(category: InspectCategory): ImageVector = when (category) {
    InspectCategory.SOC_SYSTEM -> Icons.Default.Memory
    InspectCategory.DISPLAY -> Icons.Default.Smartphone
    InspectCategory.CAMERA -> Icons.Default.CameraAlt
    InspectCategory.GPU_CODECS -> Icons.Default.Videocam
    InspectCategory.BATTERY -> Icons.Default.BatteryChargingFull
    InspectCategory.NETWORK -> Icons.Default.Wifi
}
