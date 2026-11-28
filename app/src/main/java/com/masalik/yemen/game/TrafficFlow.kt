package com.masalik.yemen.game

import kotlin.math.sqrt

/** A comfortable time-headway controller, including braking distance relative to the leader. */
object TrafficFlow {
    fun safeSpeed(gap: Float, leaderSpeed: Float, followerSpeed: Float, wet: Boolean): Float {
        val room=(gap-5.5f).coerceAtLeast(0f)
        val braking=if(wet) 2.0f else 3.0f
        val headway=if(wet) 2.1f else 1.55f
        val reaction=braking*headway
        val permitted=(sqrt(reaction*reaction + 2f*braking*room + leaderSpeed*leaderSpeed)-reaction).coerceAtLeast(0f)
        return minOf(permitted, followerSpeed.coerceAtLeast(0f)+3.5f)
    }
}
