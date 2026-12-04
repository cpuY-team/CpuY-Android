package com.cpuYteam.cpuycheapdeviceedition.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import com.cpuYteam.cpuycheapdeviceedition.R
import java.io.File

/**
 * Shared hardware readings — the counterpart to the iOS `SystemStats`, so the app UI and the
 * ongoing status notification both read state through the same code.
 *
 * Readings that have a name rather than a number (charging state, battery health, thermal level)
 * are kept as enums and turned into text at the edge. The screens colour rows by the enum, so
 * translating a label can never change which rows turn red.
 */
object SystemStats {

    // MARK: - Memory

    data class Memory(
        val usedBytes: Long,
        val freeBytes: Long,
        val totalBytes: Long,
        val usedFraction: Float,
        val lowMemory: Boolean,
        val threshold: Long,
        val swapTotalBytes: Long,
        val swapFreeBytes: Long,
        /** Everything else /proc/meminfo reports, in bytes. Absent keys are simply missing. */
        val detail: Map<String, Long>,
        val usedText: String,
        val freeText: String,
        val totalText: String,
    )

    fun memory(context: Context): Memory {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val total = info.totalMem
        val free = info.availMem
        val used = (total - free).coerceAtLeast(0L)
        val meminfo = readMemInfo()
        return Memory(
            usedBytes = used,
            freeBytes = free,
            totalBytes = total,
            usedFraction = if (total > 0) (used.toFloat() / total.toFloat()) else 0f,
            lowMemory = info.lowMemory,
            threshold = info.threshold,
            swapTotalBytes = (meminfo["SwapTotal"] ?: 0L) * 1024,
            swapFreeBytes = (meminfo["SwapFree"] ?: 0L) * 1024,
            detail = DETAIL_KEYS.mapNotNull { key ->
                meminfo[key]?.let { key to it * 1024 }
            }.toMap(),
            usedText = formatGB(context, used),
            freeText = formatGB(context, free),
            totalText = formatGB(context, total),
        )
    }

    /** The /proc/meminfo fields worth surfacing, in the order they make sense to read. */
    val DETAIL_KEYS = listOf(
        "Buffers", "Cached", "SwapCached", "Active", "Inactive", "Dirty", "Writeback",
        "AnonPages", "Mapped", "Shmem", "Slab", "KernelStack", "PageTables",
    )

    /** Values in kB, straight from /proc/meminfo. Readable on essentially every device. */
    private fun readMemInfo(): Map<String, Long> = runCatching {
        File("/proc/meminfo").useLines { lines ->
            lines.mapNotNull { line ->
                val parts = line.split(":")
                if (parts.size < 2) return@mapNotNull null
                val value = parts[1].trim().removeSuffix(" kB").trim().toLongOrNull()
                value?.let { parts[0].trim() to it }
            }.toMap()
        }
    }.getOrDefault(emptyMap())

