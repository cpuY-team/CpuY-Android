package com.cpuYteam.cpuycheapdeviceedition

import com.cpuYteam.cpuycheapdeviceedition.system.BetaDetector
import com.cpuYteam.cpuycheapdeviceedition.system.ReleaseChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures modelled on real `getprop` output. Collect more with
 * `adb shell getprop > fixture.txt` when a new device shows a wrong verdict.
 */
class BetaDetectorTest {

    private fun baseProps(vararg extra: Pair<String, String>): Map<String, String> = buildMap {
        put("ro.build.version.codename", "REL")
        put("ro.build.version.preview_sdk", "0")
        put("ro.build.type", "user")
        put("ro.build.tags", "release-keys")
        putAll(extra)
    }

    @Test
    fun `pixel stable build reports stable`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "google",
                "ro.build.version.incremental" to "12621605",
                "ro.build.display.id" to "BP1A.250505.005",
            ),
        )
        assertEquals(ReleaseChannel.STABLE, result.channel)
        assertTrue(result.evidence.isEmpty())
    }

    @Test
    fun `android preview reports developer preview`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "google",
                "ro.build.version.codename" to "Baklava",
                "ro.build.version.preview_sdk" to "1",
            ),
        )
        assertEquals(ReleaseChannel.DEVELOPER_PREVIEW, result.channel)
        assertTrue(result.evidence.any { it.key == "ro.build.version.preview_sdk" })
    }

    @Test
    fun `samsung one ui beta firmware detected from PDA suffix`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "samsung",
                "ro.build.PDA" to "S928BXXU3ZXKA",
                "ro.build.version.oneui" to "60101",
            ),
        )
        assertEquals(ReleaseChannel.BETA, result.channel)
        assertEquals("One UI 6.1.1", result.osName)
    }

    @Test
    fun `samsung stable firmware is not flagged`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "samsung",
                "ro.build.PDA" to "S928BXXU3AXK5",
                "ro.build.version.oneui" to "60101",
            ),
        )
        assertEquals(ReleaseChannel.STABLE, result.channel)
    }

    @Test
    fun `xiaomi dev channel build detected`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "Xiaomi",
                "ro.mi.os.version.incremental" to "OS2.0.203.0.DEV",
                "ro.mi.os.version.name" to "OS2.0",
            ),
        )
        assertEquals(ReleaseChannel.BETA, result.channel)
        assertEquals("HyperOS OS2.0", result.osName)
    }

    @Test
    fun `xiaomi closed beta detected from mod_device`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "Redmi",
                "ro.product.mod_device" to "sweet_global_alpha",
                "ro.miui.ui.version.name" to "V14",
            ),
        )
        assertEquals(ReleaseChannel.BETA, result.channel)
        assertEquals("MIUI 14", result.osName)
    }

    @Test
    fun `oneplus open beta detected from underscore separated ota string`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "OnePlus",
                "ro.build.version.ota" to "CPH2581_11_C.20_OpenBeta_1",
                "ro.build.version.oplusrom" to "15.0",
            ),
        )
        assertEquals(ReleaseChannel.BETA, result.channel)
    }

    @Test
    fun `oneplus stable ota string is not flagged`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "OnePlus",
                "ro.build.version.ota" to "CPH2581_11_C.20",
                "ro.build.version.oplusrom" to "15.0",
            ),
        )
        assertEquals(ReleaseChannel.STABLE, result.channel)
    }

    @Test
    fun `nothing os stable is not flagged`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "Nothing",
                "ro.build.display.id" to "Spacewar-U1.5-231016-1621",
            ),
        )
        assertEquals(ReleaseChannel.STABLE, result.channel)
    }

    @Test
    fun `nothing os open beta is flagged`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "Nothing",
                "ro.build.display.id" to "Spacewar-OpenBeta-2.5.3",
            ),
        )
        assertEquals(ReleaseChannel.BETA, result.channel)
    }

    @Test
    fun `userdebug image reports engineering build`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "google",
                "ro.build.type" to "userdebug",
                "ro.build.tags" to "test-keys",
            ),
        )
        assertEquals(ReleaseChannel.ENGINEERING, result.channel)
    }

    @Test
    fun `lineageos reports unofficial`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "Xiaomi",
                "ro.lineage.version" to "21.0-20240612-NIGHTLY-sweet",
            ),
        )
        assertEquals(ReleaseChannel.UNOFFICIAL, result.channel)
        assertEquals("LineageOS 21.0-20240612-NIGHTLY-sweet", result.osName)
    }

    @Test
    fun `unknown brand still caught by the generic sweep`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "somebrand",
                "ro.somebrand.os.version" to "3.1.0_Beta_2",
            ),
        )
        assertEquals(ReleaseChannel.BETA, result.channel)
        assertTrue(result.evidence.any { it.key == "ro.somebrand.os.version" })
    }

    @Test
    fun `generic sweep does not fire on words merely containing beta or dev`() {
        val result = BetaDetector.detect(
            baseProps(
                "ro.product.brand" to "somebrand",
                "ro.product.device" to "devon",
                "ro.somebrand.os.version" to "Betelgeuse-1.0",
            ),
        )
        assertEquals(ReleaseChannel.STABLE, result.channel)
    }

    @Test
    fun `empty property table reports unknown`() {
        val result = BetaDetector.detect(emptyMap())
        assertEquals(ReleaseChannel.UNKNOWN, result.channel)
    }
}
