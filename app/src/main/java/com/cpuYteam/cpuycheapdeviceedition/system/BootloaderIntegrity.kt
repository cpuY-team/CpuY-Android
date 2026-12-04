package com.cpuYteam.cpuycheapdeviceedition.system

import androidx.annotation.StringRes
import com.cpuYteam.cpuycheapdeviceedition.R

/** What the device's lock state actually appears to be, as opposed to what it claims. */
enum class LockVerdict(@param:StringRes val label: Int) {
    LOCKED(R.string.boot_verdict_locked),
    UNLOCKED(R.string.boot_verdict_unlocked),
    SPOOFED_LOCKED(R.string.boot_verdict_spoofed),
    INCONSISTENT(R.string.boot_verdict_inconsistent),
    UNKNOWN(R.string.boot_verdict_unknown),
}

data class BootloaderReport(
    val verdict: LockVerdict,
    val confidence: Confidence,
    @param:StringRes val summary: Int,
    val evidence: List<Evidence>,
)

/**
 * Works out whether a reported bootloader lock state is genuine.
 *
 * Modules like PlayIntegrityFix and TrickyStore exist to make an unlocked device claim it is
 * locked, so banking and DRM apps keep working. They do it by rewriting the properties an app would
 * read — which means the single property everyone checks, `ro.boot.verifiedbootstate`, is precisely
 * the one that lies. cpuY used to read `ro.boot.flash.locked` and believe it.
 *
 * What spoofing cannot easily do is rewrite *every* signal consistently. Verified boot state, the
 * vbmeta device state, the flash lock flag, dm-verity mode, whether OEM unlocking is allowed, and
 * whether root is running right now all describe one underlying fact from different angles. A
 * genuinely locked device agrees with itself; a spoofed one contradicts itself somewhere.
 *
 * The strongest contradiction is root: a truly locked bootloader cannot boot a patched image, so an
 * active root shell alongside `verifiedbootstate=green` is not a borderline signal — it is proof
 * the reported state is false.
 *
 * [analyse] is a pure function of a property map so it can be tested against recorded `getprop`
 * output. See `BootloaderIntegrityTest`.
 */
object BootloaderIntegrity {

