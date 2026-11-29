package com.masalik.yemen.game

import kotlin.math.sqrt
import kotlin.math.abs

/** A comfortable time-headway controller, including braking distance relative to the leader. */
object TrafficFlow {
    /** Clamp travel at the leader's physical clearance, including at a standstill. */
    fun clearAdvance(requested:Float,gap:Float,clearance:Float):Float =
        if(gap>=0f) minOf(requested,(gap-clearance).coerceAtLeast(0f)) else requested

    /** Select a vacant, off-camera station. Never clamp several vehicles onto an endpoint. */
    fun spawnStation(center: Float, preferredSign: Int, occupied: List<Float>, minDistance: Float = 235f): Float? {
        for (sign in listOf(preferredSign, -preferredSign)) {
            var separation = minDistance
            while (separation <= 440f) {
                val d = center + sign * separation
                if (d in 22f..(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M-25f) &&
                    occupied.none { abs(it-d)<15f }) return d
                separation += 16f
            }
        }
        return null
    }

    fun safeSpeed(gap: Float, leaderSpeed: Float, followerSpeed: Float, wet: Boolean): Float {
        val room=(gap-5.5f).coerceAtLeast(0f)
        val braking=if(wet) 2.0f else 3.0f
        val headway=if(wet) 2.1f else 1.55f
        val reaction=braking*headway
        val permitted=(sqrt(reaction*reaction + 2f*braking*room + leaderSpeed*leaderSpeed)-reaction).coerceAtLeast(0f)
        return minOf(permitted, followerSpeed.coerceAtLeast(0f)+3.5f)
    }
}
