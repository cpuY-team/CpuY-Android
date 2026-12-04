package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.os.Build
import com.cpuYteam.cpuycheapdeviceedition.R

/**
 * Resolves the SoC code Android reports ("SM8650", "mt6768", "Exynos 9810") into the chip it
 * actually is, via the bundled catalog in [SocCatalog].
 *
 * This is the counterpart to the iOS `DeviceIdentity`: the platform hands you a part number, not a
 * name, so a hand-maintained table has to bridge the gap. Anything the catalog doesn't cover is
 * reported as its raw code rather than guessed at.
 */
object SocIdentity {

    data class Match(
        /** "Snapdragon 8 Gen 3", or the raw code when the chip isn't in the catalog. */
        val name: String,
        val vendor: String,
        /** The raw code Android reported, e.g. "SM8650". */
        val rawCode: String,
        val isKnown: Boolean,
        /** The full catalog entry, when there is one. */
        val soc: Soc? = null,
    )

    /** The raw SoC code, from the best source the running API level offers. */
    val rawCode: String
        get() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val soc = Build.SOC_MODEL
                if (soc.isNotBlank() && !soc.equals(Build.UNKNOWN, ignoreCase = true)) return soc
            }
            val hardware = Build.HARDWARE
            if (hardware.isNotBlank() && !hardware.equals("qcom", ignoreCase = true)) return hardware
            return Build.BOARD.ifBlank { hardware }
        }

    /** The SoC vendor Android reports directly (API 31+), otherwise inferred from the code. */
    fun rawVendor(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vendor = Build.SOC_MANUFACTURER
            if (vendor.isNotBlank() && !vendor.equals(Build.UNKNOWN, ignoreCase = true)) return vendor
        }
        return inferVendor(context, rawCode)
    }

    fun current(context: Context): Match = resolve(context, rawCode)

    fun resolve(context: Context, code: String): Match {
        SocCatalog.resolve(context, code)?.let { soc ->
            return Match(
                name = soc.name,
                vendor = soc.vendor,
                rawCode = code,
                isKnown = true,
                soc = soc,
            )
        }
        return Match(
            name = code.ifBlank { context.getString(R.string.common_unknown) },
            vendor = rawVendor(context),
            rawCode = code,
            isKnown = false,
        )
    }

    /** Vendor names are proper nouns — the only translated outcome is "unknown". */
    private fun inferVendor(context: Context, code: String): String {
        val key = code.uppercase()
        return when {
            key.startsWith("SM") || key.startsWith("SDM") || key.startsWith("MSM") ||
                key.startsWith("QCOM") || key.startsWith("QM") -> "Qualcomm"
            key.startsWith("MT") -> "MediaTek"
            key.startsWith("EXYNOS") || key.startsWith("UNIVERSAL") || key.startsWith("S5E") -> "Samsung"
            key.startsWith("ZUMA") || key.startsWith("GS") -> "Google"
            key.startsWith("UMS") || key.startsWith("SC") || key.startsWith("T6") -> "Unisoc"
            key.startsWith("KIRIN") || key.startsWith("HI") -> "HiSilicon"
            else -> context.getString(R.string.common_unknown)
        }
    }
}
