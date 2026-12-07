package com.bahar.navigation.location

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
    val needsCalibration: Boolean,
    val sensorAccuracy: Int,
    val hasCompassHardware: Boolean
)

class MarineCompassEngine(context: Context) {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    fun observeCompass(): Flow<CompassReading> = callbackFlow {
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotationSensor == null && (accelerometer == null || magnetometer == null)) {
            trySend(
                CompassReading(
                    azimuthDeg = 0f,
                    needsCalibration = true,
                    sensorAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE,
                    hasCompassHardware = false
                )
            )
            awaitClose { }
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMagnetic = false

        var smoothedSin = 0.0
        var smoothedCos = 1.0
        var initialized = false
        var currentAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH

        fun emitSmoothed(rawAzimuthDeg: Double) {
            val rad = Math.toRadians((rawAzimuthDeg % 360.0 + 360.0) % 360.0)
            val s = sin(rad)
            val c = cos(rad)
            if (!initialized) {
                smoothedSin = s
                smoothedCos = c
                initialized = true
            } else {
                // Circular Low-Pass Filter suppresses wave oscillation jitter smoothly across 0/360 wrap
                smoothedSin += ALPHA_WAVE_DAMPING * (s - smoothedSin)
                smoothedCos += ALPHA_WAVE_DAMPING * (c - smoothedCos)
            }
            val smoothedDeg = ((Math.toDegrees(atan2(smoothedSin, smoothedCos)) + 360.0) % 360.0).toFloat()
            trySend(
                CompassReading(
                    azimuthDeg = smoothedDeg,
                    needsCalibration = currentAccuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW,
                    sensorAccuracy = currentAccuracy,
                    hasCompassHardware = true
                )
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientationAngles)
                        val rawDeg = Math.toDegrees(orientationAngles[0].toDouble())
                        emitSmoothed(rawDeg)
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        for (i in 0..2) {
                            gravity[i] = gravity[i] + 0.18f * (event.values[i] - gravity[i])
                        }
                        hasGravity = true
                        if (hasMagnetic && SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
                            SensorManager.getOrientation(rotationMatrix, orientationAngles)
                            emitSmoothed(Math.toDegrees(orientationAngles[0].toDouble()))
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        for (i in 0..2) {
                            geomagnetic[i] = geomagnetic[i] + 0.18f * (event.values[i] - geomagnetic[i])
                        }
                        hasMagnetic = true
                        if (hasGravity && SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
                            SensorManager.getOrientation(rotationMatrix, orientationAngles)
                            emitSmoothed(Math.toDegrees(orientationAngles[0].toDouble()))
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
                    currentAccuracy = accuracy
                }
            }
        }

        if (rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelerometer?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            magnetometer?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }

        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }

    companion object {
        private const val ALPHA_WAVE_DAMPING = 0.14
        const val GPS_BLEND_MIN_SPEED_KMH = 3.0

        /**
         * Blends GPS track bearing when boat speed exceeds 3 km/h to resist magnetic hull interference.
         */
        fun resolveBoatHeadingDeg(
            compassAzimuthDeg: Float,
            gpsBearingDeg: Float?,
            speedKnots: Double,
            hasCompassHardware: Boolean
        ): Float {
            val speedKmh = speedKnots * 1.852
            val validGpsBearing = gpsBearingDeg != null && gpsBearingDeg > 0f
            if (speedKmh > GPS_BLEND_MIN_SPEED_KMH && validGpsBearing) {
                if (!hasCompassHardware) return gpsBearingDeg!!
                // Blend 75% GPS course over ground + 25% damped magnetic compass
                val cRad = Math.toRadians(compassAzimuthDeg.toDouble())
                val gRad = Math.toRadians(gpsBearingDeg!!.toDouble())
                val s = 0.25 * sin(cRad) + 0.75 * sin(gRad)
                val c = 0.25 * cos(cRad) + 0.75 * cos(gRad)
                return ((Math.toDegrees(atan2(s, c)) + 360.0) % 360.0).toFloat()
            }
            return if (hasCompassHardware) compassAzimuthDeg else (gpsBearingDeg ?: 0f)
        }
    }
}