    /** Memory this app's own process is using — Android exposes this, iOS does not. */
    fun appMemoryBytes(context: Context): Long = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pid = android.os.Process.myPid()
        val info = am.getProcessMemoryInfo(intArrayOf(pid)).firstOrNull()
        (info?.totalPss?.toLong() ?: 0L) * 1024
    }.getOrDefault(0L)

    // MARK: - Battery

    enum class ChargingState { CHARGING, FULL, DISCHARGING, NOT_CHARGING, UNKNOWN }

    enum class Plug { AC, USB, WIRELESS, DOCK, NONE, UNKNOWN }

    enum class Health { GOOD, OVERHEAT, DEAD, OVER_VOLTAGE, FAILURE, COLD, UNKNOWN }

    data class Battery(
        /** 0..100, or -1 when unavailable. Android reports the real value, not iOS's 5% steps. */
        val percent: Int,
        val state: ChargingState,
        val plug: Plug,
        val health: Health,
        val technology: String,
        /** Degrees Celsius. */
        val temperature: Float,
        /** Volts. */
        val voltage: Float,
        /** Design/charge counter in µAh, or -1. */
        val chargeCounter: Int,
        /** Instantaneous current in mA (positive = charging on most devices), or null. */
        val currentMilliAmps: Int?,
        val cycleCount: Int?,
        val powerSaveMode: Boolean,
        val percentText: String,
        val stateText: String,
        val plugText: String,
        val healthText: String,
    ) {
        val fraction: Float get() = if (percent < 0) 0f else percent / 100f
        val isCharging: Boolean get() = state == ChargingState.CHARGING || state == ChargingState.FULL
    }

    fun battery(context: Context): Battery {
        val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val state = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargingState.CHARGING
            BatteryManager.BATTERY_STATUS_FULL -> ChargingState.FULL
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargingState.DISCHARGING
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargingState.NOT_CHARGING
            else -> ChargingState.UNKNOWN
        }

        val plug = when (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> Plug.AC
            BatteryManager.BATTERY_PLUGGED_USB -> Plug.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> Plug.WIRELESS
            5 -> Plug.DOCK // BATTERY_PLUGGED_DOCK, API 34+
            0 -> Plug.NONE
            else -> Plug.UNKNOWN
        }

        val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0) {
            BatteryManager.BATTERY_HEALTH_GOOD -> Health.GOOD
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> Health.OVERHEAT
            BatteryManager.BATTERY_HEALTH_DEAD -> Health.DEAD
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> Health.OVER_VOLTAGE
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> Health.FAILURE
            BatteryManager.BATTERY_HEALTH_COLD -> Health.COLD
            else -> Health.UNKNOWN
        }

        val currentNow = runCatching {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()?.takeIf { it != Int.MIN_VALUE && it != 0 }

        val cycleCount = if (Build.VERSION.SDK_INT >= 34) {
            intent?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it > 0 }
        } else {
            null
        }

        return Battery(
            percent = percent,
            state = state,
            plug = plug,
            health = health,
            technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
                ?: context.getString(R.string.common_unknown),
            temperature = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            voltage = (intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f,
            chargeCounter = runCatching {
                bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: -1
            }.getOrDefault(-1),
            // CURRENT_NOW is reported in µA on essentially all devices.
            currentMilliAmps = currentNow?.let { it / 1000 },
            cycleCount = cycleCount,
            powerSaveMode = pm?.isPowerSaveMode ?: false,
            percentText = if (percent < 0) {
                context.getString(R.string.common_unavailable)
            } else {
                "$percent%"
            },
            stateText = context.getString(chargingStateRes(state)),
            plugText = context.getString(plugRes(plug)),
            healthText = context.getString(healthRes(health)),
        )
    }

    private fun chargingStateRes(state: ChargingState): Int = when (state) {
        ChargingState.CHARGING -> R.string.charging_state_charging
        ChargingState.FULL -> R.string.charging_state_full
        ChargingState.DISCHARGING -> R.string.charging_state_discharging
        ChargingState.NOT_CHARGING -> R.string.charging_state_not_charging
        ChargingState.UNKNOWN -> R.string.charging_state_unknown
    }

    private fun plugRes(plug: Plug): Int = when (plug) {
        Plug.AC -> R.string.plug_ac
        Plug.USB -> R.string.plug_usb
        Plug.WIRELESS -> R.string.plug_wireless
        Plug.DOCK -> R.string.plug_dock
        Plug.NONE -> R.string.plug_none
        Plug.UNKNOWN -> R.string.plug_unknown
    }

    private fun healthRes(health: Health): Int = when (health) {
        Health.GOOD -> R.string.health_good
        Health.OVERHEAT -> R.string.health_overheat
        Health.DEAD -> R.string.health_dead
        Health.OVER_VOLTAGE -> R.string.health_over_voltage
        Health.FAILURE -> R.string.health_failure
        Health.COLD -> R.string.health_cold
        Health.UNKNOWN -> R.string.health_unknown
    }

    // MARK: - Storage

    data class Storage(
        val usedBytes: Long,
        val freeBytes: Long,
        val totalBytes: Long,
        val usedFraction: Float,
        val usedText: String,
        val freeText: String,
        val totalText: String,
    )

    fun storage(context: Context, path: File = Environment.getDataDirectory()): Storage {
        return runCatching {
            val stat = StatFs(path.absolutePath)
            val total = stat.blockCountLong * stat.blockSizeLong
            val free = stat.availableBlocksLong * stat.blockSizeLong
            val used = (total - free).coerceAtLeast(0L)
            Storage(
                usedBytes = used,
                freeBytes = free,
                totalBytes = total,
                usedFraction = if (total > 0) used.toFloat() / total.toFloat() else 0f,
                usedText = formatGB(context, used),
                freeText = formatGB(context, free),
                totalText = formatGB(context, total),
            )
        }.getOrElse {
            Storage(0, 0, 0, 0f, "—", "—", "—")
        }
    }

    // MARK: - Thermals & power

    enum class Thermal { NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN, UNKNOWN }

    /** The counterpart to `ProcessInfo.thermalState`. Requires API 29; older devices report UNKNOWN. */
    fun thermal(context: Context): Thermal {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Thermal.UNKNOWN
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return Thermal.UNKNOWN
        return when (runCatching { pm.currentThermalStatus }.getOrDefault(-1)) {
            PowerManager.THERMAL_STATUS_NONE -> Thermal.NONE
            PowerManager.THERMAL_STATUS_LIGHT -> Thermal.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> Thermal.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> Thermal.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL -> Thermal.CRITICAL
            PowerManager.THERMAL_STATUS_EMERGENCY -> Thermal.EMERGENCY
            PowerManager.THERMAL_STATUS_SHUTDOWN -> Thermal.SHUTDOWN
            else -> Thermal.UNKNOWN
        }
    }

    fun thermalRes(state: Thermal): Int = when (state) {
        Thermal.NONE -> R.string.thermal_nominal
        Thermal.LIGHT -> R.string.thermal_light
        Thermal.MODERATE -> R.string.thermal_moderate
        Thermal.SEVERE -> R.string.thermal_severe
        Thermal.CRITICAL -> R.string.thermal_critical
        Thermal.EMERGENCY -> R.string.thermal_emergency
        Thermal.SHUTDOWN -> R.string.thermal_shutdown
        Thermal.UNKNOWN -> R.string.thermal_unavailable
    }

    fun thermalText(context: Context, state: Thermal): String = context.getString(thermalRes(state))

    /** Seconds since boot, including deep sleep — the analogue of `ProcessInfo.systemUptime`. */
    fun uptimeSeconds(): Long = SystemClock.elapsedRealtime() / 1000

    /** Seconds the CPU has been awake since boot. Android-only extra. */
    fun awakeSeconds(): Long = SystemClock.uptimeMillis() / 1000
}
