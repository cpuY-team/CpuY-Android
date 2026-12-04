package com.cpuYteam.cpuycheapdeviceedition.screens

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.HistoryStore
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import com.cpuYteam.cpuycheapdeviceedition.system.decimal
import com.cpuYteam.cpuycheapdeviceedition.system.formatDuration
import com.cpuYteam.cpuycheapdeviceedition.system.formatMHz
import com.cpuYteam.cpuycheapdeviceedition.ui.ChartPanel
import com.cpuYteam.cpuycheapdeviceedition.ui.IconBadge
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.MessageRow
import com.cpuYteam.cpuycheapdeviceedition.ui.PanelCard
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.TimePoint
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val RANGES = listOf(1, 6, 24)

/**
 * What the device has been doing, rather than what it is doing.
 *
 * Everything here is drawn from [HistoryStore] — a day of samples kept on device. The charts share
 * one time window so the four of them line up vertically: a temperature spike sits directly under
 * the battery drop and the clock ramp that caused it.
 */
@Composable
fun HistoryScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var rangeHours by rememberSaveable { mutableIntStateOf(6) }
    var samples by remember { mutableStateOf<List<HistoryStore.Sample>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var windowEnd by remember { mutableStateOf(System.currentTimeMillis() / 1000) }

    LaunchedEffect(rangeHours, reload) {
        while (isActive) {
            val now = System.currentTimeMillis() / 1000
            val loaded = withContext(Dispatchers.IO) {
                // Entering the screen is as good a moment as any to take a reading; the store's own
                // interval check throws it away if one was taken a moment ago.
                HistoryStore.record(context)
                HistoryStore.samples(context, now - rangeHours * 3600L)
            }
            windowEnd = now
            samples = loaded
            delay(30_000)
        }
    }

    val windowStart = windowEnd - rangeHours * 3600L
    val startLabel = clockTime(context, windowStart)
    val endLabel = clockTime(context, windowEnd)

    SubScreen(title = stringResource(R.string.history_title), onBack = onBack, modifier = modifier) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RANGES.forEach { hours ->
                    FilterChip(
                        selected = hours == rangeHours,
                        onClick = { rangeHours = hours },
                        label = {
                            Text(
                                stringResource(
                                    when (hours) {
                                        1 -> R.string.history_range_1h
                                        6 -> R.string.history_range_6h
                                        else -> R.string.history_range_24h
                                    },
                                ),
                            )
                        },
                    )
                }
            }
        }

        if (samples.size < 2) {
            item {
                PanelCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.history_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { SectionCard(footer = stringResource(R.string.history_footer)) { Spacer(Modifier.padding(2.dp)) } }
            return@SubScreen
        }

        // Freshly installed, the charts are a sliver at the right edge of a six-hour window, which
        // reads as broken rather than as empty. Say so until there is enough to look like a graph.
        val recorded = samples.last().epochSeconds - samples.first().epochSeconds
        if (recorded < rangeHours * 3600L / 6) {
            item {
                SectionCard { MessageRow(stringResource(R.string.history_filling)) }
            }
        }

        // MARK: - Battery

        val batteryPoints = samples.filter { it.batteryPercent >= 0 }
            .map { TimePoint(it.epochSeconds, it.batteryPercent.toFloat()) }
        if (batteryPoints.isNotEmpty()) {
            item {
                ChartPanel(
                    title = stringResource(R.string.history_battery),
                    currentText = "${samples.last().batteryPercent}%",
                    maxLabel = "100%",
                    minLabel = "0%",
                    startLabel = startLabel,
                    endLabel = endLabel,
                    points = batteryPoints,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    minValue = 0f,
                    maxValue = 100f,
                    tint = Tint.Green,
                    bands = chargingBands(samples),
                    footnote = if (samples.any { it.charging }) {
                        stringResource(R.string.history_charging_footnote)
                    } else {
                        null
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // MARK: - Temperature

        val tempSamples = samples.filter { !it.batteryTempC.isNaN() && it.batteryTempC > 0f }
        if (tempSamples.size >= 2) {
            val values = tempSamples.map { it.batteryTempC }
            val low = floor((values.min() - 1f).toDouble()).toFloat()
            val high = ceil((values.max() + 1f).toDouble()).toFloat()
            item {
                ChartPanel(
                    title = stringResource(R.string.history_temperature),
                    currentText = "${decimal(tempSamples.last().batteryTempC.toDouble(), 1)} °C",
                    maxLabel = "${high.roundToInt()}°",
                    minLabel = "${low.roundToInt()}°",
                    startLabel = startLabel,
                    endLabel = endLabel,
                    points = tempSamples.map { TimePoint(it.epochSeconds, it.batteryTempC) },
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    minValue = low,
                    maxValue = high,
                    tint = if (values.max() >= 40f) Tint.Orange else Tint.Teal,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // MARK: - Memory

        item {
            ChartPanel(
                title = stringResource(R.string.history_memory),
                currentText = "${(samples.last().memoryUsedFraction * 100).roundToInt()}%",
                maxLabel = "100%",
                minLabel = "0%",
                startLabel = startLabel,
                endLabel = endLabel,
                points = samples.map { TimePoint(it.epochSeconds, it.memoryUsedFraction * 100f) },
                windowStart = windowStart,
                windowEnd = windowEnd,
                minValue = 0f,
                maxValue = 100f,
                tint = Tint.Indigo,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        // MARK: - Clocks

        val clockSamples = samples.filter { it.cpuPeakMHz > 0 }
        if (clockSamples.size >= 2) {
            val peak = clockSamples.maxOf { it.cpuPeakMHz }
            val ceiling = (ceil(peak / 200.0) * 200).toFloat()
            item {
                ChartPanel(
                    title = stringResource(R.string.history_clock),
                    currentText = formatMHz(clockSamples.last().cpuPeakMHz),
                    maxLabel = formatMHz(ceiling.toInt()),
                    minLabel = "0",
                    startLabel = startLabel,
                    endLabel = endLabel,
                    points = clockSamples.map { TimePoint(it.epochSeconds, it.cpuPeakMHz.toFloat()) },
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    minValue = 0f,
                    maxValue = ceiling,
                    tint = Tint.Orange,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // MARK: - Summary

        item {
            val rate = dischargeRatePerHour(samples)
            val hottest = samples.maxByOrNull { it.thermal.ordinal }?.thermal

            SectionCard(title = stringResource(R.string.section_summary)) {
                InfoRow(
                    stringResource(R.string.history_span),
                    formatDuration(context, recorded),
                    Icons.Filled.Schedule,
                    Tint.Blue,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.history_samples),
                    pluralStringResource(R.plurals.history_samples_value, samples.size, samples.size),
                    Icons.Filled.Numbers,
                    Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.history_drain),
                    rate?.let { stringResource(R.string.history_drain_value, decimal(it, 1)) }
                        ?: stringResource(R.string.history_no_discharge),
                    Icons.AutoMirrored.Filled.TrendingDown,
                    if (rate != null && rate > 15.0) Tint.Orange else Tint.Green,
                )
                // Only meaningful while actually discharging — a projection made mid-charge is noise.
                val level = samples.last().batteryPercent
                if (rate != null && rate > 0.0 && level > 0 && !samples.last().charging) {
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.history_time_left),
                        formatDuration(context, ((level / rate) * 3600).toLong()),
                        Icons.Filled.BatteryFull,
                        Tint.Green,
                    )
                }
                if (tempSamples.isNotEmpty()) {
                    RowDivider()
                    val peakTemp = tempSamples.maxOf { it.batteryTempC }
                    InfoRow(
                        stringResource(R.string.history_peak_temp),
                        "${decimal(peakTemp.toDouble(), 1)} °C",
                        Icons.Filled.Thermostat,
                        if (peakTemp >= 40f) Tint.Orange else Tint.Teal,
                    )
                }
                RowDivider()
                InfoRow(
                    stringResource(R.string.history_peak_memory),
                    "${(samples.maxOf { it.memoryUsedFraction } * 100).roundToInt()}%",
                    Icons.Filled.Memory,
                    Tint.Indigo,
                )
                if (clockSamples.isNotEmpty()) {
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.history_peak_clock),
                        formatMHz(clockSamples.maxOf { it.cpuPeakMHz }),
                        Icons.Filled.Speed,
                        Tint.Orange,
                    )
                }
                if (hottest != null && hottest != SystemStats.Thermal.UNKNOWN) {
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.history_hottest),
                        SystemStats.thermalText(context, hottest),
                        Icons.Filled.Thermostat,
                        if (hottest == SystemStats.Thermal.NONE) Tint.Green else Tint.Orange,
                    )
                }
            }
        }

        item {
            SectionCard(footer = stringResource(R.string.history_footer)) {
                ActionRow(
                    label = stringResource(R.string.history_clear),
                    onClick = {
                        HistoryStore.clear(context)
                        samples = emptyList()
                        reload++
                    },
                )
            }
        }
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = Icons.Filled.DeleteSweep, tint = Tint.Red)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = Tint.Red)
        }
    }
}

