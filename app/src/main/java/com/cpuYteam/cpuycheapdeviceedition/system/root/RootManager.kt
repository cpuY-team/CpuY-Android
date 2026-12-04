package com.cpuYteam.cpuycheapdeviceedition.system.root

import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import com.cpuYteam.cpuycheapdeviceedition.R
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Which root solution is installed. */
enum class RootProvider(@param:StringRes val label: Int) {
    MAGISK(R.string.root_provider_magisk),
    KERNELSU(R.string.root_provider_kernelsu),
    APATCH(R.string.root_provider_apatch),
    OTHER(R.string.root_provider_other),
    NONE(R.string.root_provider_none),
}

sealed interface RootStatus {
    /** The toggle is off, or nothing has been checked yet. `su` has not been touched. */
    data object Disabled : RootStatus

    /** A check is in flight — the manager may be showing its grant prompt. */
    data object Checking : RootStatus

    /** No su binary and no manager app found. */
    data object NotRooted : RootStatus

    /** Root exists but cpuY was refused. */
    data class Denied(val provider: RootProvider) : RootStatus

    /** Root granted and usable. */
    data class Granted(val provider: RootProvider, val version: String?) : RootStatus

    val isGranted: Boolean get() = this is Granted
}

/**
 * Detects and holds root access.
 *
 * Three rules govern everything here, and they are the reason this is safe to ship in an app
 * whose whole pitch is that it cannot exfiltrate anything:
 *
 * 1. **Nothing runs until the user asks.** `su` is never invoked at launch — only once the root
 *    toggle is switched on. Probing uninvited pops a grant dialog the user didn't ask for and
 *    teaches them to dismiss prompts.
 * 2. **Every command is read-only.** cpuY runs `cat`, `ls` and `getenforce`. It never writes,
 *    remounts, or modifies anything, and it never reads anything belonging to another app.
 * 3. **Nothing blocks the UI.** Shell work runs on IO behind a 15-second timeout, so a wedged su
 *    daemon degrades to "no data" rather than freezing the app.
 */
object RootManager {

    private val _status = MutableStateFlow<RootStatus>(RootStatus.Disabled)
    val status: StateFlow<RootStatus> = _status.asStateFlow()

    /**
     * Manager packages, used as evidence when the su binary itself isn't readable.
     *
     * Each is named explicitly in a `<queries>` block in the manifest. `QUERY_ALL_PACKAGES` would
     * be far easier and is a restricted permission Play would reject for an app like this.
     */
    private val MANAGER_PACKAGES = mapOf(
        "com.topjohnwu.magisk" to RootProvider.MAGISK,
        "io.github.huskydg.magisk" to RootProvider.MAGISK,
        "me.weishu.kernelsu" to RootProvider.KERNELSU,
        "com.rifsxd.ksunext" to RootProvider.KERNELSU,
        "me.bmax.apatch" to RootProvider.APATCH,
    )

