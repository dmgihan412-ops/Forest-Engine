package com.example.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class CompassReading(
    val azimuthDeg: Float,
    val accuracy: Int,
    val hasHardwareSensor: Boolean
)

/**
 * 100% offline hardware magnetometer / rotation-vector sensor tracker.
 * Uses circular low-pass smoothing so wrap-around across 0°/360° never jumps.
 */
class CompassSensorTracker(private val context: Context) {

    fun observeCompassHeading(): Flow<CompassReading> = callbackFlow {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotationSensor == null && (accelSensor == null || magSensor == null)) {
            trySend(CompassReading(azimuthDeg = 0f, accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE, hasHardwareSensor = false))
            awaitClose { }
            return@callbackFlow
        }

        val rotMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMag = false
        var currentAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH

        var smoothedSin = 0.0
        var smoothedCos = 1.0
        var initialized = false
        val alpha = 0.18

        fun emitAzimuth(rawDeg: Double) {
            val rad = Math.toRadians(rawDeg)
            val s = sin(rad)
            val c = cos(rad)
            if (!initialized) {
                smoothedSin = s
                smoothedCos = c
                initialized = true
            } else {
                smoothedSin = alpha * s + (1.0 - alpha) * smoothedSin
                smoothedCos = alpha * c + (1.0 - alpha) * smoothedCos
            }
            val filteredDeg = ((Math.toDegrees(atan2(smoothedSin, smoothedCos)) + 360.0) % 360.0).toFloat()
            trySend(CompassReading(azimuthDeg = filteredDeg, accuracy = currentAccuracy, hasHardwareSensor = true))
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orientationAngles)
                        val deg = (Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0
                        emitAzimuth(deg)
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasMag && SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)) {
                            SensorManager.getOrientation(rotMatrix, orientationAngles)
                            val deg = (Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0
                            emitAzimuth(deg)
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasMag = true
                        if (hasGravity && SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)) {
                            SensorManager.getOrientation(rotMatrix, orientationAngles)
                            val deg = (Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0
                            emitAzimuth(deg)
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                currentAccuracy = accuracy
            }
        }

        if (rotationSensor != null) {
            sm.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sm.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
        }

        awaitClose {
            sm.unregisterListener(listener)
        }
    }
}
