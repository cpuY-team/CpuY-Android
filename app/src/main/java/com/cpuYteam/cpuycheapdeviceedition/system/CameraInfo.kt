package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Camera enumeration — the counterpart to the iOS `AVCaptureDevice.DiscoverySession` list.
 *
 * Reading characteristics needs no permission, so this works without ever prompting the user.
 */
object CameraInfo {

    enum class Facing { BACK, FRONT, EXTERNAL, UNSPECIFIED }

    data class Lens(
        val id: String,
        val label: String,
        val facing: Facing,
        val megapixels: Double,
        val focalLengthMm: Float?,
        val apertureF: Float?,
        val hasFlash: Boolean,
        val hardwareLevel: String,
        val facingText: String,
        val megapixelText: String,
        val detailText: String,
    )

    fun lenses(context: Context): List<Lens> = runCatching {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        manager.cameraIdList.mapNotNull { id ->
            runCatching { describe(context, manager, id) }.getOrNull()
        }.sortedWith(compareBy({ it.facing != Facing.BACK }, { -it.megapixels }))
    }.getOrDefault(emptyList())

    private fun describe(context: Context, manager: CameraManager, id: String): Lens {
        val chars = manager.getCameraCharacteristics(id)

        val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_BACK -> Facing.BACK
            CameraCharacteristics.LENS_FACING_FRONT -> Facing.FRONT
            CameraCharacteristics.LENS_FACING_EXTERNAL -> Facing.EXTERNAL
            else -> Facing.UNSPECIFIED
        }

        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val megapixels = pixelArray?.let { (it.width.toLong() * it.height) / 1_000_000.0 } ?: 0.0

        val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)

        val hardwareLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "Legacy"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "Limited"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "Full"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "Level 3"
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) ==
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL
            ) "External" else "Unknown"
        }

        val focal = focalLengths?.minOrNull()
        val aperture = apertures?.minOrNull()
        val facingText = context.getString(facingRes(facing))
        val megapixelText = if (megapixels > 0) {
            context.getString(R.string.camera_mp, decimal(megapixels, 1))
        } else {
            context.getString(R.string.common_unknown)
        }

        return Lens(
            id = id,
            label = lensLabel(context, facing, focal, megapixels),
            facing = facing,
            megapixels = megapixels,
            focalLengthMm = focal,
            apertureF = aperture,
            hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            hardwareLevel = hardwareLevel,
            facingText = facingText,
            megapixelText = megapixelText,
            detailText = buildList {
                if (megapixels > 0) add(megapixelText)
                aperture?.let { add(String.format(Locale.getDefault(), "ƒ/%.1f", it)) }
                focal?.let { add(String.format(Locale.getDefault(), "%.1f mm", it)) }
            }.joinToString(" · ").ifBlank { facingText },
        )
    }

    private fun facingRes(facing: Facing): Int = when (facing) {
        Facing.BACK -> R.string.facing_back
        Facing.FRONT -> R.string.facing_front
        Facing.EXTERNAL -> R.string.facing_external
        Facing.UNSPECIFIED -> R.string.facing_unspecified
    }

    /**
     * Android reports focal length in mm on the actual sensor, not the 35mm-equivalent iOS-style
     * "Ultra Wide / Wide / Telephoto" naming, so the label is inferred from focal length and
     * kept deliberately vague when there's nothing to go on.
     */
    private fun lensLabel(context: Context, facing: Facing, focalMm: Float?, megapixels: Double): String {
        val kind = context.getString(
            when {
                facing == Facing.FRONT -> R.string.camera_front
                focalMm == null -> R.string.camera_generic
                focalMm < 3.0f -> R.string.camera_ultra_wide
                focalMm > 6.0f -> R.string.camera_telephoto
                else -> R.string.camera_wide
            },
        )
        return if (megapixels > 0) {
            context.getString(R.string.camera_label_mp, kind, megapixels.roundToInt())
        } else {
            kind
        }
    }
}
