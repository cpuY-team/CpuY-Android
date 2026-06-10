package com.android.cpuy.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.NetworkInterface

// ── CPU ──────────────────────────────────────────────────────────────────────

data class CpuInfo(
    val model: String,
    val hardware: String,
    val supportedAbis: List<String>,
    val coreCount: Int,
    val minFreqMHz: Long?,
    val maxFreqMHz: Long?,
    val features: List<String>
)

data class ThermalZone(val type: String, val tempCelsius: Float)

// ── Memory ───────────────────────────────────────────────────────────────────

data class MemoryInfo(
    val totalBytes: Long,
    val availBytes: Long,
    val usedBytes: Long,
    val threshold: Long,
    val lowMemory: Boolean
)

data class DetailedMemInfo(
    val memTotalKb: Long,
    val memFreeKb: Long,
    val memAvailableKb: Long,
    val buffersKb: Long,
    val cachedKb: Long,
    val swapTotalKb: Long,
    val swapFreeKb: Long,
    val swapCachedKb: Long,
    val dirtyKb: Long,
    val activeKb: Long,
    val inactiveKb: Long
)

// ── Battery ──────────────────────────────────────────────────────────────────

data class BatteryInfo(
    val percent: Int,
    val health: String,
    val status: String,
    val technology: String,
    val temperatureCelsius: Float,
    val voltageMillivolts: Int,
    val currentMicroamps: Int,
    val cycleCount: Int,
    val isCharging: Boolean,
    val plugType: String
)

// ── Storage ──────────────────────────────────────────────────────────────────

data class VolumeInfo(
    val label: String,
    val path: String,
    val totalBytes: Long,
    val freeBytes: Long
) {
    val usedBytes get() = totalBytes - freeBytes
    val usagePercent get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
}

// ── Network ──────────────────────────────────────────────────────────────────

data class NetworkInterfaceInfo(
    val name: String,
    val ipv4: String,
    val ipv6: String,
    val mac: String,
    val rxBytes: Long,
    val txBytes: Long
)

data class ActiveNetworkInfo(val type: String, val isConnected: Boolean)

// ── Display ──────────────────────────────────────────────────────────────────

data class DisplayInfo(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val xdpi: Float,
    val ydpi: Float,
    val refreshRateHz: Float,
    val supportedRefreshRates: List<Float>
) {
    val widthDp get() = (widthPx * 160f / densityDpi).toInt()
    val heightDp get() = (heightPx * 160f / densityDpi).toInt()
    val diagonal get(): Float {
        val xi = widthPx / xdpi; val yi = heightPx / ydpi
        return Math.sqrt((xi * xi + yi * yi).toDouble()).toFloat()
    }
    val densityBucket get() = when {
        densityDpi <= 120 -> "ldpi"
        densityDpi <= 160 -> "mdpi"
        densityDpi <= 240 -> "hdpi"
        densityDpi <= 320 -> "xhdpi"
        densityDpi <= 480 -> "xxhdpi"
        else -> "xxxhdpi"
    }
}

// ── System ───────────────────────────────────────────────────────────────────

data class SystemInfo(
    val manufacturer: String,
    val model: String,
    val brand: String,
    val device: String,
    val board: String,
    val hardware: String,
    val androidVersion: String,
    val apiLevel: Int,
    val buildNumber: String,
    val securityPatch: String,
    val kernelVersion: String,
    val bootloader: String,
    val fingerprint: String,
    val uptimeString: String,
    val runningApps: Int,
    val javaVm: String,
    val javaVersion: String
)

// ── Provider ─────────────────────────────────────────────────────────────────

object DeviceInfoProvider {

