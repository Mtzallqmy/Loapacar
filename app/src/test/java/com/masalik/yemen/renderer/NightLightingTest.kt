package com.masalik.yemen.renderer

import com.masalik.yemen.game.RoadSplineNetwork
import org.junit.Assert.*
import org.junit.Test

class NightLightingTest {
    @Test fun duskAndWindowStatesAreStable() {
        assertEquals(0f, StreetLighting.dusk(0f), 0f)
        assertEquals(1f, StreetLighting.dusk(1f), 0f)
        assertTrue(StreetLighting.dusk(.4f) in .1f.. .9f)
        val states=(0..9).flatMap { floor ->
            (0..2).map { room -> StreetLighting.occupied(28141,floor,room) }
        }
        assertTrue(states.any { it } && states.any { !it })
        assertEquals(states, (0..9).flatMap { floor ->
            (0..2).map { room -> StreetLighting.occupied(28141,floor,room) }
        })
    }

    @Test fun visibleLightPositionsCorrespondToInstalledFixtures() {
        val station=(44..(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M.toInt()-44) step 44).first {
            StreetLighting.hasFixture(RoadSplineNetwork.sampleAt(it.toFloat()),it,1)
        }
        val s=RoadSplineNetwork.sampleAt(station.toFloat())
        val lane=StreetLighting.poleLane(s,1)-StreetLighting.ARM_REACH
        val x=s.x+s.rightX*lane
        val z=s.z+s.rightZ*lane
        val lights=StreetLighting()
        lights.sample(station.toFloat(),x,z,1f)
        assertTrue(lights.count in 1..StreetLighting.MAX_LIGHTS)
        assertEquals(x,lights.positions[0],.01f)
        assertEquals(s.y+StreetLighting.LAMP_HEIGHT,lights.positions[1],.01f)
        assertEquals(z,lights.positions[2],.01f)
        lights.sample(station.toFloat(),x,z,0f)
        assertEquals(0,lights.count)
    }
}
