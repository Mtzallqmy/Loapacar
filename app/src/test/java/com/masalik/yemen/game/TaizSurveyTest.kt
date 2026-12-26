package com.masalik.yemen.game

import com.masalik.yemen.renderer.TaizLandscape
import org.junit.Assert.*
import org.junit.Test

class TaizSurveyTest {
    @Test fun mappedClimbAndSceneAreCoherent() {
        val start = RoadSplineNetwork.sampleAt(0f)
        val end = RoadSplineNetwork.sampleAt(2400f)
        assertEquals(1300f, start.y + TaizSector.DATUM, 2f)
        assertEquals(1567f, end.y + TaizSector.DATUM, 2f)
        assertEquals(-1217f, end.x, 2f)
        assertEquals(1542f, end.z, 2f)
        assertEquals(1525f, TaizSector.ground(198f,882f)+TaizSector.DATUM, 2f)
        assertTrue(TaizData.buildings.any { it.id == 545346278L })
        for (mesh in listOf(TaizLandscape.terrain(),TaizLandscape.buildings())) {
            assertTrue(mesh.isNotEmpty() && mesh.size % 24 == 0 && mesh.all { it.isFinite() })
        }
    }
    @Test fun repeatedContactDoesNotChargeDamageEveryFrame() {
        val world = LivingWorldSimulation()
        val car = world.trafficVehicles.first()
        world.trafficVehicles.clear()
        world.trafficVehicles.add(car)
        car.speedMs = 0f
        repeat(2) {
            assertEquals(if(it==0) 15f else 0f,world.checkPlayerTrafficCollision(car.distanceM,car.laneOffsetM,15f),.01f)
        }
    }
}