/** Runs of consecutive samples where the phone was on a charger. */
private fun chargingBands(samples: List<HistoryStore.Sample>): List<LongRange> {
    val bands = mutableListOf<LongRange>()
    var start: Long? = null
    var last: Long? = null
    samples.forEach { sample ->
        if (sample.charging) {
            if (start == null) start = sample.epochSeconds
            last = sample.epochSeconds
        } else if (start != null) {
            bands.add(start!!..(last ?: start!!))
            start = null
            last = null
        }
    }
    start?.let { bands.add(it..(last ?: it)) }
    return bands
}

/**
 * Percent lost per hour, across the stretches where the phone was genuinely discharging.
 *
 * Charging periods, gaps where nothing was recorded, and the occasional upward blip a battery
 * gauge reports while idle are all skipped, so the figure reflects real drain rather than the
 * difference between the first and last reading.
 */
private fun dischargeRatePerHour(samples: List<HistoryStore.Sample>): Double? {
    var dropped = 0.0
    var hours = 0.0
    for (index in 1 until samples.size) {
        val previous = samples[index - 1]
        val current = samples[index]
        if (previous.charging || current.charging) continue
        if (previous.batteryPercent < 0 || current.batteryPercent < 0) continue
        val seconds = current.epochSeconds - previous.epochSeconds
        if (seconds <= 0 || seconds > HistoryStore.GAP_SECONDS) continue
        val delta = previous.batteryPercent - current.batteryPercent
        if (delta < 0) continue
        dropped += delta
        hours += seconds / 3600.0
    }
    // Under a few minutes of usable data the figure swings wildly; better to say nothing.
    if (hours < 0.08 || dropped <= 0.0) return null
    return dropped / hours
}

private fun clockTime(context: Context, epochSeconds: Long): String =
    DateFormat.getTimeFormat(context).format(Date(epochSeconds * 1000))
        .let { it.ifBlank { String.format(Locale.getDefault(), "%d", epochSeconds) } }
