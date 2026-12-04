package com.cpuYteam.cpuycheapdeviceedition.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One reading on a time chart. */
data class TimePoint(val seconds: Long, val value: Float)

/**
 * A line chart over a fixed time window.
 *
 * The window is fixed by the caller rather than by the data, so a chart covering the last six hours
 * still looks like six hours when the app has only been recording for ten minutes — the line simply
 * starts near the right edge, which is the honest picture.
 *
 * Stretches where nothing was recorded (the app closed, the phone off) break the line instead of
 * being bridged by a straight segment that never happened.
 */
@Composable
fun TimeChart(
    points: List<TimePoint>,
    windowStart: Long,
    windowEnd: Long,
    minValue: Float,
    maxValue: Float,
    tint: Color,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
    gapSeconds: Long = 300L,
    bands: List<LongRange> = emptyList(),
) {
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val bandColor = tint.copy(alpha = 0.13f)
    val span = (windowEnd - windowStart).coerceAtLeast(1L).toFloat()
    val range = (maxValue - minValue).takeIf { it > 0.0001f } ?: 1f

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        fun x(seconds: Long): Float =
            ((seconds - windowStart) / span).coerceIn(0f, 1f) * size.width

        fun y(value: Float): Float =
            size.height - ((value - minValue) / range).coerceIn(0f, 1f) * size.height

        // Shaded periods sit behind everything — on the battery chart these are charging sessions.
        bands.forEach { band ->
            val left = x(band.first)
            val right = x(band.last)
            if (right > left) {
                drawRect(
                    color = bandColor,
                    topLeft = Offset(left, 0f),
                    size = androidx.compose.ui.geometry.Size(right - left, size.height),
                )
            }
        }

        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
        listOf(0f, 0.5f, 1f).forEach { fraction ->
            val lineY = size.height * fraction
            drawLine(
                color = gridColor,
                start = Offset(0f, lineY),
                end = Offset(size.width, lineY),
                strokeWidth = 1f,
                pathEffect = if (fraction == 0.5f) dash else null,
            )
        }

        if (points.isEmpty()) return@Canvas

        // Split into runs of samples that are actually contiguous in time.
        val runs = mutableListOf<MutableList<TimePoint>>()
        points.forEach { point ->
            val last = runs.lastOrNull()?.lastOrNull()
            if (last == null || point.seconds - last.seconds > gapSeconds) {
                runs.add(mutableListOf(point))
            } else {
                runs.last().add(point)
            }
        }

        runs.forEach { run ->
            if (run.size == 1) {
                drawCircle(color = tint, radius = 2.5f, center = Offset(x(run[0].seconds), y(run[0].value)))
                return@forEach
            }

            val line = Path()
            val area = Path()
            run.forEachIndexed { index, point ->
                val px = x(point.seconds)
                val py = y(point.value)
                if (index == 0) {
                    line.moveTo(px, py)
                    area.moveTo(px, size.height)
                    area.lineTo(px, py)
                } else {
                    line.lineTo(px, py)
                    area.lineTo(px, py)
                }
            }
            area.lineTo(x(run.last().seconds), size.height)
            area.close()

            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.02f)),
                ),
            )
            drawPath(
                path = line,
                color = tint,
                style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/**
 * A chart with its title, current reading, value axis and time axis — the unit the History screen
 * is built out of.
 */
@Composable
fun ChartPanel(
    title: String,
    currentText: String,
    maxLabel: String,
    minLabel: String,
    startLabel: String,
    endLabel: String,
    points: List<TimePoint>,
    windowStart: Long,
    windowEnd: Long,
    minValue: Float,
    maxValue: Float,
    tint: Color,
    modifier: Modifier = Modifier,
    footnote: String? = null,
    bands: List<LongRange> = emptyList(),
) {
    PanelCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = currentText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.width(46.dp).height(112.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                AxisLabel(maxLabel)
                AxisLabel(minLabel)
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                TimeChart(
                    points = points,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    minValue = minValue,
                    maxValue = maxValue,
                    tint = tint,
                    bands = bands,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(54.dp))
            AxisLabel(startLabel, Modifier.weight(1f))
            AxisLabel(endLabel, Modifier.weight(1f), align = TextAlign.End)
        }

        if (footnote != null) {
            Text(
                text = footnote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AxisLabel(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.End) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        modifier = modifier,
    )
}
