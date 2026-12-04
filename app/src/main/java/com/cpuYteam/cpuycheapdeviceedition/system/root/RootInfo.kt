package com.cpuYteam.cpuycheapdeviceedition.system.root

import com.cpuYteam.cpuycheapdeviceedition.system.ThermalZones

/**
 * The readings Android hides from unprivileged apps.
 *
 * Every one of these is a read — `cat` on sysfs or procfs, `ls` on a module directory,
 * `getenforce`. Nothing here writes, and nothing here touches another app's data. cpuY
 * deliberately does *not* port the friend's `ip addr` / `ss` readers: listing every open socket on
 * the device would mean reading other apps' network activity, which is exactly the kind of thing
 * this app promises not to do, root or no root.
 *
 * Each reader returns null or an empty list when root is off or the node doesn't exist, so callers
 * render whatever came back without special-casing.
 */
object RootInfo {

    @Volatile
    private var cachedGovernors: List<String>? = null

    data class CoreState(
        val index: Int,
        val online: Boolean,
        val curFreqMHz: Long?,
        val governor: String?,
        /** 0..1 utilisation since the previous sample, or null on the first one. */
        val usage: Float?,
    )

    data class Cpu(
        val cores: List<CoreState>,
        val availableGovernors: List<String>,
        val gpuClockMHz: Long?,
    )

    data class Zram(
        val algorithm: String?,
        val diskSizeBytes: Long,
        val originalBytes: Long,
        val compressedBytes: Long,
        val memUsedBytes: Long,
    ) {
        /** How much RAM the compression is actually saving, e.g. 2.8×. */
        val ratio: Float
            get() = if (compressedBytes > 0) originalBytes.toFloat() / compressedBytes else 0f

        val savedBytes: Long get() = (originalBytes - compressedBytes).coerceAtLeast(0L)
    }

    data class Battery(
        val chargeFullUah: Long?,
        val chargeFullDesignUah: Long?,
        val cycleCount: Int?,
        val chargeCounterUah: Long?,
        val voltageOcvUv: Long?,
    ) {
        /**
         * Measured capacity against design capacity — the number people actually want.
         *
         * Plenty of devices expose `charge_full` but not `charge_full_design` (this Exynos is one),
         * which would leave the most valuable root reading unavailable for want of a constant. When
         * sysfs omits it, [fallbackDesignMah] supplies the manufacturer's figure from the ROM's
         * PowerProfile instead; the measured half of the ratio is unaffected either way.
         */
        fun healthPercent(fallbackDesignMah: Int? = null): Float? {
            val full = chargeFullUah ?: return null
            val designUah = chargeFullDesignUah
                ?: fallbackDesignMah?.toLong()?.times(1000)
                ?: return null
            if (designUah <= 0) return null
            return full * 100f / designUah
        }
    }

    data class Mount(
        val device: String,
        val mountPoint: String,
        val fsType: String,
        val options: String,
    ) {
        val isReadOnly: Boolean get() = options.split(",").contains("ro")
    }

    data class Module(
        val id: String,
        val name: String,
        val version: String,
        val enabled: Boolean,
    )

    // MARK: - CPU

