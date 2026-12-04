package com.cpuYteam.cpuycheapdeviceedition

import com.cpuYteam.cpuycheapdeviceedition.system.BootloaderIntegrity
import com.cpuYteam.cpuycheapdeviceedition.system.LockVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BootloaderIntegrity.analyse] is a pure function of a property map, which is the whole reason it
 * can be tested at all. To add a case from a real device: `adb shell getprop`, then transcribe the
 * handful of `ro.boot.*` lines below.
 */
class BootloaderIntegrityTest {

    @Test
    fun `genuinely locked device reports locked`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.vbmeta.device_state" to "locked",
                "ro.boot.flash.locked" to "1",
                "ro.boot.veritymode" to "enforcing",
                "sys.oem_unlock_allowed" to "0",
                "ro.debuggable" to "0",
                "ro.secure" to "1",
            ),
            rootActive = false,
        )
        assertEquals(LockVerdict.LOCKED, report.verdict)
    }

    @Test
    fun `honestly unlocked device reports unlocked`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "orange",
                "ro.boot.vbmeta.device_state" to "unlocked",
                "ro.boot.flash.locked" to "0",
                "ro.boot.veritymode" to "enforcing",
            ),
            rootActive = true,
        )
        assertEquals(LockVerdict.UNLOCKED, report.verdict)
    }

    @Test
    fun `root running while claiming locked is proof of spoofing`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.vbmeta.device_state" to "locked",
                "ro.boot.flash.locked" to "1",
                "ro.boot.veritymode" to "enforcing",
            ),
            rootActive = true,
        )
        assertEquals(LockVerdict.SPOOFED_LOCKED, report.verdict)
        assertTrue(report.evidence.any { it.key == BootloaderIntegrity.KEY_ROOT })
    }

    @Test
    fun `verifiedbootstate disagreeing with vbmeta is spoofing`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.vbmeta.device_state" to "unlocked",
                "ro.boot.veritymode" to "enforcing",
            ),
            rootActive = false,
        )
        assertEquals(LockVerdict.SPOOFED_LOCKED, report.verdict)
    }

    @Test
    fun `claiming locked with verity disabled is spoofing`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.flash.locked" to "1",
                "ro.boot.veritymode" to "disabled",
            ),
            rootActive = false,
        )
        assertEquals(LockVerdict.SPOOFED_LOCKED, report.verdict)
    }

    @Test
    fun `relocked device with blown warranty fuse is inconsistent, not spoofed`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.vbmeta.device_state" to "locked",
                "ro.boot.flash.locked" to "1",
                "ro.boot.veritymode" to "enforcing",
                "ro.boot.warranty_bit" to "1",
            ),
            rootActive = false,
        )
        // The fuse only proves it was unlocked once; relocking afterwards is legitimate.
        assertEquals(LockVerdict.INCONSISTENT, report.verdict)
    }

    @Test
    fun `oem unlocking enabled alone does not mean spoofed`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.flash.locked" to "1",
                "ro.boot.veritymode" to "enforcing",
                "sys.oem_unlock_allowed" to "1",
            ),
            rootActive = false,
        )
        assertEquals(LockVerdict.INCONSISTENT, report.verdict)
    }

    @Test
    fun `debuggable build claiming verified boot is spoofing`() {
        val report = BootloaderIntegrity.analyse(
            mapOf(
                "ro.boot.verifiedbootstate" to "green",
                "ro.boot.flash.locked" to "1",
                "ro.debuggable" to "1",
            ),
            rootActive = false,
        )
        assertEquals(LockVerdict.SPOOFED_LOCKED, report.verdict)
    }

    @Test
    fun `device exposing nothing reports unknown`() {
        assertEquals(LockVerdict.UNKNOWN, BootloaderIntegrity.analyse(emptyMap(), false).verdict)
    }
}
