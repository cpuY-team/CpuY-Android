package com.cpuYteam.cpuycheapdeviceedition.system

import android.media.MediaCodecList
import android.media.MediaDrm
import android.os.Build
import java.util.UUID

/**
 * What this device can decode, encode and play back protected.
 *
 * Neither reading needs a permission. Both are effectively immutable for the life of the device,
 * and enumerating codecs is slow enough to want a background dispatcher, so callers read once.
 */
object MediaCapabilities {

    data class Codec(
        val name: String,
        val mimeTypes: List<String>,
        val isEncoder: Boolean,
        val isHardwareAccelerated: Boolean,
    ) {
        /** "video/hevc, video/av01" — the formats, without the codec's vendor prefix noise. */
        val formats: String get() = mimeTypes.joinToString(", ")
    }

    /**
     * The Widevine security level: **L1** means protected video decodes in the TEE and HD
     * streaming works; **L3** means software-only, which is why some phones are stuck at SD on
     * Netflix and Prime Video. This one string answers the most-asked question about a device's
     * media stack, and there is no other way for a user to find it.
     */
    fun widevineLevel(): String? = runCatching {
        val widevine = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
        if (!MediaDrm.isCryptoSchemeSupported(widevine)) return null
        val drm = MediaDrm(widevine)
        val level = drm.getPropertyString("securityLevel")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            drm.close()
        } else {
            @Suppress("DEPRECATION")
            drm.release()
        }
        level.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun codecs(): List<Codec> = runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.map { info ->
            Codec(
                name = info.name,
                mimeTypes = info.supportedTypes.toList(),
                isEncoder = info.isEncoder,
                isHardwareAccelerated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    // Before API 29 there is no flag; software codecs are named by convention.
                    !info.name.startsWith("OMX.google.") && !info.name.startsWith("c2.android.")
                },
            )
        }.sortedWith(compareBy({ it.isEncoder }, { it.name }))
    }.getOrDefault(emptyList())

    /** Decoders only, hardware first — the list a user actually scans. */
    fun decoders(all: List<Codec> = codecs()): List<Codec> =
        all.filter { !it.isEncoder }.sortedWith(compareByDescending<Codec> { it.isHardwareAccelerated }.thenBy { it.name })

    fun encoders(all: List<Codec> = codecs()): List<Codec> =
        all.filter { it.isEncoder }.sortedWith(compareByDescending<Codec> { it.isHardwareAccelerated }.thenBy { it.name })
}
