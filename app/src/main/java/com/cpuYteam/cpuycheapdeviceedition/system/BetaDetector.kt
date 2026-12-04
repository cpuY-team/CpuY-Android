package com.cpuYteam.cpuycheapdeviceedition.system

import androidx.annotation.StringRes
import com.cpuYteam.cpuycheapdeviceedition.R

/** What kind of build the device is running. */
enum class ReleaseChannel(@param:StringRes val label: Int, @param:StringRes val summary: Int) {
    STABLE(R.string.channel_stable, R.string.channel_summary_stable),
    BETA(R.string.channel_beta, R.string.channel_summary_beta),
    DEVELOPER_PREVIEW(R.string.channel_preview, R.string.channel_summary_preview),
    ENGINEERING(R.string.channel_engineering, R.string.channel_summary_engineering),
    UNOFFICIAL(R.string.channel_unofficial, R.string.channel_summary_unofficial),
    UNKNOWN(R.string.channel_unknown, R.string.channel_summary_unknown),
}

data class ReleaseChannelResult(
    val channel: ReleaseChannel,
    val confidence: Confidence,
    /** "HyperOS 2.0", "One UI 6.1" — the vendor skin, when it can be named. */
    val osName: String?,
    val evidence: List<Evidence>,
) {
    val isStable: Boolean get() = channel == ReleaseChannel.STABLE

    /** True when the verdict came only from the generic sweep, so it deserves hedging. */
    val isHint: Boolean
        get() = channel == ReleaseChannel.BETA && confidence == Confidence.MEDIUM
}

/**
 * Works out whether the ROM is a beta, preview, engineering or custom build.
 *
 * No property means "this is a beta" across vendors — every OEM signals it differently, and some
 * don't signal it at all. So this is an evidence engine rather than a boolean: it collects every
 * signal it recognises, reports the verdict *and* the properties behind it, and states a
 * confidence. The UI shows the evidence, which makes a wrong answer on some unseen device
 * diagnosable rather than mysterious.
 *
 * A "Stable" verdict means no markers were found — never that none exist.
 *
 * [detect] is a pure function of the property table so it can be tested against recorded `getprop`
 * dumps from real devices. See `BetaDetectorTest`.
 */
object BetaDetector {

