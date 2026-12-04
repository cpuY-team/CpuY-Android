package com.cpuYteam.cpuycheapdeviceedition.screens

import android.content.pm.PackageInfo
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.ui.IconBadge
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import java.util.Calendar

/** The counterpart to the iOS `AboutView`. */
@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val packageInfo: PackageInfo? = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val versionName = packageInfo?.versionName ?: "1.0"
    val versionCode = remember(packageInfo) {
        packageInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else {
                @Suppress("DEPRECATION")
                it.versionCode.toLong()
            }
        } ?: 1L
    }
    val year = remember { Calendar.getInstance().get(Calendar.YEAR).toString() }

    val features: List<Triple<ImageVector, Color, String>> = listOf(
        Triple(Icons.Filled.PhoneAndroid, Tint.Blue, stringResource(R.string.feature_device_info)),
        Triple(Icons.Filled.BatteryFull, Tint.Green, stringResource(R.string.feature_battery)),
        Triple(Icons.AutoMirrored.Filled.ShowChart, Tint.Red, stringResource(R.string.feature_history)),
        Triple(Icons.Filled.Storage, Tint.Gray, stringResource(R.string.feature_storage)),
        Triple(Icons.Filled.Memory, Tint.Indigo, stringResource(R.string.feature_performance)),
        Triple(Icons.Filled.Wifi, Tint.Blue, stringResource(R.string.feature_network)),
        Triple(Icons.Filled.Monitor, Tint.Purple, stringResource(R.string.feature_display)),
        Triple(Icons.Filled.Security, Tint.Green, stringResource(R.string.feature_security)),
        Triple(Icons.Filled.Sensors, Tint.Teal, stringResource(R.string.feature_sensors)),
        Triple(Icons.Filled.Accessibility, Tint.Blue, stringResource(R.string.feature_accessibility)),
        Triple(Icons.AutoMirrored.Filled.MenuBook, Tint.Orange, stringResource(R.string.feature_encyclopedia)),
    )

    SubScreen(title = stringResource(R.string.about_title), onBack = onBack, modifier = modifier) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.app_logo),
                    contentDescription = "cpuY",
                    modifier = Modifier.size(104.dp).clip(RoundedCornerShape(24.dp)),
                )
                Text(
                    text = "cpuY",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.about_version_build, versionName, versionCode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard(title = stringResource(R.string.about_title)) {
                Text(
                    text = stringResource(R.string.about_body),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        item {
            SectionCard(title = stringResource(R.string.about_included)) {
                features.forEachIndexed { index, (icon, tint, title) ->
                    if (index > 0) RowDivider()
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(icon = icon, tint = tint)
                        Text(title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_details)) {
                InfoRow(stringResource(R.string.about_version), versionName, Icons.Filled.Tag, Tint.Blue)
                RowDivider()
                InfoRow(stringResource(R.string.about_build), "$versionCode", Icons.Filled.Build, Tint.Gray)
                RowDivider()
                InfoRow(
                    stringResource(R.string.about_app_id),
                    context.packageName,
                    Icons.Filled.Inventory,
                    Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.about_min_android),
                    stringResource(R.string.about_min_android_value),
                    Icons.Filled.PhoneAndroid,
                    Tint.Blue,
                )
            }
        }

        item {
            SectionCard(footer = stringResource(R.string.about_footer)) {
                Text(
                    text = stringResource(R.string.about_copyright, year),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}
