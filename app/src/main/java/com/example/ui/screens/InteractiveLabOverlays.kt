package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.HardwareSensorInfo
import com.example.data.model.HardwareTestId
import com.example.data.model.HardwareTestStatus
import com.example.data.model.SensorSample
import com.example.ui.components.CockpitCard
import com.example.ui.components.SensorOscilloscopeChart
import com.example.ui.components.SignalPill
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall
import com.example.ui.theme.TelemetryNumberLarge
import com.example.ui.theme.TelemetryNumberMedium
import kotlinx.coroutines.Job
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.roundToInt

@Composable
fun InteractiveHardwareTestOverlay(
    testId: HardwareTestId,
    torchEnabled: Boolean,
    torchError: String?,
    audioPlayingChannel: Int?,
    onTriggerHaptic: (Int) -> Boolean,
    onPlayAudio: (Int) -> Unit,
    onToggleTorch: () -> Unit,
    onTurnOffTorch: () -> Unit,
    onObserveOrientation: ((SensorSample?, SensorSample?) -> Unit) -> Job,
    onRecordResult: (HardwareTestId, HardwareTestStatus) -> Unit,
    onClose: () -> Unit
) {
    BackHandler {
        onTurnOffTorch()
        onClose()
    }

    when (testId) {
        HardwareTestId.DISPLAY -> DisplayUniformityOverlay(
            onVerdict = { status ->
                onRecordResult(testId, status)
                onClose()
            },
            onClose = onClose
        )

        HardwareTestId.MULTITOUCH -> MultiTouchTestOverlay(
            onVerdict = { status ->
                onRecordResult(testId, status)
                onClose()
            },
            onClose = onClose
        )

        HardwareTestId.HAPTICS -> StandardLabTestShell(
            title = testId.title,
            subtitle = "Tap each pulse profile to verify the haptic actuator.",
            onVerdict = { onRecordResult(testId, it); onClose() },
            onClose = onClose
        ) {
            var lastFeedback by remember { mutableStateOf("Tap any pattern below") }
            val patterns = listOf("Crisp Tick (45ms)", "Heavy Click (180ms)", "Harmonic Wave Pulse")
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = lastFeedback,
                    style = TelemetryMonoSmall,
                    color = LocalTelemetryPalette.current.cyan
                )
                patterns.forEachIndexed { idx, label ->
                    Button(
                        onClick = {
                            val ok = onTriggerHaptic(idx)
                            lastFeedback = if (ok) "Dispatched: $label" else "No vibrator hardware reported"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("haptic_pattern_$idx"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Vibration, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        }

        HardwareTestId.AUDIO -> StandardLabTestShell(
            title = testId.title,
            subtitle = "Plays synthesized clean PCM sine sweeps to test stereo balance.",
            onVerdict = { onRecordResult(testId, it); onClose() },
            onClose = onClose
        ) {
            val palette = LocalTelemetryPalette.current
            val channels = listOf(0 to "Left Channel (440–660 Hz)", 1 to "Right Channel (660–880 Hz)", 2 to "Stereo Dual Sweep")
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                channels.forEach { (ch, label) ->
                    val playing = audioPlayingChannel == ch
                    Button(
                        onClick = { onPlayAudio(ch) },
                        enabled = audioPlayingChannel == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("audio_channel_$ch"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (playing) palette.emerald else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (playing) "Playing Sweep..." else label)
                    }
                }
            }
        }

        HardwareTestId.ORIENTATION -> OrientationBubbleOverlay(
            onObserveOrientation = onObserveOrientation,
            onVerdict = { onRecordResult(testId, it); onClose() },
            onClose = onClose
        )

        HardwareTestId.TORCH -> {
            DisposableEffect(Unit) {
                onDispose { onTurnOffTorch() }
            }
            StandardLabTestShell(
                title = testId.title,
                subtitle = "Toggle the rear camera LED flash to verify hardware torch output.",
                onVerdict = { onTurnOffTorch(); onRecordResult(testId, it); onClose() },
                onClose = { onTurnOffTorch(); onClose() }
            ) {
                val palette = LocalTelemetryPalette.current
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Button(
                        onClick = onToggleTorch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("torch_toggle_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (torchEnabled) palette.amber else palette.cyan
                        )
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Default.FlashlightOff else Icons.Default.FlashlightOn,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (torchEnabled) "Turn Torch OFF" else "Turn Torch ON")
                    }
                    if (torchError != null) {
                        Text(
                            text = torchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.crimson
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayUniformityOverlay(
    onVerdict: (HardwareTestStatus) -> Unit,
    onClose: () -> Unit
) {
    val patterns = listOf(
        "PURE RED" to Color(0xFFFF0000),
        "PURE GREEN" to Color(0xFF00FF00),
        "PURE BLUE" to Color(0xFF0000FF),
        "PURE WHITE" to Color(0xFFFFFFFF),
        "TRUE BLACK (OLED)" to Color(0xFF000000),
        "SPECTRUM GRADIENT" to Color.Unspecified
    )
    var index by remember { mutableIntStateOf(0) }
    val (label, color) = patterns[index]
    val bgModifier = if (color == Color.Unspecified) {
        Modifier.background(
            Brush.verticalGradient(
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta)
            )
        )
    } else {
        Modifier.background(color)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(bgModifier)
            .clickable { index = (index + 1) % patterns.size }
            .safeDrawingPadding()
            .padding(16.dp)
            .testTag("display_test_overlay")
    ) {
        Surface(
            modifier = Modifier.align(Alignment.TopCenter),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xCC080B12)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "$label (${index + 1}/${patterns.size}) — Tap screen to cycle",
                    style = TelemetryMonoSmall,
                    color = Color.White
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xE0080B12)
        ) {
            VerdictActionRow(
                onPass = { onVerdict(HardwareTestStatus.PASSED) },
                onFail = { onVerdict(HardwareTestStatus.FAILED) },
                onCancel = onClose,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun MultiTouchTestOverlay(
    onVerdict: (HardwareTestStatus) -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalTelemetryPalette.current
    var activePointers by remember { mutableStateOf<Map<Long, Offset>>(emptyMap()) }
    var maxSimultaneous by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val map = mutableMapOf<Long, Offset>()
                        event.changes.forEach { change ->
                            if (change.pressed) {
                                map[change.id.value] = change.position
                            }
                        }
                        activePointers = map
                        if (map.size > maxSimultaneous) maxSimultaneous = map.size
                    }
                }
            }
            .safeDrawingPadding()
            .testTag("multitouch_test_overlay")
    ) {
        val touchColors = listOf(palette.cyan, palette.emerald, palette.amber, palette.violet, palette.crimson)
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle crosshair grid
            val step = 48.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(palette.bezel.copy(alpha = 0.25f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(palette.bezel.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                y += step
            }

            activePointers.entries.forEachIndexed { idx, (_, pos) ->
                val c = touchColors[idx % touchColors.size]
                drawLine(c.copy(alpha = 0.45f), Offset(0f, pos.y), Offset(size.width, pos.y), 1.dp.toPx())
                drawLine(c.copy(alpha = 0.45f), Offset(pos.x, 0f), Offset(pos.x, size.height), 1.dp.toPx())
                drawCircle(c.copy(alpha = 0.25f), radius = 44.dp.toPx(), center = pos)
                drawCircle(c, radius = 26.dp.toPx(), center = pos, style = Stroke(width = 3.dp.toPx()))
            }
        }

        CockpitCard(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("MULTI-TOUCH MATRIX", style = MaterialTheme.typography.labelMedium, color = palette.cyan)
                    Text("Touch with multiple fingers simultaneously", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${activePointers.size} ACTIVE", style = TelemetryNumberMedium, color = palette.emerald)
                    Text("PEAK: $maxSimultaneous", style = TelemetryMonoSmall, color = palette.amber)
                }
            }
        }

        CockpitCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            VerdictActionRow(
                onPass = { onVerdict(HardwareTestStatus.PASSED) },
                onFail = { onVerdict(HardwareTestStatus.FAILED) },
                onCancel = onClose,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun OrientationBubbleOverlay(
    onObserveOrientation: ((SensorSample?, SensorSample?) -> Unit) -> Job,
    onVerdict: (HardwareTestStatus) -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalTelemetryPalette.current
    var accel by remember { mutableStateOf<SensorSample?>(null) }
    var mag by remember { mutableStateOf<SensorSample?>(null) }

    DisposableEffect(Unit) {
        val job = onObserveOrientation { a, m ->
            accel = a
            mag = m
        }
        onDispose { job.cancel() }
    }

    val pitchDeg = accel?.let { (atan2(it.y.toDouble(), it.z.toDouble()) * 180.0 / Math.PI).roundToInt() } ?: 0
    val rollDeg = accel?.let { (atan2(it.x.toDouble(), it.z.toDouble()) * 180.0 / Math.PI).roundToInt() } ?: 0
    val headingDeg = mag?.let {
        val deg = (atan2(it.y.toDouble(), it.x.toDouble()) * 180.0 / Math.PI).roundToInt()
        (deg + 360) % 360
    }

    StandardLabTestShell(
        title = HardwareTestId.ORIENTATION.title,
        subtitle = "Tilt and rotate the device to verify live accelerometer and magnetometer response.",
        onVerdict = onVerdict,
        onClose = onClose
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Canvas(modifier = Modifier.size(180.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f - 8.dp.toPx()
                drawCircle(palette.bezel, radius = maxR, center = center, style = Stroke(2.dp.toPx()))
                drawCircle(palette.bezel.copy(alpha = 0.5f), radius = maxR * 0.5f, center = center, style = Stroke(1.dp.toPx()))
                drawLine(palette.bezel, Offset(center.x - maxR, center.y), Offset(center.x + maxR, center.y), 1.dp.toPx())
                drawLine(palette.bezel, Offset(center.x, center.y - maxR), Offset(center.x, center.y + maxR), 1.dp.toPx())

                val ax = ((accel?.x ?: 0f) / 9.81f).coerceIn(-1f, 1f)
                val ay = ((accel?.y ?: 0f) / 9.81f).coerceIn(-1f, 1f)
                val bubblePos = Offset(center.x - ax * (maxR - 18.dp.toPx()), center.y + ay * (maxR - 18.dp.toPx()))
                val isLevel = kotlin.math.abs(ax) < 0.08f && kotlin.math.abs(ay) < 0.08f
                val bubbleColor = if (isLevel) palette.emerald else palette.cyan
                drawCircle(bubbleColor.copy(alpha = 0.3f), radius = 22.dp.toPx(), center = bubblePos)
                drawCircle(bubbleColor, radius = 14.dp.toPx(), center = bubblePos)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ROLL", style = MaterialTheme.typography.labelSmall, color = palette.mutedText)
                    Text("${rollDeg}°", style = TelemetryNumberMedium, color = palette.cyan)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PITCH", style = MaterialTheme.typography.labelSmall, color = palette.mutedText)
                    Text("${pitchDeg}°", style = TelemetryNumberMedium, color = palette.emerald)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("HEADING", style = MaterialTheme.typography.labelSmall, color = palette.mutedText)
                    Text(headingDeg?.let { "${it}°" } ?: "N/A", style = TelemetryNumberMedium, color = palette.amber)
                }
            }
        }
    }
}

@Composable
private fun StandardLabTestShell(
    title: String,
    subtitle: String,
    onVerdict: (HardwareTestStatus) -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalTelemetryPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("INTERACTIVE SELF-TEST", style = MaterialTheme.typography.labelSmall, color = palette.cyan)
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(18.dp)) {
                    content()
                }
            }
        }

        CockpitCard(modifier = Modifier.fillMaxWidth()) {
            VerdictActionRow(
                onPass = { onVerdict(HardwareTestStatus.PASSED) },
                onFail = { onVerdict(HardwareTestStatus.FAILED) },
                onCancel = onClose,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun VerdictActionRow(
    onPass: () -> Unit,
    onFail: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.height(48.dp)
        ) {
            Text("Exit")
        }
        Button(
            onClick = onFail,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("test_verdict_fail"),
            colors = ButtonDefaults.buttonColors(containerColor = palette.crimson)
        ) {
            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.test_flag_issue))
        }
        Button(
            onClick = onPass,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("test_verdict_pass"),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.emerald,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.test_pass))
        }
    }
}