    fun getCpuInfo(): CpuInfo {
        var model = Build.HARDWARE
        val features = linkedSetOf<String>()

        try {
            val lines = File("/proc/cpuinfo").readLines()
            for (line in lines) {
                when {
                    line.startsWith("Hardware") ->
                        model = line.substringAfter(":").trim()
                    line.startsWith("model name") && model == Build.HARDWARE ->
                        model = line.substringAfter(":").trim()
                    line.startsWith("Processor") && model == Build.HARDWARE ->
                        model = line.substringAfter(":").trim()
                    line.startsWith("Features") || line.startsWith("flags") ->
                        line.substringAfter(":").trim().split(" ")
                            .filter { it.isNotBlank() }.forEach { features.add(it) }
                }
            }
        } catch (_: Exception) {}

        // cpuinfo_min/max_freq are hardware limits — world-readable on most devices
        val minFreq = readCpuFreqKHz("cpuinfo_min_freq")?.div(1000)
        val maxFreq = readCpuFreqKHz("cpuinfo_max_freq")?.div(1000)

        return CpuInfo(
            model = model,
            hardware = Build.HARDWARE,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            coreCount = Runtime.getRuntime().availableProcessors(),
            minFreqMHz = minFreq,
            maxFreqMHz = maxFreq,
            features = features.toList()
        )
    }

    private fun readCpuFreqKHz(filename: String): Long? = try {
        File("/sys/devices/system/cpu/cpu0/cpufreq/$filename")
            .readText().trim().toLongOrNull()
    } catch (_: Exception) { null }

    // Thermal zones — world-readable on most devices, silently empty if blocked
    fun getThermalZones(): List<ThermalZone> {
        val result = mutableListOf<ThermalZone>()
        for (i in 0..29) {
            try {
                val type = File("/sys/class/thermal/thermal_zone$i/type").readText().trim()
                val raw = File("/sys/class/thermal/thermal_zone$i/temp")
                    .readText().trim().toLongOrNull() ?: break
                val temp = if (raw > 1000) raw / 1000f else raw.toFloat()
                if (temp in -20f..150f) result.add(ThermalZone(type, temp))
            } catch (_: Exception) { break }
        }
        return result
    }

