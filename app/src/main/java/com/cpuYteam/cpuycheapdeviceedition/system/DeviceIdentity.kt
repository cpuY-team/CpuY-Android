package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale

/**
 * The Android counterpart to the iOS `DeviceIdentity`.
 *
 * iOS needs a lookup table because `uname()` only reports "iPhone17,2". Android is friendlier —
 * `Build.MODEL` / `Build.MANUFACTURER` are already the marketing names — so the table work moves
 * to the SoC instead (see [SocIdentity]).
 */
object DeviceIdentity {

    val manufacturer: String = Build.MANUFACTURER.replaceFirstChar { it.titlecase(Locale.US) }
    val model: String = Build.MODEL
    val device: String = Build.DEVICE
    val product: String = Build.PRODUCT
    val board: String = Build.BOARD
    val hardware: String = Build.HARDWARE
    val brand: String = Build.BRAND
    val bootloader: String = Build.BOOTLOADER
    val buildId: String = Build.DISPLAY
    val fingerprint: String = Build.FINGERPRINT
    val tags: String = Build.TAGS ?: "—"
    val buildType: String = Build.TYPE ?: "—"
    val abis: List<String> = Build.SUPPORTED_ABIS.toList()

    /** "Pixel 7a" — already a marketing name, prefixed with the maker when it isn't redundant. */
    val marketingName: String
        get() = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"

    val sdkInt: Int = Build.VERSION.SDK_INT

    fun androidVersion(context: Context): String =
        Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: context.getString(R.string.common_unknown)

    /** "Android 14 · API 34" — the platform names stay untranslated, as Android itself does. */
    fun androidVersionLong(context: Context): String =
        "Android ${androidVersion(context)} · API $sdkInt"

    fun securityPatch(context: Context): String =
        Build.VERSION.SECURITY_PATCH.ifBlank { context.getString(R.string.common_unknown) }

    fun radioVersion(context: Context): String =
        Build.getRadioVersion()?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.common_unavailable)

    val is64Bit: Boolean
        get() = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()

    /** Whether this is an emulator — the analogue of the iOS Simulator check. */
    val isEmulator: Boolean
        get() = Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.startsWith("unknown") ||
            Build.MODEL.contains("google_sdk", ignoreCase = true) ||
            Build.MODEL.contains("Emulator", ignoreCase = true) ||
            Build.MODEL.contains("Android SDK built for", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.PRODUCT.contains("sdk")

    /** The user-chosen device name ("Nathan's Phone"), the closest thing to `UIDevice.current.name`. */
    fun userDeviceName(context: Context): String =
        runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()?.takeIf { !it.isNullOrBlank() } ?: marketingName

    /**
     * Region and language are shown in the language the user is reading, which is what
     * `getDisplayCountry(default)` already does — "France" in English, "France" in French,
     * "Allemagne" vs "Germany" where they differ.
     */
    fun regionText(context: Context): String {
        val locale = Locale.getDefault()
        val country = locale.country
        if (country.isBlank()) return context.getString(R.string.common_unknown)
        return locale.getDisplayCountry(Locale.getDefault()).ifBlank { country }
    }

    fun languageText(): String {
        val locale = Locale.getDefault()
        return locale.getDisplayLanguage(Locale.getDefault())
            .ifBlank { locale.language }
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}