    private val SU_PATHS = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su",
        "/su/bin/su", "/debug_ramdisk/su", "/vendor/bin/su",
    )

    @Volatile
    private var configured = false

    private fun configureOnce() {
        if (configured) return
        synchronized(this) {
            if (configured) return
            Shell.enableVerboseLogging = false
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    // Seconds. A prompt the user ignores must not hang the app forever.
                    .setTimeout(15),
            )
            configured = true
        }
    }

    /**
     * Drops back to the untouched state when the user switches the toggle off.
     *
     * Closing the cached shell matters: libsu keeps a root process alive once opened, and leaving
     * it running after the user has said "off" would make the toggle a lie.
     */
    fun disable() {
        _status.value = RootStatus.Disabled
        runCatching { Shell.getCachedShell()?.close() }
    }

    /**
     * Requests root and identifies the provider. Safe to call repeatedly.
     *
     * The first call is what triggers the Magisk/KernelSU grant prompt — nothing before it does.
     */
    suspend fun requestRoot(context: Context): RootStatus = withContext(Dispatchers.IO) {
        _status.value = RootStatus.Checking
        configureOnce()

        val granted = runCatching { Shell.getShell().isRoot }.getOrDefault(false)

        val status = if (granted) {
            val provider = identifyProvider(context)
            RootStatus.Granted(provider, readProviderVersion(provider))
        } else {
            val installed = detectInstalledProvider(context)
            if (installed == RootProvider.NONE) RootStatus.NotRooted else RootStatus.Denied(installed)
        }

        // A refusal, or a device with no su at all, must not leave the preference switched on:
        // MainActivity re-requests at launch whenever it is, which would pop the root manager's
        // prompt on every single start after one accidental tap.
        if (!status.isGranted) RootPrefs.setEnabled(context, false)

        _status.value = status
        status
    }

    /**
     * Identifies the provider from `su -v`, the one signal that actually distinguishes them:
     * Magisk answers `…:MAGISKSU`, KernelSU `…:KernelSU`, APatch names itself. Filesystem and
     * package checks are only fallbacks.
     */
    private fun identifyProvider(context: Context): RootProvider {
        val version = exec("su -v").firstOrNull().orEmpty() +
            " " + exec("su -V").firstOrNull().orEmpty()

        return when {
            version.contains("magisk", ignoreCase = true) -> RootProvider.MAGISK
            version.contains("kernelsu", ignoreCase = true) -> RootProvider.KERNELSU
            version.contains("apatch", ignoreCase = true) -> RootProvider.APATCH
            else -> detectInstalledProvider(context).takeIf { it != RootProvider.NONE }
                ?: RootProvider.OTHER
        }
    }

    /** Best guess at what is installed, without invoking su. */
    private fun detectInstalledProvider(context: Context): RootProvider {
        // Daemon working directories are the strongest non-su signal.
        if (File("/data/adb/magisk").exists()) return RootProvider.MAGISK
        if (File("/data/adb/ksud").exists() || File("/data/adb/ksu").exists()) return RootProvider.KERNELSU
        if (File("/data/adb/apd").exists() || File("/data/adb/ap").exists()) return RootProvider.APATCH

        val pm = context.packageManager
        MANAGER_PACKAGES.forEach { (pkg, provider) ->
            @Suppress("DEPRECATION")
            val installed = runCatching { pm.getPackageInfo(pkg, 0) }
                .map { true }
                .getOrElse { it !is PackageManager.NameNotFoundException }
            if (installed) return provider
        }

        if (SU_PATHS.any { File(it).exists() }) return RootProvider.OTHER
        return RootProvider.NONE
    }

    private fun readProviderVersion(provider: RootProvider): String? = when (provider) {
        RootProvider.MAGISK -> exec("magisk -c").firstOrNull() ?: exec("su -v").firstOrNull()
        RootProvider.KERNELSU -> exec("ksud -V").firstOrNull() ?: exec("su -v").firstOrNull()
        RootProvider.APATCH -> exec("apd -V").firstOrNull() ?: exec("su -v").firstOrNull()
        else -> exec("su -v").firstOrNull()
    }?.takeIf { it.isNotBlank() }

    /**
     * Runs a read-only command as root and returns its stdout lines.
     *
     * Returns an empty list rather than throwing: on a system-info screen a missing value is a
     * blank row, not an error dialog.
     */
    fun exec(vararg commands: String): List<String> {
        if (!_status.value.isGranted && _status.value !is RootStatus.Checking) return emptyList()
        return runCatching { Shell.cmd(*commands).exec().out.filter { it.isNotBlank() } }
            .getOrDefault(emptyList())
    }

    /** Reads a single file as root, or null. */
    fun readFile(path: String): String? =
        exec("cat '$path' 2>/dev/null").joinToString("\n").takeIf { it.isNotBlank() }

    /** Reads a single-line sysfs node as root, trimmed. */
    fun readNode(path: String): String? = readFile(path)?.trim()?.takeIf { it.isNotBlank() }
}