    fun getMemoryInfo(context: Context): MemoryInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return MemoryInfo(mi.totalMem, mi.availMem, mi.totalMem - mi.availMem, mi.threshold, mi.lowMemory)
    }

    // /proc/meminfo is world-readable without root
    fun getDetailedMemInfo(): DetailedMemInfo {
        val m = mutableMapOf<String, Long>()
        try {
            File("/proc/meminfo").readLines().forEach { line ->
                val k = line.substringBefore(":").trim()
                val v = line.substringAfter(":").trim().split(" ").firstOrNull()?.toLongOrNull() ?: 0L
                m[k] = v
            }
        } catch (_: Exception) {}
        return DetailedMemInfo(
            memTotalKb     = m["MemTotal"] ?: 0L,
            memFreeKb      = m["MemFree"] ?: 0L,
            memAvailableKb = m["MemAvailable"] ?: 0L,
            buffersKb      = m["Buffers"] ?: 0L,
            cachedKb       = m["Cached"] ?: 0L,
            swapTotalKb    = m["SwapTotal"] ?: 0L,
            swapFreeKb     = m["SwapFree"] ?: 0L,
            swapCachedKb   = m["SwapCached"] ?: 0L,
            dirtyKb        = m["Dirty"] ?: 0L,
            activeKb       = m["Active"] ?: 0L,
            inactiveKb     = m["Inactive"] ?: 0L
        )
    }

    fun getBatteryInfo(context: Context): BatteryInfo {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else 0

        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val plugInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val currentMicro = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, 0) ?: 0 else 0

        return BatteryInfo(
            percent = percent,
            health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
                BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
                else -> "Unknown"
            },
            status = when (statusInt) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
                BatteryManager.BATTERY_STATUS_FULL -> "Full"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
                else -> "Unknown"
            },
            technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Unknown",
            temperatureCelsius = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            voltageMillivolts = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0,
            currentMicroamps = currentMicro,
            cycleCount = cycleCount,
            isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING ||
                    statusInt == BatteryManager.BATTERY_STATUS_FULL,
            plugType = when (plugInt) {
                BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                else -> "Unplugged"
            }
        )
    }

    fun getStorageInfo(): List<VolumeInfo> {
        val paths = listOf(
            "System"   to Environment.getRootDirectory(),
            "Data"     to Environment.getDataDirectory(),
            "Cache"    to Environment.getDownloadCacheDirectory(),
            "External" to Environment.getExternalStorageDirectory()
        )
        return paths.mapNotNull { (label, dir) ->
            try {
                if (dir != null && dir.exists()) {
                    val sf = StatFs(dir.path)
                    VolumeInfo(label, dir.path, sf.totalBytes, sf.freeBytes)
                } else null
            } catch (_: Exception) { null }
        }
    }

    fun getNetworkInterfaces(): List<NetworkInterfaceInfo> {
        val result = mutableListOf<NetworkInterfaceInfo>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return result
            for (iface in ifaces) {
                if (!iface.isUp) continue
                var ipv4 = ""; var ipv6 = ""
                for (addr in iface.inetAddresses.toList()) {
                    val host = addr.hostAddress ?: continue
                    if (!addr.isLoopbackAddress) {
                        if (host.indexOf(':') < 0) { if (ipv4.isEmpty()) ipv4 = host }
                        else { if (ipv6.isEmpty()) ipv6 = host.split("%")[0] }
                    }
                }
                if (ipv4.isEmpty() && ipv6.isEmpty()) continue
                val mac = iface.hardwareAddress?.joinToString(":") { "%02X".format(it) } ?: ""
                // TrafficStats doesn't need root — uses kernel counters exposed to app
                val rx = TrafficStats.getRxBytes(iface.name).takeIf { it >= 0 } ?: 0L
                val tx = TrafficStats.getTxBytes(iface.name).takeIf { it >= 0 } ?: 0L
                result.add(NetworkInterfaceInfo(iface.displayName, ipv4, ipv6, mac, rx, tx))
            }
        } catch (_: Exception) {}
        return result
    }

    fun getActiveNetworkInfo(context: Context): ActiveNetworkInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val type = when {
            caps == null -> "None"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other"
        }
        return ActiveNetworkInfo(type, caps != null)
    }

    @Suppress("DEPRECATION")
    fun getDisplayInfo(context: Context): DisplayInfo {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
        val supported = wm.defaultDisplay.supportedModes
            .map { it.refreshRate }.distinct().sortedDescending()
        return DisplayInfo(
            widthPx = dm.widthPixels,
            heightPx = dm.heightPixels,
            densityDpi = dm.densityDpi,
            xdpi = dm.xdpi,
            ydpi = dm.ydpi,
            refreshRateHz = wm.defaultDisplay.refreshRate,
            supportedRefreshRates = supported
        )
    }

    fun getSystemInfo(context: Context): SystemInfo {
        val ms = SystemClock.elapsedRealtime()
        val uptime = "%dh %dm %ds".format(ms / 3600000, (ms % 3600000) / 60000, (ms % 60000) / 1000)

        val kernel = try {
            File("/proc/version").readText().trim()
                .substringAfter("version ").substringBefore(" (")
        } catch (_: Exception) { System.getProperty("os.version") ?: "Unknown" }

        // getRunningAppProcesses is available without root
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val runningApps = am.runningAppProcesses?.size ?: 0

        return SystemInfo(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            brand = Build.BRAND,
            device = Build.DEVICE,
            board = Build.BOARD,
            hardware = Build.HARDWARE,
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            buildNumber = Build.DISPLAY,
            securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "N/A",
            kernelVersion = kernel,
            bootloader = Build.BOOTLOADER,
            fingerprint = Build.FINGERPRINT,
            uptimeString = uptime,
            runningApps = runningApps,
            javaVm = System.getProperty("java.vm.name") ?: "ART",
            javaVersion = System.getProperty("java.version") ?: "Unknown"
        )
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes.toFloat() / (1L shl 30))
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes.toFloat() / (1L shl 20))
    bytes >= 1L shl 10 -> "%.1f KB".format(bytes.toFloat() / (1L shl 10))
    else -> "$bytes B"
}

fun formatKb(kb: Long): String = formatBytes(kb * 1024L)
