package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BenchmarkReferenceDevice
import com.example.data.model.SensorSample
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTelemetryPalette
import com.example.ui.theme.TelemetryMonoSmall
import com.example.ui.theme.TelemetryNumberLarge
import kotlin.math.max

@Composable
fun CockpitCard(
    modifier: Modifier = Modifier,
    accentGlow: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalTelemetryPalette.current
    val shape = RoundedCornerShape(20.dp)
    val borderColor = accentGlow?.copy(alpha = 0.42f) ?: palette.bezel
    val baseModifier = modifier
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                    MaterialTheme.colorScheme.surface
                )
            )
        )
        .border(BorderStroke(1.dp, borderColor), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(modifier = baseModifier) {
        content()
    }
}

@Composable
fun SignalPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HealthScoreRing(
    score: Int,
    statusLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp
) {
    val palette = LocalTelemetryPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "health_ring"
    )
    val ringColor = when {
        score >= 85 -> palette.emerald
        score >= 68 -> palette.cyan
        score >= 52 -> palette.amber
        else -> palette.crimson
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer subtle instrument tick track
            drawArc(
                color = palette.bezel.copy(alpha = 0.65f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Soft glow halo
            drawArc(
                color = ringColor.copy(alpha = 0.22f),
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx + 6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Primary luminous sweep arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(palette.cyan, ringColor, palette.emerald, palette.cyan)
                ),
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = TelemetryNumberLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = statusLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = ringColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TelemetrySparklineChart(
    samples: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    minValue: Float? = null,
    maxValue: Float? = null,
    showZeroAxis: Boolean = false
) {
    val palette = LocalTelemetryPalette.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle telemetry gridlines
        val gridLines = 3
        for (i in 1..gridLines) {
            val y = h * (i.toFloat() / (gridLines + 1))
            drawLine(
                color = palette.bezel.copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        if (samples.size < 2) {
            // Flat baseline pulse when warming up
            drawLine(
                color = lineColor.copy(alpha = 0.5f),
                start = Offset(0f, h * 0.6f),
                end = Offset(w, h * 0.6f),
                strokeWidth = 2.dp.toPx()
            )
            return@Canvas
        }

        val minY = minValue ?: (samples.minOrNull() ?: 0f)
        val rawMax = maxValue ?: (samples.maxOrNull() ?: 100f)
        val maxY = if (rawMax - minY < 1f) minY + 10f else rawMax
        val range = (maxY - minY).coerceAtLeast(0.01f)

        fun mapY(v: Float): Float {
            val norm = ((v - minY) / range).coerceIn(0f, 1f)
            return h - (norm * (h - 10.dp.toPx()) + 5.dp.toPx())
        }

        if (showZeroAxis && minY < 0f && maxY > 0f) {
            val zeroY = mapY(0f)
            drawLine(
                color = palette.mutedText.copy(alpha = 0.6f),
                start = Offset(0f, zeroY),
                end = Offset(w, zeroY),
                strokeWidth = 1.dp.toPx()
            )
        }

        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = mapY(value)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevY = mapY(samples[idx - 1])
                val cx = (prevX + x) / 2f
                linePath.cubicTo(cx, prevY, cx, y, x, y)
                fillPath.cubicTo(cx, prevY, cx, y, x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.30f),
                    lineColor.copy(alpha = 0.02f)
                )
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Live trailing beacon dot
        val lastY = mapY(samples.last())
        drawCircle(
            color = lineColor.copy(alpha = 0.30f),
            radius = 6.dp.toPx(),
            center = Offset(w - 2.dp.toPx(), lastY)
        )
        drawCircle(
            color = lineColor,
            radius = 3.dp.toPx(),
            center = Offset(w - 2.dp.toPx(), lastY)
        )
    }
}

@Composable
fun CoreEqualizerBars(
    curFreqsMhz: List<Int>,
    maxFreqsMhz: List<Int>,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    if (curFreqsMhz.isEmpty()) return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        curFreqsMhz.forEachIndexed { index, cur ->
            val max = maxFreqsMhz.getOrElse(index) { cur }.coerceAtLeast(1000)
            val ratio = if (cur > 0) (cur.toFloat() / max.toFloat()).coerceIn(0.12f, 1f) else 0.25f
            val animRatio by animateFloatAsState(
                targetValue = ratio,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "core_$index"
            )
            val barColor = when {
                animRatio > 0.82f -> palette.amber
                animRatio > 0.55f -> palette.cyan
                else -> palette.emerald
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.bezel.copy(alpha = 0.38f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((42f * animRatio).dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(barColor, barColor.copy(alpha = 0.45f))
                                )
                            )
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "C$index",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.mutedText
                )
            }
        }
    }
}

@Composable
fun SensorOscilloscopeChart(
    samples: List<SensorSample>,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Oscilloscope reticle grid
        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(palette.bezel.copy(alpha = 0.5f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
        }
        for (i in 1..5) {
            val x = w * (i / 6f)
            drawLine(palette.bezel.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, h), 1.dp.toPx())
        }

        if (samples.size < 2) return@Canvas

        val allVals = samples.flatMap { listOf(it.x, it.y, it.z) }
        val maxAbs = max(1f, allVals.maxOfOrNull { kotlin.math.abs(it) } ?: 10f) * 1.15f
        val stepX = w / (samples.size - 1).coerceAtLeast(1)

        fun drawTrace(selector: (SensorSample) -> Float, color: Color) {
            val path = Path()
            samples.forEachIndexed { idx, s ->
                val x = idx * stepX
                val norm = (selector(s) / maxAbs).coerceIn(-1f, 1f)
                val y = (h / 2f) - (norm * (h / 2f - 8.dp.toPx()))
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        drawTrace({ it.x }, palette.cyan)
        drawTrace({ it.y }, palette.emerald)
        drawTrace({ it.z }, palette.amber)
    }
}

enum class BenchmarkMetricFilter(val label: String) {
    COMPOSITE("Composite"),
    MULTI_CORE("Multi-Core"),
    SINGLE_CORE("Single-Core"),
    MEMORY("Memory")
}

@Composable
fun BenchmarkComparisonChart(
    devices: List<BenchmarkReferenceDevice>,
    metric: BenchmarkMetricFilter,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelemetryPalette.current
    if (devices.isEmpty()) return

    fun scoreFor(d: BenchmarkReferenceDevice): Int = when (metric) {
        BenchmarkMetricFilter.COMPOSITE -> d.compositeScore
        BenchmarkMetricFilter.MULTI_CORE -> d.multiCoreScore
        BenchmarkMetricFilter.SINGLE_CORE -> d.singleCoreScore
        BenchmarkMetricFilter.MEMORY -> d.memoryScore
    }

    val sorted = devices.sortedByDescending { scoreFor(it) }
    val maxScore = (sorted.maxOfOrNull { scoreFor(it) } ?: 1000).coerceAtLeast(1)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        sorted.forEachIndexed { index, device ->
            val score = scoreFor(device)
            val fraction by animateFloatAsState(
                targetValue = (score.toFloat() / maxScore.toFloat()).coerceIn(0.08f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessLow),
                label = "bench_bar_${device.name}"
            )
            val barBrush = if (device.isCurrentDevice) {
                Brush.horizontalGradient(listOf(palette.cyan, palette.emerald))
            } else {
                Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.outlineVariant,
                        palette.violet.copy(alpha = 0.65f)
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "#${index + 1}",
                            style = TelemetryMonoSmall,
                            color = if (device.isCurrentDevice) palette.cyan else palette.mutedText,
                            modifier = Modifier.width(26.dp)
                        )
                        Column {
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (device.isCurrentDevice) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (device.isCurrentDevice) palette.cyan else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = device.chipset,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "%,d".format(score),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (device.isCurrentDevice) palette.emerald else MaterialTheme.colorScheme.onSurface
                    )
                }

                // Sleek bar track
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    drawRoundRect(
                        color = palette.bezel.copy(alpha = 0.45f),
                        size = size,
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        brush = barBrush,
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}