    /**
     * Per-core live frequency and governor.
     *
     * One shell loop rather than a `cat` per core: spawning eight root commands per refresh is
     * slow enough to be visible, and cores can go offline between them, which would misalign the
     * results against their indices.
     */
    fun cpu(): Cpu {
        val lines = RootManager.exec(
            """for c in /sys/devices/system/cpu/cpu[0-9]*; do
                 i=${'$'}(basename ${'$'}c | sed 's/cpu//')
                 f=${'$'}(cat ${'$'}c/cpufreq/scaling_cur_freq 2>/dev/null)
                 g=${'$'}(cat ${'$'}c/cpufreq/scaling_governor 2>/dev/null)
                 o=${'$'}(cat ${'$'}c/online 2>/dev/null || echo 1)
                 echo "${'$'}i|${'$'}f|${'$'}g|${'$'}o"
               done""".trimIndent(),
        )

        val usage = CpuStatSampler.sample()

        val cores = lines.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 4) return@mapNotNull null
            val index = parts[0].toIntOrNull() ?: return@mapNotNull null
            CoreState(
                index = index,
                online = parts[3].trim() != "0",
                curFreqMHz = parts[1].trim().toLongOrNull()?.div(1000),
                governor = parts[2].trim().takeIf { it.isNotBlank() },
                usage = usage.getOrNull(index),
            )
        }.sortedBy { it.index }

        // The governor list is a property of the kernel build, so asking for it on every 2-second
        // tick is a wasted root round-trip. Each of these costs a full su command.
        val governors = cachedGovernors ?: RootManager
            .readNode("/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_governors")
            ?.split(" ")?.filter { it.isNotBlank() }
            ?.also { cachedGovernors = it }
            ?: emptyList()

        return Cpu(cores, governors, gpuClockMHz())
    }

    private fun gpuClockMHz(): Long? {
        // Adreno exposes gpuclk in Hz; Mali/devfreq exposes cur_freq, also in Hz.
        val raw = RootManager.readNode("/sys/class/kgsl/kgsl-3d0/gpuclk")
            ?: RootManager.exec("cat /sys/class/devfreq/*.mali/cur_freq 2>/dev/null").firstOrNull()
            ?: return null
        return raw.trim().toLongOrNull()?.div(1_000_000)
    }

    /** Thermal zones read as root, so vendor-restricted zones show up too. */
    fun thermalZones(): List<ThermalZones.Zone> {
        val lines = RootManager.exec(
            """for z in /sys/class/thermal/thermal_zone*; do
                 echo "${'$'}(cat ${'$'}z/type 2>/dev/null)|${'$'}(cat ${'$'}z/temp 2>/dev/null)"
               done""".trimIndent(),
        )
        return lines.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 2) return@mapNotNull null
            val raw = parts[1].trim().toLongOrNull() ?: return@mapNotNull null
            val celsius = if (raw > 1000) raw / 1000f else raw.toFloat()
            if (parts[0].isBlank() || celsius !in -20f..150f) {
                null
            } else {
                ThermalZones.Zone(parts[0], celsius)
            }
        }
    }

    // MARK: - Memory

    fun zram(): Zram? {
        val stat = RootManager.readNode("/sys/block/zram0/mm_stat") ?: return null
        val fields = stat.split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
        if (fields.size < 3) return null
        return Zram(
            algorithm = RootManager.readNode("/sys/block/zram0/comp_algorithm")
                ?.let { raw -> Regex("\\[(.+?)]").find(raw)?.groupValues?.get(1) ?: raw },
            diskSizeBytes = RootManager.readNode("/sys/block/zram0/disksize")?.toLongOrNull() ?: 0L,
            originalBytes = fields[0],
            compressedBytes = fields[1],
            memUsedBytes = fields[2],
        )
    }

    // MARK: - Battery

    /**
     * Real capacity and cycle count from the power-supply node — the genuine article, not the
     * extrapolation the unprivileged path has to settle for.
     *
     * The node's name differs by vendor (`battery`, `bms`, `battery_ext`), so this walks
     * `/sys/class/power_supply` and takes the first supply whose `type` is `Battery`.
     */
    fun battery(): Battery? {
        val lines = RootManager.exec(
            """for p in /sys/class/power_supply/*; do
                 t=${'$'}(cat ${'$'}p/type 2>/dev/null)
                 if [ "${'$'}t" = "Battery" ]; then
                   for f in charge_full charge_full_design cycle_count charge_counter voltage_ocv; do
                     v=${'$'}(cat ${'$'}p/${'$'}f 2>/dev/null)
                     if [ -n "${'$'}v" ]; then echo "${'$'}f=${'$'}v"; fi
                   done
                   break
                 fi
               done""".trimIndent(),
        )
        if (lines.isEmpty()) return null

        val values = lines.mapNotNull { line ->
            val idx = line.indexOf('=')
            if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1).trim()
        }.toMap()

        return Battery(
            chargeFullUah = values["charge_full"]?.toLongOrNull(),
            chargeFullDesignUah = values["charge_full_design"]?.toLongOrNull(),
            cycleCount = values["cycle_count"]?.toIntOrNull(),
            chargeCounterUah = values["charge_counter"]?.toLongOrNull(),
            voltageOcvUv = values["voltage_ocv"]?.toLongOrNull(),
        )
    }

    // MARK: - Storage

    fun mounts(): List<Mount> = RootManager.exec("cat /proc/mounts")
        .mapNotNull { line ->
            val parts = line.split(" ")
            if (parts.size < 4) null else Mount(parts[0], parts[1], parts[2], parts[3])
        }
        // Dozens of bind mounts and pseudo filesystems aren't interesting here.
        .filter {
            it.fsType !in setOf(
                "tmpfs", "devpts", "proc", "sysfs", "cgroup", "cgroup2", "bpf", "selinuxfs",
                "functionfs", "configfs", "pstore", "tracefs", "debugfs",
            )
        }

    // MARK: - Display

    fun panelName(): String? =
        RootManager.exec("cat /sys/class/drm/*/*panel*/name 2>/dev/null").firstOrNull()
            ?: RootManager.readNode("/sys/class/graphics/fb0/msm_fb_panel_info")

    // MARK: - System

    fun selinuxMode(): String? = RootManager.exec("getenforce").firstOrNull()

    fun kernelCmdline(): String? = RootManager.readNode("/proc/cmdline")

    /** Installed Magisk / KernelSU / APatch modules, from their `module.prop` files. */
    fun modules(): List<Module> {
        val lines = RootManager.exec(
            """for m in /data/adb/modules/*; do
                 if [ -d "${'$'}m" ]; then
                   id=${'$'}(basename ${'$'}m)
                   n=${'$'}(grep '^name=' ${'$'}m/module.prop 2>/dev/null | head -1 | cut -d= -f2-)
                   v=${'$'}(grep '^version=' ${'$'}m/module.prop 2>/dev/null | head -1 | cut -d= -f2-)
                   e=yes
                   if [ -f "${'$'}m/disable" ]; then e=no; fi
                   echo "${'$'}id|${'$'}n|${'$'}v|${'$'}e"
                 fi
               done""".trimIndent(),
        )
        return lines.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 4) return@mapNotNull null
            Module(
                id = parts[0],
                name = parts[1].ifBlank { parts[0] },
                version = parts[2].ifBlank { "—" },
                enabled = parts[3] == "yes",
            )
        }.sortedBy { it.name.lowercase() }
    }
}

