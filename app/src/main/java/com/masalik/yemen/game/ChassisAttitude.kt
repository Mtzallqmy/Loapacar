package com.masalik.yemen.game

import kotlin.math.max
import kotlin.math.min

/**
 * One body-rotation axis (pitch or roll) as a damped spring, so the body dips, overshoots slightly and
 * settles after braking, launching and cornering, instead of gliding straight to the target.
 * Sub-stepped, so a long frame cannot make it unstable.
 */
class ChassisAttitude(private val naturalRadPerS: Float = 9.5f, private val damping: Float = .58f) {
    var angle = 0f
        private set
    private var rate = 0f

    fun reset(value: Float = 0f) { angle = value; rate = 0f }

    fun step(dt: Float, target: Float, limit: Float): Float {
        if (!dt.isFinite() || !target.isFinite()) return angle
        var left = min(max(dt, 0f), .12f)
        while (left > 1e-6f) {
            val h = min(left, 1f / 120f)
            val accel = naturalRadPerS * naturalRadPerS * (target - angle) - 2f * damping * naturalRadPerS * rate
            rate += accel * h
            angle += rate * h
            left -= h
        }
        // Soft stop at the travel limit: kill the rate that would push further past it.
        if (angle > limit) { angle = limit; if (rate > 0f) rate = 0f }
        if (angle < -limit) { angle = -limit; if (rate < 0f) rate = 0f }
        return angle
    }
}
