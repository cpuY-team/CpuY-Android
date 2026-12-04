package com.cpuYteam.cpuycheapdeviceedition.system

/**
 * How this device's system image is put together.
 *
 * All of it comes from build properties, so it costs one [SystemProps] read and no permission.
 * The vendor security patch is the one worth looking at: it can lag the platform patch by a year
 * or more on devices whose maker has stopped shipping vendor updates, and nothing in Android's own
 * Settings shows the two side by side.
 */
object PlatformInfo {

    data class Info(
        val vendorSecurityPatch: String?,
        val treble: Boolean,
        val abUpdate: Boolean,
        val dynamicPartitions: Boolean,
    )

    fun read(): Info = Info(
        vendorSecurityPatch = SystemProps.vendorSecurityPatch(),
        treble = SystemProps.trebleEnabled(),
        abUpdate = SystemProps.isAbDevice(),
        dynamicPartitions = SystemProps.hasDynamicPartitions(),
    )
}
