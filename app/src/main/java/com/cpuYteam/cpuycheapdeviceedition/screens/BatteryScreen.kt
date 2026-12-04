package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EnergySavingsLeaf
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.BatteryExtras
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootInfo
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
import com.cpuYteam.cpuycheapdeviceedition.system.formatDuration
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.PanelCard
import com.cpuYteam.cpuycheapdeviceedition.ui.RingGauge
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.rootTitle
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.TabScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The counterpart to the iOS `BatteryView`.
 *
 * The footnote flips around: iOS rounds the level to the nearest 5% and hides everything else,
 * while Android hands over the exact percentage plus temperature, voltage and health.
 */
@Composable
fun BatteryScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val initial = remember { SystemStats.battery(context) }
    val battery by pollState(initial = initial, intervalMillis = 2000L) {
        SystemStats.battery(context)
    }

    // Slower cadence than the level: none of this moves quickly, and the charge counter is noisy.
    val extras by pollState(
        initial = BatteryExtras.Extras(null, null, null),
        intervalMillis = 10_000L,
    ) { BatteryExtras.read(context) }

    val rooted by RootManager.status.collectAsState()
    val rootBattery by pollState(
        initial = null as RootInfo.Battery?,
        intervalMillis = 10_000L,
    ) { if (rooted.isGranted) RootInfo.battery() else null }

    val tint = when {
        battery.isCharging -> Tint.Green
        battery.percent in 0..19 -> Tint.Red
        else -> Tint.Green
    }

    TabScreen(title = stringResource(R.string.battery_title), modifier = modifier) {
        item {
            PanelCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RingGauge(
                        fraction = battery.fraction,
                        valueText = if (battery.percent < 0) "—" else "${battery.percent}%",
                        label = battery.stateText,
                        tint = tint,
                    )
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_battery)) {
                InfoRow(
                    stringResource(R.string.battery_level),
                    battery.percentText,
                    if (battery.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryFull,
                    tint,
                )
                RowDivider()
                InfoRow(stringResource(R.string.battery_status), battery.stateText, Icons.Filled.Bolt, tint)
                RowDivider()
                InfoRow(
                    stringResource(R.string.battery_power_source),
                    battery.plugText,
                    Icons.Filled.Power,
                    Tint.Blue,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.battery_health),
                    battery.healthText,
                    Icons.Filled.Favorite,
                    Tint.Green,
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_cell),
                footer = stringResource(R.string.battery_cell_footer),
            ) {
                InfoRow(
                    stringResource(R.string.battery_temperature),
                    String.format(Locale.getDefault(), "%.1f °C", battery.temperature),
                    Icons.Filled.Thermostat,
                    if (battery.temperature >= 40f) Tint.Orange else Tint.Teal,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.battery_voltage),
                    String.format(Locale.getDefault(), "%.2f V", battery.voltage),
                    Icons.Filled.Bolt,
                    Tint.Yellow,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.battery_technology),
                    battery.technology,
                    Icons.Filled.Science,
                    Tint.Gray,
                )
                if (battery.chargeCounter > 0) {
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.battery_charge_counter),
                        stringResource(R.string.unit_mah, battery.chargeCounter / 1000),
                        Icons.Filled.BatteryStd,
                        Tint.Gray,
                    )
                }
                battery.currentMilliAmps?.let { current ->
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.battery_current_now),
                        String.format(Locale.getDefault(), "%+d mA", current),
                        Icons.Filled.Refresh,
                        if (current > 0) Tint.Green else Tint.Orange,
                    )
                }
                battery.cycleCount?.let { cycles ->
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.battery_cycle_count),
                        "$cycles",
                        Icons.Filled.Refresh,
                        Tint.Gray,
                    )
                }
            }
        }

        if (extras.designCapacityMah != null || extras.estimatedCapacityMah != null) {
            item {
                SectionCard(
                    title = stringResource(R.string.section_capacity),
                    footer = stringResource(R.string.battery_capacity_footer),
                ) {
                    extras.designCapacityMah?.let {
                        InfoRow(
                            stringResource(R.string.battery_design_capacity),
                            stringResource(R.string.unit_mah, it),
                            Icons.Filled.BatteryStd,
                            Tint.Gray,
                        )
                    }
                    extras.estimatedCapacityMah?.let {
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.battery_estimated_capacity),
                            stringResource(R.string.unit_mah, it),
                            Icons.Filled.BatteryStd,
                            Tint.Blue,
                        )
                    }
                    extras.healthPercent(battery.percent)?.let { health ->
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.battery_health_percent),
                            "$health%",
                            Icons.Filled.Favorite,
                            when {
                                health >= 85 -> Tint.Green
                                health >= 70 -> Tint.Yellow
                                else -> Tint.Orange
                            },
                        )
                    }
                    extras.chargeTimeRemainingMs?.takeIf { battery.isCharging }?.let { ms ->
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.battery_time_to_full),
                            formatDuration(context, ms / 1000),
                            Icons.Filled.Bolt,
                            Tint.Green,
                        )
                    }
                }
            }
        }

        rootBattery?.let { info ->
            item {
                SectionCard(
                    title = rootTitle(stringResource(R.string.section_capacity)),
                    footer = stringResource(R.string.root_battery_footer),
                ) {
                    info.healthPercent(extras.designCapacityMah)?.let { health ->
                        InfoRow(
                            stringResource(R.string.root_real_health),
                            "${health.roundToInt()}%",
                            Icons.Filled.Favorite,
                            when {
                                health >= 85f -> Tint.Green
                                health >= 70f -> Tint.Yellow
                                else -> Tint.Orange
                            },
                        )
                    }
                    info.chargeFullUah?.let {
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.root_charge_full),
                            stringResource(R.string.unit_mah, (it / 1000).toInt()),
                            Icons.Filled.BatteryStd,
                            Tint.Blue,
                        )
                    }
                    info.chargeFullDesignUah?.let {
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.root_design_capacity),
                            stringResource(R.string.unit_mah, (it / 1000).toInt()),
                            Icons.Filled.BatteryStd,
                            Tint.Gray,
                        )
                    }
                    info.cycleCount?.let {
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.root_cycle_count),
                            "$it",
                            Icons.Filled.Refresh,
                            Tint.Gray,
                        )
                    }
                    info.voltageOcvUv?.let {
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.root_ocv),
                            String.format(Locale.getDefault(), "%.2f V", it / 1_000_000f),
                            Icons.Filled.Bolt,
                            Tint.Yellow,
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_power)) {
                InfoRow(
                    stringResource(R.string.battery_saver),
                    stringResource(if (battery.powerSaveMode) R.string.common_on else R.string.common_off),
                    Icons.Filled.EnergySavingsLeaf,
                    if (battery.powerSaveMode) Tint.Yellow else Tint.Gray,
                )
            }
        }
    }
}
