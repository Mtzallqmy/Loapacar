package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test

class AutoDriverTest {
    private val driver = AutoDriver()
    private val car = VehiclePhysicsEngine()
    private val world = LivingWorldSimulation().apply {
        trafficVehicles = emptyList()
        pedestrians = emptyList()
    }

    @Test fun acceptsOpposingLaneReverseParkAndManualModes() {
        car.resetToRoad(500f,-2.65f,3.14f)
        car.transmissionMode="manual"
        car.manualGearIndex=-1
        car.autoShifter=AutomaticShifterState.R
        assertTrue(driver.canEngage(car))
        val command=driver.step(car,world,AutoDriveStyle.SCENIC)
        assertEquals(AutoDriveStatus.RECOVERING,command.status)
        assertTrue(command.pedals.automated)
        car.step(1f/60f,command.pedals,null)
        assertEquals("manual",car.transmissionMode)
        assertTrue(car.manualGearIndex>0)
        car.engineRunning=false
        car.autoShifter=AutomaticShifterState.P
        assertTrue(driver.canEngage(car))
        car.step(1f/60f,driver.step(car,world,AutoDriveStyle.SCENIC).pedals,null)
        assertTrue(car.engineRunning)
        car.fuelLiters=0f
        assertFalse(driver.canEngage(car))
    }

    @Test fun brakesForSignalThenContinuesOnGreen() {
        val signal = world.trafficSignals.first()
        car.resetToRoad(signal.def.distanceM - car.spec.bodyLengthM / 2f - 2f, 2.65f)
        signal.phase = TrafficSignalPhase.RED
        val stopped = driver.step(car,world,AutoDriveStyle.SCENIC)
        assertEquals(AutoDriveStatus.WAITING,stopped.status)
        assertTrue(stopped.pedals.brake > .5f)
        signal.phase = TrafficSignalPhase.GREEN
        assertTrue(driver.step(car,world,AutoDriveStyle.SCENIC).pedals.throttle > 0f)
    }

    @Test fun followsAnEmptyStretchThroughTheRegularPhysicsLoop() {
        car.resetToRoad(1800f,2.5f)
        var maxOffsetError = 0f
        repeat(1440) {
            car.step(1f / 60f,driver.step(car,world,AutoDriveStyle.SCENIC).pedals,null)
            maxOffsetError = maxOf(maxOffsetError,kotlin.math.abs(car.lateralOffsetM - 2.65f))
        }
        assertTrue(car.distanceAlongRoadM > 1960f)
        assertTrue("lane deviation $maxOffsetError",maxOffsetError < 1.15f)
    }

    @Test fun brakesBeforeTakingOverWhenTheCarRollsBackOnAnIncline() {
        car.resetToRoad(1450f, 2.65f)
        repeat(60) { car.step(1f / 60f, ControlInputs(), null) }
        assertTrue(car.forwardSpeedMs < -.08f)
        assertTrue(driver.canEngage(car))
        val command = driver.step(car, world, AutoDriveStyle.MOUNTAIN)
        assertEquals(AutoDriveStatus.HOLDING, command.status)
        assertEquals(0f, command.pedals.throttle, 0f)
        assertTrue(command.pedals.brake >= .8f)
    }

    @Test fun holdsPositionBeforeEndBoundary() {
        car.resetToRoad(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 27f,2.65f)
        val command = driver.step(car,world,AutoDriveStyle.TOURING)
        assertEquals(AutoDriveStatus.ARRIVING,command.status)
        assertEquals(0f,command.pedals.throttle,0f)
        assertTrue(command.pedals.brake > .5f)
    }

    private fun topSpeedKmh(style: AutoDriveStyle, startM: Float, seconds: Int): Float {
        val c = VehiclePhysicsEngine()
        val w = LivingWorldSimulation().apply { trafficVehicles = emptyList(); pedestrians = emptyList() }
        val d = AutoDriver()
        c.resetToRoad(startM, 2.65f)
        var top = 0f
        repeat(seconds * 60) {
            val cmd = d.step(c, w, style)
            c.step(1f / 60f, cmd.pedals, null)
            top = maxOf(top, c.forwardSpeedMs * 3.6f)
        }
        return top
    }

    @Test fun autoStyleDrivesFasterThanTheCalmStyleOnOpenRoad() {
        val calm = topSpeedKmh(AutoDriveStyle.SCENIC, 20500f, 45)
        val auto = topSpeedKmh(AutoDriveStyle.AUTO, 20500f, 45)
        assertTrue("auto $auto vs calm $calm", auto > calm + 8f)
        assertTrue("auto must stay finite and sane: $auto", auto in 5f..140f)
    }
}
