package com.cpuYteam.cpuycheapdeviceedition.system

import android.os.Build

/**
 * Access to the Android property store (`getprop`).
 *
 * Two paths, because neither alone is enough:
 *
 * - **Single lookups** go through `android.os.SystemProperties` by reflection. Fast, no process
 *   spawn. This is the path [SecurityInfo.systemProperty] already used.
 * - **The whole table** comes from running `getprop` once and parsing it. There is no public API to
 *   enumerate properties, and enumeration is exactly what the detectors need — they sweep for
 *   OEM-specific keys that cannot be named in advance.
 *
 * Neither path needs root. The parsed table is cached for the life of the process: `ro.*`
 * properties are immutable by definition, and the few mutable ones read here do not change while
 * the app runs.
 */
object SystemProps {

    @Volatile
    private var cachedTable: Map<String, String>? = null

    private val getMethod by lazy {
        runCatching {
            Class.forName("android.os.SystemProperties")
                .getMethod("get", String::class.java, String::class.java)
        }.getOrNull()
    }

    /** A single property, or [default] when unset or unreadable. */
    fun get(key: String, default: String = ""): String {
        getMethod?.let { method ->
            runCatching { method.invoke(null, key, default) as? String }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return cachedTable?.get(key) ?: default
    }

    /** A single property, or null when unset. */
    fun getOrNull(key: String): String? = get(key).takeIf { it.isNotBlank() }

    /**
     * The whole property table. Blocking — call it off the main thread.
     *
     * `getprop` prints one `[key]: [value]` pair per line.
     */
    fun all(): Map<String, String> {
        cachedTable?.let { return it }
        return synchronized(this) {
            cachedTable ?: readTable().also { cachedTable = it }
        }
    }

    private val LINE = Regex("""^\[(.+?)]:\s*\[(.*)]$""")

    private fun readTable(): Map<String, String> = runCatching {
        val process = ProcessBuilder("getprop").redirectErrorStream(true).start()
        val table = process.inputStream.bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                LINE.matchEntire(line.trim())?.let { it.groupValues[1] to it.groupValues[2] }
            }.toMap()
        }
        process.waitFor()
        table
    }.getOrDefault(emptyMap())

    // MARK: - Convenience readers

    fun isAbDevice(): Boolean = get("ro.build.ab_update") == "true"

    fun hasDynamicPartitions(): Boolean = get("ro.boot.dynamic_partitions") == "true"

    fun trebleEnabled(): Boolean = get("ro.treble.enabled") == "true"

    /**
     * The vendor image's own security patch date, which can lag the platform one badly — that gap
     * is the interesting part, so it is shown next to `Build.VERSION.SECURITY_PATCH` rather than
     * instead of it.
     */
    fun vendorSecurityPatch(): String? =
        getOrNull("ro.vendor.build.security_patch")
            ?: getOrNull("ro.vendor.build.version.security_patch")

    /** The SoC, preferring the API 31+ Build fields and falling back to properties. */
    fun socModel(): String? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            Build.SOC_MODEL != Build.UNKNOWN -> Build.SOC_MODEL
        else -> getOrNull("ro.soc.model") ?: getOrNull("ro.board.platform")
    }
}
