package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class TaizBoulevardTest {
    private val s get() = RoadSplineNetwork.sampleAt(TaizBoulevard.centerM)

    @Test fun sliceSitsOnTheTaizUrbanStreet() {
        assertTrue(s.isUrbanStreet)
        for (z in TaizBoulevard.zebras) assertTrue(RoadSplineNetwork.sampleAt(z.d).isUrbanStreet)
        assertTrue(TaizBoulevard.park.let { RoadSplineNetwork.sampleAt(it.centerM).isUrbanStreet })
    }

    @Test fun zebrasAvoidJunctionsAndSignals() {
        for (z in TaizBoulevard.zebras) {
            assertFalse("zebra ${z.d} on junction", CityStreetNetwork.isJunction(z.d, 10f))
            assertTrue(RoadSplineNetwork.TRAFFIC_INTERSECTIONS.none { abs(it.distanceM - z.d) < 12f })
        }
        assertEquals(3, TaizBoulevard.zebras.map { it.d }.distinct().size)
    }

    @Test fun parkFitsBetweenSidewalkAndSideStreet() {
        val w = s.widthM
        val park = TaizBoulevard.park
        assertTrue(TaizBoulevard.parkFrontLane(w) + park.depthM + 1f < CityStreetNetwork.SIDE_STREET_OFFSET_M - CityStreetNetwork.SIDE_HALF_WIDTH_M)
        // lot stays clear of junction mouths
        assertFalse(CityStreetNetwork.isJunction(park.centerM - park.halfLenM, 4f))
        assertFalse(CityStreetNetwork.isJunction(park.centerM + park.halfLenM, 4f))
    }

    @Test fun parkReplacesBuildingsOnlyOnItsSide() {
        for (dInt in 22..2000 step 22) {
            if (TaizBoulevard.parkClearsBuilding(dInt.toFloat(), 1)) assertNull(TerrainDriving.cityBuilding(dInt, 1))
        }
        assertFalse(TaizBoulevard.parkClearsBuilding(TaizBoulevard.park.centerM, -1))
    }

    @Test fun parkWallIsSolidExceptAtTheGate() {
        val w = s.widthM
        val front = TaizBoulevard.parkFrontLane(w)
        val park = TaizBoulevard.park
        val wallLane = front + TaizBoulevard.WALL_THICK * .5f
        val gateD = TaizBoulevard.zebras[1].d
        assertTrue(TerrainDriving.blockedStructure(park.centerM + 8f, wallLane, .3f))
        assertFalse(TerrainDriving.blockedStructure(gateD, wallLane, .3f))
        // through the gate to the fountain is blocked, to the side of the path is open
        assertTrue(TerrainDriving.blockedStructure(gateD, front + TaizBoulevard.FOUNTAIN_LANE_FROM_WALL, .3f))
        assertFalse(TerrainDriving.blockedStructure(gateD, front + 3f, .3f))
        assertTrue(TerrainDriving.blockedStructure(park.centerM + 11f, front + 5f, .3f)) // tree trunk
    }

    @Test fun kerbPropsStayOnTheSidewalkAndOutOfJunctions() {
        assertTrue(TaizBoulevard.props.isNotEmpty())
        assertTrue(TaizBoulevard.props.count { it.kind == TaizBoulevard.PropKind.BOLLARD } >= 12)
        for (p in TaizBoulevard.props) {
            assertFalse(CityStreetNetwork.isJunction(p.d, 8f))
            val sm = RoadSplineNetwork.sampleAt(p.d)
            val lane = abs(TaizBoulevard.propLane(sm.widthM, p.kind, p.side))
            assertTrue(lane > sm.widthM * .5f && lane < sm.widthM * .5f + 1.4f)
            // pedestrians walk from +1.55m; props must not sit in that strip
            assertTrue(lane < sm.widthM * .5f + 1.4f)
        }
    }

    @Test fun zebraWalkersCrossAndCarsYield() {
        val sim = LivingWorldSimulation().apply { trafficVehicles = emptyList() }
        val zebra = TaizBoulevard.zebras[0]
        val walkers = sim.pedestrians.filter { it.intersectionId?.startsWith("zebra_taiz_0") == true }
        assertEquals(2, walkers.size)
        val half = RoadSplineNetwork.sampleAt(zebra.d).widthM * .5f
        var crossed = false
        repeat(600) {
            sim.update(.1f, zebra.d - 70f, 2.65f, 0f, 0f, WeatherPreset.CLEAR, 10f)
            if (walkers.any { abs(it.lateralOffsetM) < half - 1f }) crossed = true
        }
        assertTrue("a zebra walker should step onto the carriageway when no car is near", crossed)
        // a player close and moving suppresses a new crossing start
        val sim2 = LivingWorldSimulation().apply { trafficVehicles = emptyList() }
        val w2 = sim2.pedestrians.filter { it.intersectionId == "zebra_taiz_0" }
        repeat(300) {
            sim2.update(.1f, zebra.d - 5f, 2.65f, 12f, 0f, WeatherPreset.CLEAR, 10f)
            assertTrue(w2.all { abs(it.lateralOffsetM) >= half + 1.3f })
        }
    }
}
