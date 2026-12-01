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
