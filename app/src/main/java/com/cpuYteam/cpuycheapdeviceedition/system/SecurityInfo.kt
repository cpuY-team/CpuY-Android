package com.cpuYteam.cpuycheapdeviceedition.system

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootInfo
import java.io.File

/**
 * The counterpart to the iOS `SecurityView`: biometrics, lock state, and the root check that
 * stands in for iOS jailbreak detection.
 *
 * Every state here is an enum with its display text alongside. The Security screen decides red or
 * green from the enum, never from the words — otherwise translating "Enforcing" would quietly turn
 * a correctly-configured device orange.
 */
object SecurityInfo {

    enum class Biometric { FINGERPRINT, FACE, IRIS }

    enum class Encryption {
        UNSUPPORTED, INACTIVE, ACTIVE, ACTIVE_DEFAULT_KEY, ACTIVE_PER_USER, UNKNOWN;

        val isActive: Boolean
            get() = this == ACTIVE || this == ACTIVE_DEFAULT_KEY || this == ACTIVE_PER_USER
    }

    enum class BootState { GREEN, YELLOW, ORANGE, RED, UNKNOWN }

    enum class Selinux { ENFORCING, PERMISSIVE, UNKNOWN, UNAVAILABLE }

    enum class RootSignalKind { TEST_KEYS, PATH_FOUND, ROOT_MANAGER, SYSTEM_WRITABLE }

    /** A single root indicator: what kind it is, plus the path or package that triggered it. */
    data class RootSignal(val kind: RootSignalKind, val detail: String? = null)

    data class Info(
        val biometrics: List<Biometric>,
        val deviceSecure: Boolean,
        val encryption: Encryption,
        val securityPatch: String,
        val verifiedBoot: BootState,
        val bootloaderLocked: Boolean?,
        val bootloaderReport: BootloaderReport,
        val releaseChannel: ReleaseChannelResult,
        val selinux: Selinux,
        val rooted: Boolean,
        val rootSignals: List<RootSignal>,
        val developerOptions: Boolean,
        val adbEnabled: Boolean,
        val biometricsText: String,
        val encryptionText: String,
        val verifiedBootText: String,
        val selinuxText: String,
        val rootSignalTexts: List<String>,
        /** `getenforce` output, when root is granted. */
        val liveSelinux: String?,
    )

