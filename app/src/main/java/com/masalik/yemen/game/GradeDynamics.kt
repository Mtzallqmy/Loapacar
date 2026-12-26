package com.masalik.yemen.game

import kotlin.math.cos
import kotlin.math.sqrt

internal object GradeDynamics {
    // A road grade is rise/run (tan theta), not sin theta.
    fun gravityN(massKg: Float, gradePct: Float, yaw: Float): Float {
        val grade = gradePct * .01f
        return -9.81f * massKg * grade / sqrt(1f + grade * grade) * cos(yaw)
    }

    // Limit the service brake impulse so it can hold a slope but cannot launch the
    // car backwards. If gravity exceeds available braking the vehicle still rolls.
    fun brakedSpeed(speed: Float, netN: Float, brakeN: Float, massKg: Float, dt: Float): Float {
        val free = speed + netN * dt / massKg
        val reduction = brakeN.coerceAtLeast(0f) * dt / massKg
        return when {
            free > reduction -> free - reduction
            free < -reduction -> free + reduction
            else -> 0f
        }
    }
}
