package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import com.cpuYteam.cpuycheapdeviceedition.R
import java.io.File

/**
 * Per-core CPU detail read out of sysfs and /proc/cpuinfo.
 *
 * iOS gives you `activeProcessorCount` and nothing else. Android exposes clock speeds and core
 * models — when the vendor hasn't locked the files down, which newer Android versions increasingly
 * do, so every read here degrades gracefully instead of throwing.
 */
object CpuInfo {

    data class Core(
        val index: Int,
        val minFreqKHz: Long,
        val maxFreqKHz: Long,
        val currentFreqKHz: Long,
        val governor: String?,
        /** "Cortex-A78", when /proc/cpuinfo exposes the part ID. */
        val partName: String?,
        val online: Boolean,
    )

    data class Cluster(
        val maxFreqKHz: Long,
        val partName: String?,
        val coreCount: Int,
    )

    val coreCount: Int get() = Runtime.getRuntime().availableProcessors()

    /**
     * ARM part IDs from /proc/cpuinfo's "CPU part" field. Only well-known IDs are listed;
     * anything else is reported as its raw hex value.
     */
    private val armParts = mapOf(
        "0xd03" to "Cortex-A53",
        "0xd04" to "Cortex-A35",
        "0xd05" to "Cortex-A55",
        "0xd07" to "Cortex-A57",
        "0xd08" to "Cortex-A72",
        "0xd09" to "Cortex-A73",
        "0xd0a" to "Cortex-A75",
        "0xd0b" to "Cortex-A76",
        "0xd0d" to "Cortex-A77",
        "0xd0e" to "Cortex-A76AE",
        "0xd40" to "Neoverse-V1",
        "0xd41" to "Cortex-A78",
        "0xd44" to "Cortex-X1",
        "0xd46" to "Cortex-A510",
        "0xd47" to "Cortex-A710",
        "0xd48" to "Cortex-X2",
        "0xd4d" to "Cortex-A715",
        "0xd4e" to "Cortex-X3",
        "0xd80" to "Cortex-A520",
        "0xd81" to "Cortex-A720",
        "0xd82" to "Cortex-X4",
        "0xd87" to "Cortex-A725",
        "0xd85" to "Cortex-X925",
        // Samsung's own cores (implementer 0x53) — an Exynos 9810 reports its big cluster as 0x002.
        "0x001" to "Exynos M1/M2",
        "0x002" to "Exynos M3",
        "0x003" to "Exynos M4",
        "0x004" to "Exynos M5",
        "0x801" to "Kryo (Qualcomm)",
        "0x802" to "Kryo (Qualcomm)",
        "0x803" to "Kryo (Qualcomm)",
        "0x804" to "Kryo (Qualcomm)",
        "0x805" to "Kryo (Qualcomm)",
    )

    fun cores(): List<Core> {
        val parts = cpuInfoParts()
        return (0 until coreCount).map { index ->
            val base = "/sys/devices/system/cpu/cpu$index"
            Core(
                index = index,
                minFreqKHz = readLong("$base/cpufreq/cpuinfo_min_freq"),
                maxFreqKHz = readLong("$base/cpufreq/cpuinfo_max_freq"),
                currentFreqKHz = readLong("$base/cpufreq/scaling_cur_freq"),
                governor = readText("$base/cpufreq/scaling_governor"),
                partName = parts[index],
                online = index == 0 || readText("$base/online") != "0",
            )
        }
    }

    /** Cores grouped into big.LITTLE clusters by max clock — how the chip is actually laid out. */
    fun clusters(cores: List<Core> = cores()): List<Cluster> =
        cores.filter { it.maxFreqKHz > 0 }
            .groupBy { it.maxFreqKHz }
            .toSortedMap(reverseOrder())
            .map { (freq, group) ->
                Cluster(
                    maxFreqKHz = freq,
                    partName = group.firstNotNullOfOrNull { it.partName },
                    coreCount = group.size,
                )
            }

    /** e.g. "1× Cortex-X3 @ 3.19 GHz · 4× Cortex-A715 @ 2.75 GHz · 3× Cortex-A510 @ 1.80 GHz" */
    fun topologyText(context: Context, clusters: List<Cluster> = clusters()): String {
        if (clusters.isEmpty()) return context.getString(R.string.common_unavailable)
        return clusters.joinToString("  ·  ") { cluster ->
            val name = cluster.partName?.let { " $it" } ?: ""
            "${cluster.coreCount}×$name @ ${formatFrequency(cluster.maxFreqKHz)}"
        }
    }

    /** Maps core index → part name, when /proc/cpuinfo is readable. */
    private fun cpuInfoParts(): Map<Int, String> = runCatching {
        val result = mutableMapOf<Int, String>()
        var currentIndex = -1
        File("/proc/cpuinfo").forEachLine { line ->
            val (rawKey, rawValue) = line.split(":", limit = 2).let {
                if (it.size == 2) it[0].trim() to it[1].trim() else return@forEachLine
            }
            when (rawKey) {
                "processor" -> currentIndex = rawValue.toIntOrNull() ?: -1
                "CPU part" -> if (currentIndex >= 0) {
                    result[currentIndex] = armParts[rawValue.lowercase()] ?: rawValue
                }
            }
        }
        result
    }.getOrDefault(emptyMap())

    /**
     * The instruction-set extensions the cores advertise — `aes`, `sha2`, `asimddp`, `sve`.
     *
     * /proc/cpuinfo calls this line `Features` on ARM and `flags` on x86, and lists it once per
     * core with identical contents, so the first match is enough.
     */
    fun featureFlags(): List<String> = runCatching {
        File("/proc/cpuinfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("Features") || it.startsWith("flags") }
                ?.substringAfter(":")
                ?.trim()
                ?.split(" ")
                ?.filter { it.isNotBlank() }
                ?.sorted()
                ?: emptyList()
        }
    }.getOrDefault(emptyList())

    /** The "Hardware" line of /proc/cpuinfo — often stripped on Android 8+, kept as a fallback. */
    fun cpuInfoHardware(): String? = runCatching {
        File("/proc/cpuinfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("Hardware", ignoreCase = true) }
                ?.split(":")?.getOrNull(1)?.trim()
        }
    }.getOrNull()

    private fun readText(path: String): String? = runCatching {
        File(path).takeIf { it.canRead() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun readLong(path: String): Long = readText(path)?.toLongOrNull() ?: -1L
}
