package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ceil

class RegionalRoadsTest {
    @Test fun scenicRoadsConnectAtBothEndsAndShareTheDrivableTerrain() {
        assertEquals(17,RegionalRoads.all.size)
        assertTrue(RegionalRoads.all.sumOf { it.lengthM.toDouble() } > 9200.0)
        for (branch in RegionalRoads.all) {
            assertEquals(0f,branch.center(branch.start),0f)
            assertEquals(0f,branch.center(branch.end),0f)
            assertEquals(MapPoint(branch.start,0f),branch.points.first())
            assertEquals(MapPoint(branch.end,0f),branch.points.last())
            val station=(branch.start+branch.end)*.5f
            val lane=branch.center(station)+1.65f
            assertTrue(branch.nameAr,abs(lane)>20f)
            assertTrue(branch.nameAr,TerrainDriving.isOnRoad(station,lane))
            assertFalse(branch.nameAr,TerrainDriving.blocked(station,lane,1f))
            assertEquals(branch.surface,TerrainDriving.surfaceAt(station,lane))
            assertEquals(RoadSplineNetwork.sampleAt(station).y,TerrainDriving.height(station,lane),.001f)
            for (p in branch.points) {
                val sample=RoadSplineNetwork.sampleAt(p.d)
                assertFalse(sample.hasTunnel || sample.hasBridge)
                assertTrue(TerrainDriving.isOnRoad(p.d,p.l))
                assertFalse(TerrainDriving.blocked(p.d,p.l,1f))
            }
            val middle=MapPoint(station,lane)
            val entry=StreetNavigation.route(MapPoint(branch.start-50f,2.65f),middle)
            val exit=StreetNavigation.route(middle,MapPoint(branch.end+50f,2.65f))
            assertTrue(branch.nameAr,entry.size>4 && exit.size>4)
            assertTrue(entry.drop(1).dropLast(1).any { abs(it.l)>20f })
            assertTrue(exit.drop(1).dropLast(1).any { abs(it.l)>20f })
            assertTrue(DriverRoute(MapPoint(branch.start-50f,2.65f),middle).reachable)
            assertTrue(DriveDestinations.all.any { it.label==branch.nameAr && it.point==middle })
        }
    }

    @Test fun offRoadSearchFindsAContinuousDetourAroundAWall() {
        val start=MapPoint(100f,0f)
        val goal=MapPoint(132f,0f)
        fun clear(a: MapPoint,b: MapPoint): Boolean {
            val steps=ceil(a.distance(b)/.5f).toInt().coerceAtLeast(1)
            return (0..steps).all { i ->
                val t=i.toFloat()/steps
                val d=a.d+(b.d-a.d)*t; val l=a.l+(b.l-a.l)*t
                !(d in 108f..120f && abs(l)<9f)
            }
        }
        assertFalse(clear(start,goal))
        val path=RecoveryPathSearch.plan(start,goal,::clear)
        assertTrue(path.size>=2)
        assertEquals(goal,path.last())
        assertTrue(path.any { abs(it.l)>=9f })
        assertTrue((listOf(start)+path).zipWithNext().all { (a,b) -> clear(a,b) })
        assertTrue(RecoveryPathSearch.plan(start,goal) { _,_ -> false }.isEmpty())
    }

    @Test fun steeringAndSurfaceWorkOnRegionalRoadInEveryDrivingMode() {
        val branch=RegionalRoads.all.first { it.id=="dhamar_rural" }
        val station=12600f
        for (mode in DrivingRealismMode.entries) {
            val car=VehiclePhysicsEngine()
            car.realismMode=mode
            car.resetToRoad(station,branch.center(station)+1.65f)
            val before=car.distanceAlongRoadM
            repeat(120) { car.step(1f/60f,ControlInputs(throttle=.65f),null) }
            assertTrue(car.posY.isFinite())
            assertTrue(car.distanceAlongRoadM>before)
            assertTrue(abs(car.lateralOffsetM)>20f)
        }
    }
}
