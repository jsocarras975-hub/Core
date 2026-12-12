package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiChatMessage
import com.example.data.model.AiChatStreamState
import com.example.data.model.AiHealthReport
import com.example.data.model.AiReportUiState
import com.example.ui.components.CockpitCard
import com.example.ui.components.SignalPill
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryNumberLarge

@Composable
fun AiPulseScreen(
    reportState: AiReportUiState,
    chatMessages: List<AiChatMessage>,
    chatStreamState: AiChatStreamState,
    onGenerateAudit: () -> Unit,
    onAskQuestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    var promptInput by remember { mutableStateOf("") }
    val quickPrompts = listOf(
        "How is my battery & thermal health?",
        "Can this handle heavy 3D gaming?",
        "Top 3 ways to reduce drain?"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("ai_pulse_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner Card with generated silicon telemetry artwork
        item {
            CockpitCard(
                accentGlow = palette.cyan,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_cockpit_ai_banner_1797059290735),
                        contentDescription = "CorePulse AI Telemetry Engine",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xEE080B12),
                                        Color(0xB8080B12),
                                        Color(0x40080B12)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SignalPill("GEMINI DIAGNOSTICS", palette.cyan)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.ai_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Real-time silicon, battery & thermal analysis grounded in live telemetry.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(0.75f)
                            )
                        }

                        Button(
                            onClick = onGenerateAudit,
                            enabled = reportState !is AiReportUiState.Loading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.cyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_generate_audit_button")
                        ) {
                            Icon(
                                imageVector = if (reportState is AiReportUiState.Success) Icons.Default.Refresh else Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (reportState is AiReportUiState.Success) {
                                    stringResource(R.string.ai_regenerate_audit)
                                } else {
                                    stringResource(R.string.ai_generate_audit)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Structured AI Health Audit State
        when (reportState) {
            AiReportUiState.Idle -> {
                item {
                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("READY FOR TELEMETRY AUDIT", style = MaterialTheme.typography.labelMedium, color = palette.emerald)
                            Text(
                                text = "Tap 'Run AI Health Audit' above to analyze your SoC, RAM headroom, live battery wattage, thermal headroom, and Lab results.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            AiReportUiState.Loading -> {
                item {
                    CockpitCard(accentGlow = palette.cyan, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = palette.cyan,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text("Analyzing Hardware Telemetry...", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Evaluating CPU, RAM, battery drain, and thermal envelope",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            is AiReportUiState.Error -> {
                item {
                    CockpitCard(accentGlow = palette.crimson, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = palette.crimson)
                                Text("Diagnostic Audit Error", style = MaterialTheme.typography.titleMedium, color = palette.crimson)
                            }
                            Text(
                                text = reportState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = onGenerateAudit,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.crimson)
                            ) {
                                Text("Retry Audit")
                            }
                        }
                    }
                }
            }

            is AiReportUiState.Success -> {
                item {
                    AiHealthReportContent(report = reportState.report)
                }
            }
        }

        // Contextual Ask CorePulse AI Section
        item {
            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ASK COREPULSE AI",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.cyan
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickPrompts) { qp ->
                            AssistChip(
                                onClick = { onAskQuestion(qp) },
                                label = { Text(qp, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }

                    if (chatMessages.isNotEmpty() || chatStreamState !is AiChatStreamState.Idle) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            chatMessages.forEach { msg ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (msg.isUser) palette.cyan.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                        )
                                        .padding(12.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = if (msg.isUser) "YOU" else "COREPULSE AI",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (msg.isUser) palette.cyan else palette.emerald
                                        )
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            when (chatStreamState) {
                                AiChatStreamState.Loading -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.cyan)
                                        Text("Thinking...", style = MaterialTheme.typography.bodySmall, color = palette.cyan)
                                    }
                                }

                                is AiChatStreamState.Streaming -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .padding(12.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("COREPULSE AI • STREAMING", style = MaterialTheme.typography.labelSmall, color = palette.emerald)
                                            Text(chatStreamState.partialText, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }

                                is AiChatStreamState.Error -> {
                                    Text(
                                        text = chatStreamState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.crimson
                                    )
                                }

                                AiChatStreamState.Idle -> Unit
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            placeholder = { Text(stringResource(R.string.ai_ask_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.cyan,
                                unfocusedBorderColor = palette.bezel
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_chat_input")
                        )
                        IconButton(
                            onClick = {
                                if (promptInput.isNotBlank()) {
                                    onAskQuestion(promptInput)
                                    promptInput = ""
                                }
                            },
                            enabled = promptInput.isNotBlank() &&
                                chatStreamState !is AiChatStreamState.Loading &&
                                chatStreamState !is AiChatStreamState.Streaming,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.cyan.copy(alpha = 0.18f))
                                .testTag("ai_chat_send")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send hardware question",
                                tint = palette.cyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiHealthReportContent(report: AiHealthReport) {
    val palette = LocalTelemetryPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CockpitCard(accentGlow = palette.emerald, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("EXECUTIVE VERDICT", style = MaterialTheme.typography.labelMedium, color = palette.emerald)
                        Text(report.overallVerdict, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.emerald.copy(alpha = 0.16f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(report.headlineGrade, style = TelemetryNumberLarge, color = palette.emerald)
                    }
                }
            }
        }

        CockpitCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DiagnosticBriefBlock("BATTERY & POWER", report.batteryAnalysis, palette.amber)
                DiagnosticBriefBlock("THERMAL ENVELOPE", report.thermalAnalysis, palette.cyan)
                DiagnosticBriefBlock("PERFORMANCE & BOTTLENECKS", report.performanceBottlenecks, palette.violet)
            }
        }

        if (report.tips.isNotEmpty()) {
            Text(
                text = "OPTIMIZATION RECOMMENDATIONS",
                style = MaterialTheme.typography.labelMedium,
                color = palette.cyan
            )
            report.tips.forEach { tip ->
                val impactColor = when (tip.impact.lowercase()) {
                    "high" -> palette.emerald
                    "medium" -> palette.cyan
                    else -> palette.amber
                }
                CockpitCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tip.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            SignalPill("${tip.category.uppercase()} • ${tip.impact.uppercase()}", impactColor)
                        }
                        Text(
                            text = tip.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticBriefBlock(title: String, body: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = color)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
