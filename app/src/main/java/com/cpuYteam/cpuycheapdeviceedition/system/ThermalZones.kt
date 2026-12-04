package com.cpuYteam.cpuycheapdeviceedition.system

import java.io.File

/**
 * Per-zone temperatures straight from sysfs.
 *
 * This is the complement to [SystemStats.thermal], not a replacement: `PowerManager` gives one
 * coarse bucket for the whole device ("moderate"), while `/sys/class/thermal` names each sensor —
 * the big cluster, the GPU, the battery, the modem, the skin — and gives it a number.
 *
 * The files are world-readable on most devices and blocked by SELinux on some manufacturer ROMs
 * (ColorOS, MIUI, One UI are the usual culprits), in which case this returns an empty list.
 */
object ThermalZones {

    data class Zone(val type: String, val celsius: Float)

    /** Zone indices are sparse on some devices, so a gap must not end the scan. */
    private const val MAX_ZONE = 40

    /**
     * Which indices actually yielded a reading on the first sweep.
     *
     * Without this every poll opened 82 files, and on the many ROMs that deny the whole directory
     * all 82 opens failed — several times a second, forever. The set of zones a kernel exposes
     * doesn't change at runtime, so one sweep settles it: afterwards only real zones are read, and
     * a device that exposes none costs nothing at all.
     */
    @Volatile
    private var knownIndices: List<Int>? = null

    fun read(): List<Zone> {
        knownIndices?.let { indices ->
            return indices.mapNotNull { readZone(it) }
        }
        val zones = mutableListOf<Zone>()
        val found = mutableListOf<Int>()
        for (index in 0..MAX_ZONE) {
            readZone(index)?.let {
                zones.add(it)
                found.add(index)
            }
        }
        knownIndices = found
        return zones
    }

    private fun readZone(index: Int): Zone? = runCatching {
        val type = File("/sys/class/thermal/thermal_zone$index/type").readText().trim()
        val raw = File("/sys/class/thermal/thermal_zone$index/temp").readText().trim()
            .toLongOrNull() ?: return@runCatching null
        // Most kernels report milli-degrees; a few report whole degrees.
        val celsius = if (raw > 1000) raw / 1000f else raw.toFloat()
        if (type.isNotBlank() && celsius in -20f..150f) Zone(type, celsius) else null
    }.getOrNull()

    /** The hottest zone, which is the one worth showing when there is only room for one. */
    fun hottest(zones: List<Zone> = read()): Zone? = zones.maxByOrNull { it.celsius }
}
