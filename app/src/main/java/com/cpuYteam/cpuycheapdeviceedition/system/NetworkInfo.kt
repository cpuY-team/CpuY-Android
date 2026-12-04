package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.cpuYteam.cpuycheapdeviceedition.R
import java.net.NetworkInterface

/**
 * Connection state via `ConnectivityManager` — the counterpart to the iOS `NWPathMonitor` screen.
 * Needs only ACCESS_NETWORK_STATE, which is granted at install time.
 */
object NetworkInfo {

    enum class Transport { WIFI, CELLULAR, ETHERNET, BLUETOOTH, VPN, OTHER, NONE }

    data class Status(
        val connected: Boolean,
        val transport: Transport,
        val metered: Boolean,
        val vpn: Boolean,
        val validated: Boolean,
        val downstreamKbps: Int,
        val upstreamKbps: Int,
        val roaming: Boolean,
        val ipv4: String?,
        val ipv6: String?,
        val transportText: String,
        val downstreamText: String,
        val upstreamText: String,
    )

    fun status(context: Context): Status {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }

        val transport = when {
            caps == null -> Transport.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Transport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Transport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Transport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> Transport.BLUETOOTH
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> Transport.VPN
            else -> Transport.OTHER
        }

        val addresses = localAddresses()
        val downstream = caps?.linkDownstreamBandwidthKbps ?: 0
        val upstream = caps?.linkUpstreamBandwidthKbps ?: 0

        return Status(
            connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            transport = transport,
            metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false,
            vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            downstreamKbps = downstream,
            upstreamKbps = upstream,
            roaming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) == false
            } else {
                false
            },
            ipv4 = addresses.first,
            ipv6 = addresses.second,
            transportText = context.getString(transportRes(transport)),
            downstreamText = bandwidthText(context, downstream),
            upstreamText = bandwidthText(context, upstream),
        )
    }

    private fun transportRes(transport: Transport): Int = when (transport) {
        Transport.WIFI -> R.string.transport_wifi
        Transport.CELLULAR -> R.string.transport_cellular
        Transport.ETHERNET -> R.string.transport_ethernet
        Transport.BLUETOOTH -> R.string.transport_bluetooth
        Transport.VPN -> R.string.transport_vpn
        Transport.OTHER -> R.string.transport_other
        Transport.NONE -> R.string.transport_none
    }

    private fun bandwidthText(context: Context, kbps: Int): String = when {
        kbps <= 0 -> context.getString(R.string.common_unknown)
        kbps >= 1000 -> context.getString(R.string.unit_mbps, decimal(kbps / 1000.0, 1))
        else -> context.getString(R.string.unit_kbps, kbps)
    }

    /** Local addresses of the active interface — the app's own IPs, not the public one. */
    private fun localAddresses(): Pair<String?, String?> = runCatching {
        var v4: String? = null
        var v6: String? = null
        for (netInterface in NetworkInterface.getNetworkInterfaces()) {
            if (!netInterface.isUp || netInterface.isLoopback) continue
            for (address in netInterface.inetAddresses) {
                if (address.isLoopbackAddress || address.isLinkLocalAddress) continue
                val text = address.hostAddress ?: continue
                if (text.contains(':')) {
                    if (v6 == null) v6 = text.substringBefore('%')
                } else {
                    if (v4 == null) v4 = text
                }
            }
        }
        v4 to v6
    }.getOrDefault(null to null)
}