    /**
     * Words that mark a pre-release build when they appear in a version-ish value.
     *
     * The boundaries are lookarounds on alphanumerics rather than `\b`, because vendor version
     * strings separate tokens with underscores and dots — `\b` treats `_` as a word character and
     * would miss `..._Beta_1`, which is exactly the shape OnePlus and Xiaomi use. Non-alphanumeric
     * boundaries still reject `devon` and `Betelgeuse`.
     *
     * `OpenBeta` is listed explicitly because several vendors write it as one word, so no boundary
     * separates `Open` from `Beta`.
     */
    private val BETA_WORDS = Regex(
        """(?<![A-Za-z0-9])(open[_ -]?beta|beta|preview|dev|developer|alpha|canary|soak|trial|internal|testing)(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )

    /** As [BETA_WORDS] but only the unambiguous ones, for vendor strings that embed build codes. */
    private val STRONG_BETA_WORDS = Regex(
        """(?<![A-Za-z0-9])(open[_ -]?beta|beta|preview|soak)(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )

    /** Keys worth sweeping when no OEM rule matched. */
    private val VERSIONISH_KEY = Regex("""(version|rom|ota|build|ui|release)""", RegexOption.IGNORE_CASE)

    /** Keys that routinely contain these words for unrelated reasons. */
    private val SWEEP_KEY_DENYLIST = Regex(
        """(security_patch|fingerprint|description|^ro\.build\.tags$|^ro\.build\.type$|date|sdk|codename)""",
        RegexOption.IGNORE_CASE,
    )

    private val CUSTOM_ROM_KEYS = listOf(
        "ro.lineage.version", "ro.lineage.build.version", "ro.modversion",
        "ro.pa.version", "ro.crdroid.version", "ro.evolution.version",
        "ro.rising.version", "ro.aosp.version", "ro.omni.version",
        "ro.potato.version", "ro.derp.version", "ro.pixelexperience.version",
    )

    fun detect(props: Map<String, String>): ReleaseChannelResult {
        val evidence = mutableListOf<Evidence>()

        val previewEvidence = universalPreviewRules(props)
        val oemEvidence = oemRules(props)
        val engineeringEvidence = engineeringRules(props)
        val customEvidence = customRomRules(props)

        evidence += previewEvidence
        evidence += oemEvidence
        evidence += engineeringEvidence
        evidence += customEvidence

        // Only sweep when nothing specific fired — the sweep is the fallback for brands this table
        // has never seen, and its hits are the least trustworthy.
        val sweepEvidence = if (previewEvidence.isEmpty() && oemEvidence.isEmpty()) {
            genericSweep(props, alreadyReported = evidence.map { it.key }.toSet())
        } else {
            emptyList()
        }
        evidence += sweepEvidence

        val channel = when {
            previewEvidence.isNotEmpty() -> ReleaseChannel.DEVELOPER_PREVIEW
            oemEvidence.isNotEmpty() -> ReleaseChannel.BETA
            sweepEvidence.isNotEmpty() -> ReleaseChannel.BETA
            customEvidence.isNotEmpty() -> ReleaseChannel.UNOFFICIAL
            engineeringEvidence.isNotEmpty() -> ReleaseChannel.ENGINEERING
            props.isEmpty() -> ReleaseChannel.UNKNOWN
            else -> ReleaseChannel.STABLE
        }

        val confidence = when {
            channel == ReleaseChannel.UNKNOWN -> Confidence.LOW
            previewEvidence.isNotEmpty() || oemEvidence.isNotEmpty() -> Confidence.HIGH
            customEvidence.isNotEmpty() || engineeringEvidence.isNotEmpty() -> Confidence.HIGH
            sweepEvidence.isNotEmpty() -> Confidence.MEDIUM
            // "Stable" is the absence of evidence, which is never provable.
            else -> Confidence.MEDIUM
        }

        return ReleaseChannelResult(
            channel = channel,
            confidence = confidence,
            osName = detectOsName(props),
            evidence = evidence,
        )
    }

    // MARK: - Universal: the platform says it is a preview

    private fun universalPreviewRules(props: Map<String, String>): List<Evidence> {
        val out = mutableListOf<Evidence>()

        val codename = props["ro.build.version.codename"]
        if (!codename.isNullOrBlank() && !codename.equals("REL", ignoreCase = true)) {
            out += Evidence("ro.build.version.codename", codename, R.string.beta_ev_codename)
        }

        val previewSdk = props["ro.build.version.preview_sdk"]?.toIntOrNull() ?: 0
        if (previewSdk > 0) {
            out += Evidence(
                "ro.build.version.preview_sdk", previewSdk.toString(),
                R.string.beta_ev_preview_sdk,
            )
        }

        return out
    }

    // MARK: - Universal: debug images

    private fun engineeringRules(props: Map<String, String>): List<Evidence> {
        val out = mutableListOf<Evidence>()

        props["ro.build.type"]?.let { type ->
            if (type == "userdebug" || type == "eng") {
                out += Evidence("ro.build.type", type, R.string.beta_ev_debug_variant)
            }
        }

        props["ro.build.tags"]?.let { tags ->
            if (tags.contains("test-keys") || tags.contains("dev-keys")) {
                out += Evidence("ro.build.tags", tags, R.string.beta_ev_not_release_keys)
            }
        }

        return out
    }

    private fun customRomRules(props: Map<String, String>): List<Evidence> =
        CUSTOM_ROM_KEYS.mapNotNull { key ->
            props[key]?.takeIf { it.isNotBlank() }?.let { value ->
                Evidence(key, value, R.string.beta_ev_custom_rom)
            }
        }

    // MARK: - Per-OEM rules

    private fun oemRules(props: Map<String, String>): List<Evidence> {
        val brand = (props["ro.product.brand"] ?: props["ro.product.manufacturer"] ?: "").lowercase()
        val out = mutableListOf<Evidence>()

        // Xiaomi / Redmi / POCO — HyperOS and MIUI.
        if (brand in setOf("xiaomi", "redmi", "poco")) {
            listOf("ro.mi.os.version.incremental", "ro.build.version.incremental").forEach { key ->
                props[key]?.let { value ->
                    if (value.contains(".DEV", ignoreCase = true)) {
                        out += Evidence(key, value, R.string.beta_ev_xiaomi_dev)
                    }
                }
            }
            props["ro.product.mod_device"]?.let { value ->
                if (value.endsWith("_alpha") || value.contains("_beta")) {
                    out += Evidence("ro.product.mod_device", value, R.string.beta_ev_xiaomi_alpha)
                }
            }
        }

        // Samsung — One UI beta firmware carries a 'Z' in the PDA build suffix.
        if (brand == "samsung") {
            props["ro.build.PDA"]?.let { pda ->
                if (Regex("""[0-9]Z[A-Z]{3}$""").containsMatchIn(pda)) {
                    out += Evidence("ro.build.PDA", pda, R.string.beta_ev_samsung_pda)
                }
            }
        }

        // Oplus family: OnePlus, OPPO, realme.
        if (brand in setOf("oneplus", "oppo", "realme")) {
            listOf(
                "ro.build.version.ota", "ro.build.version.oplusrom", "ro.build.version.opporom",
                "ro.build.soft.version", "ro.build.ota.versionname", "ro.oxygen.version",
                "ro.build.version.realmeui",
            ).forEach { key ->
                props[key]?.let { value ->
                    if (STRONG_BETA_WORDS.containsMatchIn(value)) {
                        out += Evidence(key, value, R.string.beta_ev_oplus)
                    }
                }
            }
        }

        // Nothing OS.
        if (brand == "nothing") {
            listOf("ro.build.display.id", "ro.build.version.incremental", "ro.nothing.version")
                .forEach { key ->
                    props[key]?.let { value ->
                        if (BETA_WORDS.containsMatchIn(value)) {
                            out += Evidence(key, value, R.string.beta_ev_nothing)
                        }
                    }
                }
        }

        // vivo / iQOO.
        if (brand in setOf("vivo", "iqoo")) {
            listOf("ro.vivo.os.build.display.id", "ro.vivo.os.version", "ro.vivo.product.version")
                .forEach { key ->
                    props[key]?.let { value ->
                        if (BETA_WORDS.containsMatchIn(value)) {
                            out += Evidence(key, value, R.string.beta_ev_vivo)
                        }
                    }
                }
        }

        // Honor / Huawei.
        if (brand in setOf("honor", "huawei")) {
            listOf("ro.build.version.emui", "ro.build.version.magic", "ro.build.display.id")
                .forEach { key ->
                    props[key]?.let { value ->
                        if (BETA_WORDS.containsMatchIn(value)) {
                            out += Evidence(key, value, R.string.beta_ev_honor)
                        }
                    }
                }
        }

        // Motorola — pre-release rings are called "soak tests".
        if (brand in setOf("motorola", "moto", "lenovo")) {
            listOf("ro.build.version.full", "ro.build.display.id").forEach { key ->
                props[key]?.let { value ->
                    if (STRONG_BETA_WORDS.containsMatchIn(value)) {
                        out += Evidence(key, value, R.string.beta_ev_motorola)
                    }
                }
            }
        }

        // Asus, Sony, Transsion (Tecno / Infinix / itel).
        if (brand in setOf("asus", "sony", "tecno", "infinix", "itel")) {
            listOf(
                "ro.build.asus.version", "ro.asus.ui.version", "ro.semc.version.cust",
                "ro.tranos.version", "ro.os_product.version", "ro.build.display.id",
            ).forEach { key ->
                props[key]?.let { value ->
                    if (BETA_WORDS.containsMatchIn(value)) {
                        out += Evidence(key, value, R.string.beta_ev_vendor_version)
                    }
                }
            }
        }

        return out
    }

    // MARK: - Fallback sweep for brands the table doesn't know

    private fun genericSweep(
        props: Map<String, String>,
        alreadyReported: Set<String>,
    ): List<Evidence> = props.asSequence()
        .filter { (key, _) -> key !in alreadyReported }
        .filter { (key, _) -> VERSIONISH_KEY.containsMatchIn(key) }
        .filter { (key, _) -> !SWEEP_KEY_DENYLIST.containsMatchIn(key) }
        .filter { (_, value) -> value.isNotBlank() && BETA_WORDS.containsMatchIn(value) }
        .map { (key, value) -> Evidence(key, value, R.string.beta_ev_generic_scan) }
        .take(8)
        .toList()

    // MARK: - Vendor OS naming, for display next to the verdict

    fun detectOsName(props: Map<String, String>): String? {
        props["ro.mi.os.version.name"]?.takeIf { it.isNotBlank() }?.let { return "HyperOS $it" }
        props["ro.miui.ui.version.name"]?.takeIf { it.isNotBlank() }
            ?.let { return "MIUI ${it.removePrefix("V")}" }
        props["ro.build.version.oneui"]?.toIntOrNull()?.let { raw ->
            val major = raw / 10000
            val minor = (raw / 100) % 100
            val patch = raw % 100
            return "One UI $major.$minor" + if (patch > 0) ".$patch" else ""
        }
        props["ro.build.version.oplusrom"]?.takeIf { it.isNotBlank() }
            ?.let { return "ColorOS/OxygenOS $it" }
        props["ro.build.version.realmeui"]?.takeIf { it.isNotBlank() }?.let { return "realme UI $it" }
        props["ro.vivo.os.version"]?.takeIf { it.isNotBlank() }
            ?.let { return "Funtouch/OriginOS $it" }
        props["ro.build.version.magic"]?.takeIf { it.isNotBlank() }?.let { return "MagicOS $it" }
        props["ro.build.version.emui"]?.takeIf { it.isNotBlank() }?.let { return "EMUI $it" }
        props["ro.tranos.version"]?.takeIf { it.isNotBlank() }?.let { return it }
        props["ro.lineage.version"]?.takeIf { it.isNotBlank() }?.let { return "LineageOS $it" }
        return null
    }
}
