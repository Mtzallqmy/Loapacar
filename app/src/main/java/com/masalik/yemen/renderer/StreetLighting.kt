package com.masalik.yemen.renderer

import com.masalik.yemen.game.RoadSplineNetwork
import com.masalik.yemen.game.CityStreetNetwork
import com.masalik.yemen.game.RoadSample

/** The sources match the lamps placed by the streetscape renderer at 44 m intervals. */
internal class StreetLighting {
    val positions = FloatArray(MAX_LIGHTS * 4)
    private val distances = FloatArray(MAX_LIGHTS)
    var count = 0
        private set

    fun sample(centerM: Float, cameraX: Float, cameraZ: Float, nightFactor: Float) {
        count = 0
        if (nightFactor < .1f) return
        distances.fill(Float.POSITIVE_INFINITY)
        val first = ((centerM - 130f) / 44f).toInt().coerceAtLeast(1)
        val last = ((centerM + 130f) / 44f).toInt()
        for (i in first..last) {
            val d = i * 44f
            if (d >= RoadSplineNetwork.TOTAL_ROAD_LENGTH_M) break
            val sample = RoadSplineNetwork.sampleAt(d)
            for (side in intArrayOf(-1, 1)) {
                if (!hasFixture(sample, i * 44, side)) continue
                val lateral = poleLane(sample, side) - side * ARM_REACH
                val x = sample.x + sample.rightX * lateral
                val z = sample.z + sample.rightZ * lateral
                val gap = (x-cameraX)*(x-cameraX) + (z-cameraZ)*(z-cameraZ)
                if (gap >= distances.last()) continue
                var index = distances.lastIndex
                while (index > 0 && gap < distances[index-1]) {
                    distances[index] = distances[index-1]
                    positions.copyInto(positions, index*4, (index-1)*4, index*4)
                    index--
                }
                distances[index] = gap
                positions[index*4] = x
                positions[index*4+1] = sample.y + LAMP_HEIGHT
                positions[index*4+2] = z
                positions[index*4+3] = if (sample.isModernBoulevard) 1f else 0f
                count = (count+1).coerceAtMost(MAX_LIGHTS)
            }
        }
    }

    companion object {
        const val MAX_LIGHTS = 6
        const val ARM_REACH = 1.65f
        const val LAMP_HEIGHT = 6.95f
        fun poleLane(sample: RoadSample, side: Int) = side * (sample.widthM * .5f + .85f)
        fun hasFixture(sample: RoadSample, station: Int, side: Int): Boolean =
            sample.isUrbanStreet && !sample.hasTunnel && station % 44 == 0 &&
                !CityStreetNetwork.isJunction(station.toFloat(), 8f) &&
                (sample.isModernBoulevard || side == if (station / 44 % 2 == 0) 1 else -1)

        fun dusk(night: Float): Float {
            val t = ((night - .12f) / .54f).coerceIn(0f,1f)
            return t*t*(3f-2f*t)
        }

        // Keep room occupancy stable while driving. Some rooms remain dark.
        fun occupied(hash: Int, floor: Int, room: Int): Boolean {
            val mixed = (hash.toLong()*73856093L + floor*19349663L + room*83492791L)
            return ((mixed xor (mixed ushr 19)) and 15L) < 9L
        }
        fun windowColor(hash: Int, floor: Int, room: Int): Int =
            ((hash.toLong()+floor*31L+room*17L) % 3L).toInt()
    }
}
