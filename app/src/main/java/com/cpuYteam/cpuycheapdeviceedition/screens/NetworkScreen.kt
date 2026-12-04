package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.NetworkInfo
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint

/** The counterpart to the iOS `NetworkView` (NWPathMonitor). */
@Composable
fun NetworkScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status by pollState(
        initial = remember { NetworkInfo.status(context) },
        intervalMillis = 2000L,
    ) { NetworkInfo.status(context) }

    // Keyed on the enum, not the label — the icon has to survive translation.
    val transportIcon = when (status.transport) {
        NetworkInfo.Transport.WIFI -> Icons.Filled.Wifi
        NetworkInfo.Transport.CELLULAR -> Icons.Filled.SignalCellularAlt
        NetworkInfo.Transport.ETHERNET -> Icons.Filled.Lan
        NetworkInfo.Transport.VPN -> Icons.Filled.VpnLock
        else -> Icons.Filled.WifiOff
    }
    val unavailable = stringResource(R.string.common_unavailable)

    SubScreen(title = stringResource(R.string.network_title), onBack = onBack, modifier = modifier) {
        item {
            SectionCard(title = stringResource(R.string.section_connection)) {
                InfoRow(
                    stringResource(R.string.net_status),
                    stringResource(if (status.connected) R.string.net_connected else R.string.net_no_connection),
                    if (status.connected) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                    if (status.connected) Tint.Green else Tint.Red,
                )
                RowDivider()
                InfoRow(stringResource(R.string.net_type), status.transportText, transportIcon, Tint.Blue)
                RowDivider()
                InfoRow(
                    stringResource(R.string.net_verified),
                    stringResource(if (status.validated) R.string.common_yes else R.string.common_no),
                    Icons.Filled.VerifiedUser,
                    if (status.validated) Tint.Green else Tint.Orange,
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_details),
                footer = stringResource(R.string.net_details_footer),
            ) {
                InfoRow(
                    stringResource(R.string.net_metered),
                    stringResource(if (status.metered) R.string.common_yes else R.string.common_no),
                    if (status.metered) Icons.Filled.Paid else Icons.Filled.MoneyOff,
                    if (status.metered) Tint.Orange else Tint.Green,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.net_vpn),
                    stringResource(if (status.vpn) R.string.net_active else R.string.common_off),
                    Icons.Filled.VpnLock,
                    if (status.vpn) Tint.Indigo else Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.net_roaming),
                    stringResource(if (status.roaming) R.string.common_yes else R.string.common_no),
                    Icons.Filled.SignalCellularAlt,
                    if (status.roaming) Tint.Orange else Tint.Gray,
                )
                RowDivider()
                InfoRow(stringResource(R.string.net_downstream), status.downstreamText, Icons.Filled.Download, Tint.Blue)
                RowDivider()
                InfoRow(stringResource(R.string.net_upstream), status.upstreamText, Icons.Filled.Upload, Tint.Blue)
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_addresses)) {
                InfoRow(
                    stringResource(R.string.net_ipv4),
                    status.ipv4 ?: unavailable,
                    Icons.Filled.Lan,
                    Tint.Teal,
                    monospaceValue = true,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.net_ipv6),
                    status.ipv6 ?: unavailable,
                    Icons.Filled.Lan,
                    Tint.Teal,
                    monospaceValue = true,
                )
            }
        }
    }
}