    /**
     * @param rootActive whether a root shell is granted **right now**. This is the single
     *   strongest input to [BootloaderIntegrity]: a locked bootloader cannot boot a patched image,
     *   so root running alongside a "locked" claim disproves the claim outright.
     */
    fun info(context: Context, rootActive: Boolean = false): Info {
        val pm = context.packageManager
        val biometrics = buildList {
            if (pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) add(Biometric.FINGERPRINT)
            // These constants are compile-time strings, so referencing them is safe below API 29.
            if (pm.hasSystemFeature("android.hardware.biometrics.face")) add(Biometric.FACE)
            if (pm.hasSystemFeature("android.hardware.biometrics.iris")) add(Biometric.IRIS)
        }

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val signals = rootSignals()
        // Blocking: spawns getprop. info() is already called from Dispatchers.IO.
        val props = SystemProps.all()
        val encryption = encryption(context)
        val bootState = bootState()
        val selinux = selinuxMode()

        return Info(
            biometrics = biometrics,
            deviceSecure = keyguard?.isDeviceSecure == true,
            encryption = encryption,
            securityPatch = DeviceIdentity.securityPatch(context),
            verifiedBoot = bootState,
            bootloaderLocked = systemProperty("ro.boot.flash.locked")?.let { it == "1" },
            // Deliberately the granted-shell flag, not the rootSignals() heuristic below: a
            // leftover su binary on a device that was since relocked would otherwise be read as
            // proof of spoofing.
            bootloaderReport = BootloaderIntegrity.analyse(props, rootActive = rootActive),
            releaseChannel = BetaDetector.detect(props),
            selinux = selinux,
            rooted = signals.isNotEmpty(),
            rootSignals = signals,
            developerOptions = Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0,
            ) == 1,
            adbEnabled = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1,
            biometricsText = if (biometrics.isEmpty()) {
                context.getString(R.string.common_none)
            } else {
                biometrics.joinToString(", ") { context.getString(biometricRes(it)) }
            },
            encryptionText = context.getString(encryptionRes(encryption)),
            verifiedBootText = bootState.let {
                if (it == BootState.UNKNOWN) {
                    context.getString(R.string.common_unavailable)
                } else {
                    context.getString(bootStateRes(it))
                }
            },
            selinuxText = context.getString(selinuxRes(selinux)),
            rootSignalTexts = signals.map { signalText(context, it) },
            liveSelinux = if (rootActive) RootInfo.selinuxMode() else null,
        )
    }

    private fun biometricRes(biometric: Biometric): Int = when (biometric) {
        Biometric.FINGERPRINT -> R.string.biometric_fingerprint
        Biometric.FACE -> R.string.biometric_face
        Biometric.IRIS -> R.string.biometric_iris
    }

    private fun encryptionRes(encryption: Encryption): Int = when (encryption) {
        Encryption.UNSUPPORTED -> R.string.encryption_unsupported
        Encryption.INACTIVE -> R.string.encryption_inactive
        Encryption.ACTIVE -> R.string.encryption_active
        Encryption.ACTIVE_DEFAULT_KEY -> R.string.encryption_active_default_key
        Encryption.ACTIVE_PER_USER -> R.string.encryption_active_per_user
        Encryption.UNKNOWN -> R.string.common_unknown
    }

    private fun bootStateRes(state: BootState): Int = when (state) {
        BootState.GREEN -> R.string.boot_state_green
        BootState.YELLOW -> R.string.boot_state_yellow
        BootState.ORANGE -> R.string.boot_state_orange
        BootState.RED -> R.string.boot_state_red
        BootState.UNKNOWN -> R.string.common_unavailable
    }

    private fun selinuxRes(mode: Selinux): Int = when (mode) {
        Selinux.ENFORCING -> R.string.selinux_enforcing
        Selinux.PERMISSIVE -> R.string.selinux_permissive
        Selinux.UNKNOWN -> R.string.common_unknown
        Selinux.UNAVAILABLE -> R.string.common_unavailable
    }

    private fun signalText(context: Context, signal: RootSignal): String = when (signal.kind) {
        RootSignalKind.TEST_KEYS -> context.getString(R.string.root_signal_test_keys)
        RootSignalKind.PATH_FOUND -> context.getString(R.string.root_signal_found, signal.detail.orEmpty())
        RootSignalKind.ROOT_MANAGER -> context.getString(R.string.root_signal_manager, signal.detail.orEmpty())
        RootSignalKind.SYSTEM_WRITABLE -> context.getString(R.string.root_signal_system_writable)
    }

    private fun encryption(context: Context): Encryption {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return Encryption.UNKNOWN
        return when (runCatching { dpm.storageEncryptionStatus }.getOrDefault(-1)) {
            DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED -> Encryption.UNSUPPORTED
            DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> Encryption.INACTIVE
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE -> Encryption.ACTIVE
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> Encryption.ACTIVE_DEFAULT_KEY
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> Encryption.ACTIVE_PER_USER
            else -> Encryption.UNKNOWN
        }
    }

    private fun bootState(): BootState =
        when (systemProperty("ro.boot.verifiedbootstate")?.lowercase()) {
            "green" -> BootState.GREEN
            "yellow" -> BootState.YELLOW
            "orange" -> BootState.ORANGE
            "red" -> BootState.RED
            else -> BootState.UNKNOWN
        }

    private fun selinuxMode(): Selinux = runCatching {
        when (File("/sys/fs/selinux/enforce").readText().trim()) {
            "1" -> Selinux.ENFORCING
            "0" -> Selinux.PERMISSIVE
            else -> Selinux.UNKNOWN
        }
    }.getOrDefault(Selinux.UNAVAILABLE)

    /**
     * Best-effort root detection — the direct analogue of the iOS jailbreak heuristic, and just as
     * fallible: it can miss a properly hidden root and, rarely, false-positive on a custom ROM.
     */
    private fun rootSignals(): List<RootSignal> {
        val signals = mutableListOf<RootSignal>()

        if (Build.TAGS?.contains("test-keys") == true) {
            signals.add(RootSignal(RootSignalKind.TEST_KEYS))
        }

        val suspiciousPaths = listOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/su/bin/su",
            "/data/adb/magisk",
            "/sbin/.magisk",
        )
        suspiciousPaths.filter { runCatching { File(it).exists() }.getOrDefault(false) }
            .forEach { signals.add(RootSignal(RootSignalKind.PATH_FOUND, it)) }

        val rootPackages = listOf(
            "com.topjohnwu.magisk",
            "eu.chainfire.supersu",
            "com.noshufou.android.su",
            "com.koushikdutta.superuser",
        )
        rootPackages.filter { pkg ->
            runCatching { File("/data/data/$pkg").exists() }.getOrDefault(false)
        }.forEach { signals.add(RootSignal(RootSignalKind.ROOT_MANAGER, it)) }

        // A writable /system is the Android equivalent of the iOS sandbox-escape write test.
        if (runCatching { File("/system").canWrite() }.getOrDefault(false)) {
            signals.add(RootSignal(RootSignalKind.SYSTEM_WRITABLE))
        }

        return signals
    }

    /** Reads a build property. See [SystemProps] for how the two lookup paths work. */
    fun systemProperty(key: String): String? = SystemProps.getOrNull(key)
}
