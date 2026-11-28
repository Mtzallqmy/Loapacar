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

    @Test fun offRoadAutopilotUsesNormalPhysicsAndReducesRouteError() {
        val car=VehiclePhysicsEngine()
        val world=LivingWorldSimulation().apply { trafficVehicles.clear(); pedestrians.clear(); trafficSignals.forEach { it.phase=TrafficSignalPhase.GREEN } }
        val driver=AutoDriver()
        car.resetToRoad(17450f,45f,-.85f)
        car.transmissionMode="manual"
        car.manualGearIndex=0
        car.engineRunning=false
        assertTrue(driver.canEngage(car))
        val initial=abs(car.lateralOffsetM-2.65f)
        var best=initial
        repeat(3600) {
            val command=driver.step(car,world,AutoDriveStyle.MOUNTAIN)
            car.step(1f/60f,command.pedals,null)
            best=minOf(best,abs(car.lateralOffsetM-2.65f))
        }
        assertTrue("initial=$initial best=$best pose=${car.distanceAlongRoadM},${car.lateralOffsetM}",best<initial*.6f)
        assertEquals("manual",car.transmissionMode)
    }

    @Test fun trafficHeadwayRespondsToWeatherAndLeadVehicle() {
        assertEquals(0f,TrafficFlow.safeSpeed(4f,0f,12f,false),.001f)
        assertTrue(TrafficFlow.safeSpeed(30f,8f,18f,true)<TrafficFlow.safeSpeed(30f,8f,18f,false))
        assertTrue(TrafficFlow.safeSpeed(20f,5f,12f,false)<TrafficFlow.safeSpeed(45f,5f,12f,false))
    }
}
