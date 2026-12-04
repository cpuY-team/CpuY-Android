package com.cpuYteam.cpuycheapdeviceedition.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.SensorInfo
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.MessageRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyListScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** The counterpart to the iOS `SensorsView` (CoreMotion), sampled 10× a second. */
@Composable
fun SensorsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Enumerating the sensor bank and resolving every type name is slow enough to stutter the
    // first frame, and none of it changes while the screen is open.
    var inventory by remember { mutableStateOf<List<SensorInfo.Entry>>(emptyList()) }
    LaunchedEffect(Unit) {
        inventory = withContext(Dispatchers.IO) { SensorInfo.all(context) }
    }

    val accelerometer = rememberSensorValues(Sensor.TYPE_ACCELEROMETER)
    val gyroscope = rememberSensorValues(Sensor.TYPE_GYROSCOPE)
    val magnetometer = rememberSensorValues(Sensor.TYPE_MAGNETIC_FIELD)
    val light = rememberSensorValues(Sensor.TYPE_LIGHT)
    val proximity = rememberSensorValues(Sensor.TYPE_PROXIMITY)
    val pressure = rememberSensorValues(Sensor.TYPE_PRESSURE)
    val unavailable = stringResource(R.string.common_unavailable)

    SubScreen(title = stringResource(R.string.sensors_title), onBack = onBack, modifier = modifier) {
        item {
            SectionCard(footer = stringResource(R.string.sensors_footer)) {
                MessageRow(pluralStringResource(R.plurals.sensors_count, inventory.size, inventory.size))
            }
        }

        axisSection(R.string.sensor_accelerometer, accelerometer, "m/s²", Tint.Blue)
        axisSection(R.string.sensor_gyroscope, gyroscope, "rad/s", Tint.Green)
        axisSection(R.string.sensor_magnetometer, magnetometer, "µT", Tint.Orange)

        item {
            SectionCard(title = stringResource(R.string.section_environment)) {
                InfoRow(
                    stringResource(R.string.sensor_ambient_light_row),
                    light?.firstOrNull()?.let { String.format(Locale.getDefault(), "%.0f lx", it) }
                        ?: unavailable,
                    Icons.Filled.LightMode,
                    Tint.Yellow,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sensor_proximity_row),
                    proximity?.firstOrNull()?.let { String.format(Locale.getDefault(), "%.1f cm", it) }
                        ?: unavailable,
                    Icons.Filled.Straighten,
                    Tint.Teal,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sensor_barometer_row),
                    pressure?.firstOrNull()?.let { String.format(Locale.getDefault(), "%.1f hPa", it) }
                        ?: unavailable,
                    Icons.Filled.Compress,
                    Tint.Indigo,
                )
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_all_sensors)) {
                inventory.forEachIndexed { index, entry ->
                    if (index > 0) RowDivider()
                    InfoRow(
                        label = entry.typeName,
                        value = entry.name,
                        icon = Icons.Filled.Sensors,
                        tint = Tint.Gray,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.axisSection(
    @StringRes titleRes: Int,
    values: FloatArray?,
    unit: String,
    tint: Color,
) {
    item {
        SectionCard(title = stringResource(titleRes)) {
            if (values == null) {
                MessageRow(stringResource(R.string.sensors_unavailable))
            } else {
                InfoRow("X", axisText(values, 0, unit), Icons.Filled.SwapHoriz, tint, monospaceValue = true)
                RowDivider()
                InfoRow("Y", axisText(values, 1, unit), Icons.Filled.SwapVert, tint, monospaceValue = true)
                RowDivider()
                InfoRow("Z", axisText(values, 2, unit), Icons.Filled.Height, tint, monospaceValue = true)
            }
        }
    }
}

private fun axisText(values: FloatArray, index: Int, unit: String): String =
    values.getOrNull(index)?.let { String.format(Locale.getDefault(), "%.2f %s", it, unit) } ?: "—"

/**
 * Subscribes to one sensor for as long as the screen is on-screen, and unregisters on the way out —
 * the equivalent of the iOS `.onAppear`/`.onDisappear` start/stop pair.
 */
@Composable
private fun rememberSensorValues(type: Int): FloatArray? {
    val context = LocalContext.current
    var values by remember { mutableStateOf<FloatArray?>(null) }

    DisposableEffect(type) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(type)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                values = event.values.copyOf()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            // 100 000 µs = 10 Hz, matching the iOS update interval.
            manager.registerListener(listener, sensor, 100_000)
        }
        onDispose { manager.unregisterListener(listener) }
    }

    return values
}
