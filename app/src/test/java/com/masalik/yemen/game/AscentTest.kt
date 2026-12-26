package com.masalik.yemen.game

import com.masalik.yemen.renderer.AscentLandscape
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class AscentTest {
    @Test fun mappedAscentAndTrialStayInsideTheirOwnSection() {
        val climb = RoadSplineNetwork.getAllSamples().filter { it.distanceM >= Ascent.START }
        assertEquals(2101, climb.size)
        assertEquals(1300f, climb.first().y + TaizSector.DATUM, 2f)
        assertEquals(2510f, climb.last().y + TaizSector.DATUM, 2f)
        climb.zipWithNext().forEach { (a,b) ->
            assertTrue(hypot(b.x-a.x,b.z-a.z) in 3f..5.1f)
            assertTrue(abs(b.gradePct) < 15f)
            assertTrue(Ascent.ground(b.x,b.z).isFinite())
        }
        val stage = MountainCup.tracks.single { it.id == "cup_sabir_long" }
        assertEquals(10450f, stage.finishDistanceM - stage.startDistanceM, 0f)
        assertEquals(Ascent.END,Ascent.upper(stage.startDistanceM),0f)
        assertEquals(Ascent.CITY_END,Ascent.upper(20000f),0f)
        assertEquals(Ascent.START,Ascent.lower(stage.finishDistanceM),0f)
        assertEquals(4,MountainCup.gates(stage).size)
    }
    @Test fun landscapeUsesCompleteTriangles() {
        for (mesh in listOf(AscentLandscape.terrain(), AscentLandscape.houses())) {
            assertTrue(mesh.isNotEmpty() && mesh.size % 24 == 0 && mesh.all { it.isFinite() })
        }
    }
    @Test fun separateNavigationAndMovingTraffic() {
        val city=MapPoint(100f,0f)
        val summit=MapPoint(Ascent.END-32f,0f)
        assertTrue(StreetNavigation.route(city,summit).isEmpty())
        assertFalse(StreetNavigation.route(MapPoint(Ascent.START+50f,0f),summit).isEmpty())
        val world=LivingWorldSimulation()
        assertTrue(world.pedestrians.any { it.distanceM>Ascent.START })
        for (d in listOf(Ascent.START+26f,Ascent.START+5100f,Ascent.END-35f)) {
            repeat(600) { world.update(.05f,d,2.1f,0f,0f) }
            assertTrue(world.trafficVehicles.all { it.distanceM in Ascent.START..Ascent.END })
            assertTrue(world.trafficVehicles.count { it.distanceM>=Ascent.END-15f }<=1)
        }
    }
    @Test fun placementUsesCutHillsideAndProtectsTheRoad() {
        val a=RoadSplineNetwork.sampleAt(Ascent.START+2580f)
        assertFalse(AscentLandscape.clearOfRoad(a.x,a.z))
        assertTrue(AscentLandscape.heightAt(a.x,a.z)<a.y)
        val mesh=AscentLandscape.terrain()
        for(i in mesh.indices step 24*43) {
            if(i+23>=mesh.size) break
            fun average(offset:Int)=(mesh[i+offset]+mesh[i+8+offset]+mesh[i+16+offset])/3f
            assertEquals(average(1),AscentLandscape.heightAt(average(0),average(2)),.006f)
        }
    }
}
