package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class OffRoadRecoveryTest {
    @Test fun surfacesAndTerrainUseTheSameGround() {
        assertEquals(SurfaceType.SAND,TerrainDriving.surfaceAt(16500f,80f))
        assertEquals(SurfaceType.DIRT,TerrainDriving.surfaceAt(6000f,70f))
        assertEquals(SurfaceType.MUD,TerrainDriving.surfaceAt(6000f,70f,WeatherPreset.HEAVY_RAIN))
        assertTrue(TerrainDriving.blocked(6000f,121f))
        val car=VehiclePhysicsEngine()
        car.resetToRoad(6000f,65f)
        assertEquals(TerrainDriving.height(6000f,65f)+car.customization.rideHeightOffsetM,car.posY,.001f)
        val initial=car.posX to car.posZ
        repeat(360) { car.step(1f/60f,ControlInputs(throttle=.65f,steer=.04f),null) }
        assertTrue(kotlin.math.hypot(car.posX-initial.first,car.posZ-initial.second)>2f)
        assertTrue(abs(car.lateralOffsetM)>15f)
        assertTrue(car.posY.isFinite())
    }

    @Test fun controlsRemainActiveOutsideStreetInEveryRealismMode() {
        for (mode in DrivingRealismMode.entries) {
            val car=VehiclePhysicsEngine()
            car.realismMode=mode
            car.steeringAssistEnabled=false
            car.resetToRoad(16800f,75f,.35f)
            val previous=car.headingRad
            repeat(180) { car.step(1f/60f,ControlInputs(throttle=.65f,steer=-.4f),null) }
            assertTrue(abs(car.headingRad-previous)>.03f)
            assertTrue(abs(car.lateralOffsetM)>14f)
        }
    }

    @Test fun offRoadAutopilotRejoinsAndFollowsItsLaneFromEitherShoulder() {
        val world=LivingWorldSimulation().apply { trafficVehicles = emptyList(); pedestrians = emptyList(); trafficSignals.forEach { it.phase=TrafficSignalPhase.GREEN } }
        for (side in listOf(-1,1)) for (mode in DrivingRealismMode.entries) {
            val car=VehiclePhysicsEngine()
            val driver=AutoDriver()
            car.realismMode=mode
            car.resetToRoad(17450f,side*45f,-side*.85f)
            car.transmissionMode="manual"
            car.manualGearIndex=0
            car.engineRunning=false
            assertTrue(driver.canEngage(car))
            var consecutive=0
            for (tick in 1..7200) {
                val command=driver.step(car,world,AutoDriveStyle.MOUNTAIN)
                car.step(1f/60f,command.pedals,null)
                val tracking=abs(car.lateralOffsetM-2.65f)<1.4f &&
                    abs(car.headingOffsetFromRoadRad)<.22f && car.forwardSpeedMs>1f
                consecutive=if(tracking) consecutive+1 else 0
                if(consecutive==180) break
            }
            assertEquals("side=$side mode=$mode d=${car.distanceAlongRoadM} lane=${car.lateralOffsetM}",180,consecutive)
            assertEquals("manual",car.transmissionMode)
        }
    }

    @Test fun invalidFrameAndControlsDoNotCorruptVehiclePose() {
        val car = VehiclePhysicsEngine()
        car.resetToRoad(6000f, 65f)
        val x = car.posX
        val z = car.posZ
        car.step(Float.NaN, ControlInputs(throttle = 1f), null)
        car.step(0f, ControlInputs(throttle = 1f), null)
        assertEquals(x, car.posX, 0f)
        assertEquals(z, car.posZ, 0f)
        repeat(30) {
            car.step(1f / 60f, ControlInputs(throttle = Float.NaN, steer = Float.POSITIVE_INFINITY), null)
        }
        assertTrue(car.posX.isFinite())
        assertTrue(car.posZ.isFinite())
        assertTrue(car.forwardSpeedMs.isFinite())
        assertTrue(car.headingRad.isFinite())
    }

    @Test fun selectedReturnTripRejoinsTheLaneForItsDirection() {
        val start=MapPoint(17450f,36f)
        val route=DriverRoute(start,MapPoint(17100f,-2.65f))
        assertTrue(route.reachable)
        val entry=route.guide(start,8f)
        assertTrue(entry.error>30f)
        assertTrue(entry.aim.d<start.d)
        assertEquals(-2.65f,entry.aim.l,.01f)
        val car=VehiclePhysicsEngine()
        car.resetToRoad(start.d,start.l,-2.4f)
        val driver=AutoDriver()
        val world=LivingWorldSimulation().apply {
            trafficVehicles = emptyList()
            pedestrians = emptyList()
            trafficSignals.forEach { it.phase=TrafficSignalPhase.GREEN }
        }
        var consecutive=0
        for(tick in 1..7200) {
            val command=driver.step(car,world,AutoDriveStyle.TOURING,route)
            car.step(1f/60f,command.pedals,null)
            val following=abs(car.lateralOffsetM+2.65f)<1.4f && car.forwardSpeedMs>1f &&
                kotlin.math.cos(car.headingOffsetFromRoadRad)<-.97f && car.distanceAlongRoadM<start.d
            consecutive=if(following) consecutive+1 else 0
            if(consecutive==180) break
        }
        assertEquals("return route d=${car.distanceAlongRoadM} lane=${car.lateralOffsetM}",180,consecutive)
    }

    @Test fun terrainClearanceRejectsInvalidCoordinatesAndVehicleOverhang() {
        assertTrue(TerrainDriving.blocked(Float.NaN, 0f))
        assertTrue(TerrainDriving.blocked(6000f, Float.POSITIVE_INFINITY))
        assertTrue(TerrainDriving.blocked(8.5f, 0f, 1f))
        assertTrue(TerrainDriving.blocked(6000f, 119.5f, 1f))
        assertFalse(TerrainDriving.clearSegment(MapPoint(6000f, 0f), MapPoint(Float.NaN, 0f), 1f))
        assertFalse(TerrainDriving.clearSegment(MapPoint(6000f, 0f), MapPoint(7000f, 0f), 1f))
        assertFalse(TerrainDriving.clearSegment(MapPoint(6000f, 118f), MapPoint(6000f, 121f), 1f))
        assertTrue(TerrainDriving.clearSegment(MapPoint(6000f, 0f), MapPoint(6002f, 0f), .5f))
    }

    @Test fun trafficHeadwayRespondsToWeatherAndLeadVehicle() {
        assertEquals(0f,TrafficFlow.safeSpeed(4f,0f,12f,false),.001f)
        assertTrue(TrafficFlow.safeSpeed(30f,8f,18f,true)<TrafficFlow.safeSpeed(30f,8f,18f,false))
        assertTrue(TrafficFlow.safeSpeed(20f,5f,12f,false)<TrafficFlow.safeSpeed(45f,5f,12f,false))
    }
}
