package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale

/** Sensor inventory backing the live readings on the Sensors screen. */
object SensorInfo {

    data class Entry(
        val name: String,
        val vendor: String,
        val type: Int,
        val typeName: String,
        val maxRange: Float,
        val resolution: Float,
        val powerMilliAmps: Float,
    ) {
        val detailText: String
            get() = String.format(Locale.getDefault(), "%.2f mA", powerMilliAmps)
    }

    fun all(context: Context): List<Entry> {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return manager.getSensorList(Sensor.TYPE_ALL)
            .map { sensor ->
                Entry(
                    name = sensor.name,
                    vendor = sensor.vendor,
                    type = sensor.type,
                    typeName = typeName(context, sensor.type),
                    maxRange = sensor.maximumRange,
                    resolution = sensor.resolution,
                    powerMilliAmps = sensor.power,
                )
            }
            .sortedBy { it.typeName }
    }

    fun has(context: Context, type: Int): Boolean {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return manager.getDefaultSensor(type) != null
    }

    fun typeName(context: Context, type: Int): String {
        val res = when (type) {
            Sensor.TYPE_ACCELEROMETER -> R.string.sensor_accelerometer
            Sensor.TYPE_MAGNETIC_FIELD -> R.string.sensor_magnetometer
            Sensor.TYPE_GYROSCOPE -> R.string.sensor_gyroscope
            Sensor.TYPE_LIGHT -> R.string.sensor_light
            Sensor.TYPE_PRESSURE -> R.string.sensor_pressure
            Sensor.TYPE_PROXIMITY -> R.string.sensor_proximity
            Sensor.TYPE_GRAVITY -> R.string.sensor_gravity
            Sensor.TYPE_LINEAR_ACCELERATION -> R.string.sensor_linear_acceleration
            Sensor.TYPE_ROTATION_VECTOR -> R.string.sensor_rotation_vector
            Sensor.TYPE_RELATIVE_HUMIDITY -> R.string.sensor_humidity
            Sensor.TYPE_AMBIENT_TEMPERATURE -> R.string.sensor_ambient_temperature
            Sensor.TYPE_GAME_ROTATION_VECTOR -> R.string.sensor_game_rotation_vector
            Sensor.TYPE_STEP_COUNTER -> R.string.sensor_step_counter
            Sensor.TYPE_STEP_DETECTOR -> R.string.sensor_step_detector
            Sensor.TYPE_SIGNIFICANT_MOTION -> R.string.sensor_significant_motion
            Sensor.TYPE_HEART_RATE -> R.string.sensor_heart_rate
            Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> R.string.sensor_geomagnetic_rotation
            Sensor.TYPE_POSE_6DOF -> R.string.sensor_pose_6dof
            Sensor.TYPE_STATIONARY_DETECT -> R.string.sensor_stationary_detect
            Sensor.TYPE_MOTION_DETECT -> R.string.sensor_motion_detect
            Sensor.TYPE_HINGE_ANGLE -> R.string.sensor_hinge_angle
            else -> return context.getString(R.string.sensor_type_generic, type)
        }
        return context.getString(res)
    }
}