@Composable
fun SensorOscilloscopeOverlay(
    sensor: HardwareSensorInfo,
    samples: List<SensorSample>,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val palette = LocalTelemetryPalette.current
    val latest = samples.lastOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(16.dp)
            .testTag("sensor_oscilloscope_overlay"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Oscilloscope")
                }
                Column {
                    Text(sensor.typeLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = palette.cyan)
                    Text(sensor.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            SignalPill("LIVE", palette.emerald)
        }

        CockpitCard(accentGlow = palette.cyan, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("3-AXIS OSCILLOSCOPE WAVEFORM", style = MaterialTheme.typography.labelMedium, color = palette.cyan)
                Spacer(Modifier.height(10.dp))
                SensorOscilloscopeChart(
                    samples = samples,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AxisReadout("X-AXIS", latest?.x, palette.cyan)
                    AxisReadout("Y-AXIS", latest?.y, palette.emerald)
                    AxisReadout("Z-AXIS", latest?.z, palette.amber)
                }
            }
        }

        CockpitCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("SENSOR HARDWARE METADATA", style = MaterialTheme.typography.labelMedium, color = palette.cyan)
                MetaRow("Vendor", sensor.vendor)
                MetaRow("Power Draw", String.format(Locale.US, "%.2f mA", sensor.powerMa))
                MetaRow("Max Range", String.format(Locale.US, "%.2f", sensor.maxRange))
                MetaRow("Resolution", String.format(Locale.US, "%.5f", sensor.resolution))
            }
        }
    }
}

@Composable
private fun AxisReadout(label: String, value: Float?, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        Text(
            text = value?.let { String.format(Locale.US, "%+.2f", it) } ?: "--",
            style = TelemetryNumberLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = TelemetryMonoSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
