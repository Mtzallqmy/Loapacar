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
}