/**
 * Per-core CPU usage from `/proc/stat`.
 *
 * `/proc/stat` gives cumulative jiffy counters, so a single read says nothing — usage is the
 * *difference* between two reads. This keeps the previous snapshot and returns the delta, which is
 * why the first sample after enabling root comes back empty.
 *
 * SELinux blocks this for unprivileged apps from Android 10, which is why cpuY has never shown CPU
 * usage. With root it works again.
 */
private object CpuStatSampler {

    private var previous: List<LongArray>? = null

    @Synchronized
    fun sample(): List<Float> {
        val current = RootManager.exec("cat /proc/stat")
            .filter { it.startsWith("cpu") && !it.startsWith("cpu ") }
            .mapNotNull { line ->
                val values = line.split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
                if (values.size >= 4) values.toLongArray() else null
            }

        val prev = previous
        previous = current
        if (prev == null || prev.size != current.size) return emptyList()

        return current.mapIndexed { index, now ->
            val before = prev[index]
            val idleNow = now[3] + now.getOrElse(4) { 0L }
            val idleBefore = before[3] + before.getOrElse(4) { 0L }
            val totalDelta = now.sum() - before.sum()
            val idleDelta = idleNow - idleBefore
            if (totalDelta <= 0) {
                0f
            } else {
                ((totalDelta - idleDelta).toFloat() / totalDelta).coerceIn(0f, 1f)
            }
        }
    }
}
