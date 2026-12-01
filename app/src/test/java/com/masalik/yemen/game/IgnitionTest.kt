package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class IgnitionTest {
    private fun car() = VehiclePhysicsEngine().apply { resetToRoad(250f) }

    @Test fun coldStartCranksThenRunsAndDeliversNoPowerWhileCranking() {
        val c = car(); c.beginColdStart()
        assertFalse(c.engineRunning); assertTrue(c.engineCranking)
        repeat(60) { c.step(1f / 60f, ControlInputs(throttle = 1f), null) }   // 1.0 s of full throttle
        assertTrue(c.engineCranking); assertFalse(c.engineRunning)
        assertTrue("no movement while cranking", abs(c.forwardSpeedMs) < .1f)
        repeat(60) { c.step(1f / 60f, ControlInputs(), null) }               // past 1.65 s
        assertFalse(c.engineCranking); assertTrue(c.engineRunning)
        repeat(120) { c.step(1f / 60f, ControlInputs(throttle = 1f), null) }
        assertTrue("moves once running", c.forwardSpeedMs > 1f)
    }

    @Test fun startEngineIsIgnoredWhenRunningOrOutOfFuel() {
        val c = car(); c.startEngine(); assertFalse(c.engineCranking)
        c.engineRunning = false; c.fuelLiters = 0f; c.startEngine(); assertFalse(c.engineCranking)
    }
}

class PassengerTest {
    @Test fun boardingStopsFillTheCarAndAlightingEmptiesIt() {
        val m = MissionsCatalog.ALL_OFFLINE_MISSIONS.first { mm -> MissionRun(mm).objectives.any { it.kind == ObjectiveKind.BOARD } }
        val run = MissionRun(m)
        var sawWaiting = false; var maxSeated = 0
        for (goal in run.objectives) {
            if (run.target?.kind == ObjectiveKind.BOARD) { sawWaiting = sawWaiting || run.waitingPassengers == PASSENGERS_PER_STOP }
            else assertEquals(0, run.waitingPassengers)
            val t = VehicleTelemetry(distanceAlongRoadM = goal.distance, lateralOffsetM = goal.lane,
                speedKmh = if (goal.isStop) 0f else 10f, forwardSpeedMs = if (goal.isStop) 0f else 3f, handbrake = goal.isStop)
            repeat(if (goal.isStop) 125 else 1) { run.advance(1f / 60f, t, if (goal.reverseRoute) Math.PI.toFloat() else 0f, 0f); run.useEquipment() }
            maxSeated = maxOf(maxSeated, run.seatedPassengers)
        }
        assertTrue(sawWaiting)
        assertTrue(maxSeated >= PASSENGERS_PER_STOP)
        assertTrue(run.finished)
        if (run.objectives.last().kind == ObjectiveKind.ALIGHT) assertEquals(0, run.seatedPassengers)
    }
}

class BoardingIntroTest {
    @org.junit.Test
    fun coldStartRunsBoardingIntroThenFinishes() {
        val p = VehiclePhysicsEngine()
        p.beginColdStart()
        org.junit.Assert.assertEquals(VehiclePhysicsEngine.BOARDING_SEC, p.boardingRemainingSec, 1e-4f)
    }
    @org.junit.Test
    fun keyRestartDoesNotReplayBoarding() {
        val p = VehiclePhysicsEngine()
        p.engineRunning = false
        p.startEngine()
        org.junit.Assert.assertEquals(0f, p.boardingRemainingSec, 0f)
    }
}
