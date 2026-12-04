package com.cpuYteam.cpuycheapdeviceedition.system

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager

/**
 * The storage figures `StatFs` alone can't give.
 *
 * `StatFs` on /data reports the usable partition, which is always well short of the "128 GB"
 * printed on the box — the gap is the system image, recovery, and the difference between the
 * manufacturer's decimal GB and the binary GB the OS counts in. `StorageStatsManager.getTotalBytes`
 * reports the figure people recognise, so cpuY shows both and lets the difference explain itself.
 */
object StorageExtras {

    data class Volume(
        val label: String,
        val path: String,
        val totalBytes: Long,
        val freeBytes: Long,
        val isRemovable: Boolean,
    )

    data class Extras(
        /** Capacity as advertised, or null below API 26. */
        val marketedTotalBytes: Long?,
        val volumes: List<Volume>,
    )

    fun read(context: Context): Extras {
        val marketed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.getSystemService(StorageStatsManager::class.java)
                    ?.getTotalBytes(StorageManager.UUID_DEFAULT)
            }.getOrNull()
        } else {
            null
        }

        val volumes = runCatching {
            val manager = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
            manager.storageVolumes.mapNotNull { volume ->
                // StorageVolume.directory is R+; below that there is no supported way to get a
                // path for a volume, so those devices simply show the partitions section only.
                val directory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    volume.directory
                } else {
                    null
                } ?: return@mapNotNull null
                val stat = StatFs(directory.path)
                Volume(
                    label = volume.getDescription(context) ?: directory.name,
                    path = directory.path,
                    totalBytes = stat.totalBytes,
                    freeBytes = stat.freeBytes,
                    isRemovable = volume.isRemovable,
                )
            }
        }.getOrDefault(emptyList())

        return Extras(marketed, volumes)
    }
}
