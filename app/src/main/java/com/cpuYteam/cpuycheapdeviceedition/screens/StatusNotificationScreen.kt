package com.cpuYteam.cpuycheapdeviceedition.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.EnergySavingsLeaf
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.status.DeviceStatusService
import com.cpuYteam.cpuycheapdeviceedition.status.StatusPrefs
import com.cpuYteam.cpuycheapdeviceedition.ui.IconBadge
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.ToggleRow
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlin.math.roundToInt

/** The counterpart to the iOS `LiveActivitySettingsView`. */
@Composable
fun StatusNotificationScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(StatusPrefs.load(context)) }

    fun apply(updated: StatusPrefs.Settings) {
        settings = updated
        StatusPrefs.save(context, updated)
        if (updated.enabled) DeviceStatusService.start(context) else DeviceStatusService.stop(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Without notification permission there's nothing for the service to show.
        if (granted) apply(settings.copy(enabled = true))
    }

    fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            apply(settings.copy(enabled = false))
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            apply(settings.copy(enabled = true))
        }
    }

    SubScreen(title = stringResource(R.string.status_title), onBack = onBack, modifier = modifier) {
        item {
            SectionCard(footer = stringResource(R.string.status_footer)) {
                ToggleRow(
                    label = stringResource(R.string.status_show),
                    icon = Icons.Filled.Notifications,
                    checked = settings.enabled,
                    tint = Tint.Yellow,
                    onCheckedChange = { setEnabled(it) },
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_conditions),
                footer = stringResource(R.string.status_conditions_footer),
            ) {
                ToggleRow(
                    label = stringResource(R.string.status_keep_pinned),
                    icon = Icons.Filled.PushPin,
                    checked = settings.pinned,
                    tint = Tint.Indigo,
                    onCheckedChange = { apply(settings.copy(pinned = it)) },
                )
                RowDivider()
                ToggleRow(
                    label = stringResource(R.string.status_charging),
                    icon = Icons.Filled.Bolt,
                    checked = settings.charging,
                    tint = Tint.Green,
                    onCheckedChange = { apply(settings.copy(charging = it)) },
                )
                RowDivider()
                ToggleRow(
                    label = stringResource(R.string.status_low_battery),
                    icon = Icons.Filled.BatteryAlert,
                    checked = settings.lowBattery,
                    tint = Tint.Red,
                    onCheckedChange = { apply(settings.copy(lowBattery = it)) },
                )
                if (settings.lowBattery) {
                    RowDivider()
                    StepperRow(
                        label = stringResource(R.string.status_alert_below),
                        value = "${(settings.lowBatteryThreshold * 100).roundToInt()}%",
                        onDecrease = {
                            apply(
                                settings.copy(
                                    lowBatteryThreshold = (settings.lowBatteryThreshold - 0.05f)
                                        .coerceAtLeast(0.05f),
                                ),
                            )
                        },
                        onIncrease = {
                            apply(
                                settings.copy(
                                    lowBatteryThreshold = (settings.lowBatteryThreshold + 0.05f)
                                        .coerceAtMost(0.50f),
                                ),
                            )
                        },
                    )
                }
                RowDivider()
                ToggleRow(
                    label = stringResource(R.string.status_thermal),
                    icon = Icons.Filled.Thermostat,
                    checked = settings.thermal,
                    tint = Tint.Orange,
                    onCheckedChange = { apply(settings.copy(thermal = it)) },
                )
                RowDivider()
                ToggleRow(
                    label = stringResource(R.string.status_battery_saver),
                    icon = Icons.Filled.EnergySavingsLeaf,
                    checked = settings.powerSave,
                    tint = Tint.Yellow,
                    onCheckedChange = { apply(settings.copy(powerSave = it)) },
                )
            }
        }

        item {
            SectionCard(footer = stringResource(R.string.status_sound_footer)) {
                androidx.compose.foundation.layout.Spacer(Modifier.padding(2.dp))
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = Icons.Filled.BatteryAlert, tint = Tint.Red)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 12.dp).weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
        FilledTonalIconButton(onClick = onDecrease, modifier = Modifier.padding(start = 8.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.action_decrease))
        }
        FilledTonalIconButton(onClick = onIncrease) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_increase))
        }
    }
}