    fun analyse(props: Map<String, String>, rootActive: Boolean): BootloaderReport {
        val evidence = mutableListOf<Evidence>()

        val verifiedBootState = props["ro.boot.verifiedbootstate"]?.lowercase()
        val vbmetaState = props["ro.boot.vbmeta.device_state"]?.lowercase()
        val flashLocked = props["ro.boot.flash.locked"]
        val verityMode = props["ro.boot.veritymode"]?.lowercase()
        val oemUnlockAllowed = props["sys.oem_unlock_allowed"]
        val warrantyBit = props["ro.boot.warranty_bit"] ?: props["ro.warranty_bit"]
        val debuggable = props["ro.debuggable"]
        val secure = props["ro.secure"]

        // What the device claims, taking the property everyone reads at face value first.
        val claimsLocked = verifiedBootState == "green" ||
            flashLocked == "1" ||
            vbmetaState == "locked"

        val claimsUnlocked = verifiedBootState in setOf("orange", "yellow", "red") ||
            flashLocked == "0" ||
            vbmetaState == "unlocked"

        // MARK: - What each signal says on its own

        verifiedBootState?.let {
            evidence += Evidence(
                "ro.boot.verifiedbootstate", it,
                when (it) {
                    "green" -> R.string.boot_ev_vbs_green
                    "yellow" -> R.string.boot_ev_vbs_yellow
                    "orange" -> R.string.boot_ev_vbs_orange
                    "red" -> R.string.boot_ev_vbs_red
                    else -> R.string.boot_ev_vbs_unknown
                },
            )
        }
        vbmetaState?.let {
            evidence += Evidence("ro.boot.vbmeta.device_state", it, R.string.boot_ev_vbmeta)
        }
        flashLocked?.let {
            evidence += Evidence(
                "ro.boot.flash.locked", it,
                if (it == "1") R.string.boot_ev_flash_locked else R.string.boot_ev_flash_unlocked,
            )
        }
        verityMode?.let {
            evidence += Evidence(
                "ro.boot.veritymode", it,
                if (it == "enforcing") {
                    R.string.boot_ev_verity_enforcing
                } else {
                    R.string.boot_ev_verity_off
                },
            )
        }
        oemUnlockAllowed?.let {
            evidence += Evidence(
                "sys.oem_unlock_allowed", it,
                if (it == "1") R.string.boot_ev_oem_unlock_on else R.string.boot_ev_oem_unlock_off,
            )
        }
        warrantyBit?.let {
            evidence += Evidence(
                "ro.boot.warranty_bit", it,
                if (it == "1") R.string.boot_ev_warranty_blown else R.string.boot_ev_warranty_intact,
            )
        }

        // MARK: - Contradictions

        val contradictions = mutableListOf<Evidence>()

        if (claimsLocked && rootActive) {
            contradictions += Evidence(KEY_ROOT, "granted", R.string.boot_contra_root)
        }
        if (verifiedBootState == "green" && vbmetaState == "unlocked") {
            contradictions += Evidence(
                "ro.boot.verifiedbootstate vs ro.boot.vbmeta.device_state", "green vs unlocked",
                R.string.boot_contra_vbs_vbmeta,
            )
        }
        if (verifiedBootState == "green" && flashLocked == "0") {
            contradictions += Evidence(
                "ro.boot.verifiedbootstate vs ro.boot.flash.locked", "green vs 0",
                R.string.boot_contra_vbs_flash,
            )
        }
        if (claimsLocked && verityMode != null && verityMode != "enforcing") {
            contradictions += Evidence("ro.boot.veritymode", verityMode, R.string.boot_contra_verity)
        }
        if (claimsLocked && oemUnlockAllowed == "1") {
            contradictions += Evidence("sys.oem_unlock_allowed", "1", R.string.boot_contra_oem_unlock)
        }
        if (claimsLocked && warrantyBit == "1") {
            contradictions += Evidence("ro.boot.warranty_bit", "1", R.string.boot_contra_warranty)
        }
        if (claimsLocked && debuggable == "1") {
            contradictions += Evidence("ro.debuggable", "1", R.string.boot_contra_debuggable)
        }
        if (claimsLocked && secure == "0") {
            contradictions += Evidence("ro.secure", "0", R.string.boot_contra_secure)
        }

        evidence += contradictions

        // A blown warranty fuse only proves the device was unlocked at some point — it legitimately
        // stays blown after relocking. Same for OEM unlocking being switched on. Both are reported,
        // but on their own they mean "inconsistent", not "spoofed".
        val proofOfSpoof = contradictions.any {
            it.key == KEY_ROOT ||
                it.key.startsWith("ro.boot.verifiedbootstate vs") ||
                it.key == "ro.boot.veritymode" ||
                it.key == "ro.debuggable" ||
                it.key == "ro.secure"
        }

        val verdict = when {
            props.isEmpty() -> LockVerdict.UNKNOWN
            claimsLocked && proofOfSpoof -> LockVerdict.SPOOFED_LOCKED
            claimsLocked && contradictions.isNotEmpty() -> LockVerdict.INCONSISTENT
            claimsLocked -> LockVerdict.LOCKED
            claimsUnlocked -> LockVerdict.UNLOCKED
            else -> LockVerdict.UNKNOWN
        }

        return BootloaderReport(
            verdict = verdict,
            confidence = when (verdict) {
                LockVerdict.SPOOFED_LOCKED, LockVerdict.LOCKED, LockVerdict.UNLOCKED -> Confidence.HIGH
                LockVerdict.INCONSISTENT -> Confidence.MEDIUM
                LockVerdict.UNKNOWN -> Confidence.LOW
            },
            summary = when (verdict) {
                LockVerdict.LOCKED -> R.string.boot_summary_locked
                LockVerdict.UNLOCKED -> R.string.boot_summary_unlocked
                LockVerdict.SPOOFED_LOCKED -> R.string.boot_summary_spoofed
                LockVerdict.INCONSISTENT -> R.string.boot_summary_inconsistent
                LockVerdict.UNKNOWN -> R.string.boot_summary_unknown
            },
            evidence = evidence,
        )
    }

    /** Not a property — the one piece of evidence that comes from the running system. */
    const val KEY_ROOT = "root access"
}
