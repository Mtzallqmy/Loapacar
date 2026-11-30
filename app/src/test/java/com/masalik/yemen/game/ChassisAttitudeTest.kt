package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test

class ChassisAttitudeTest {
    private fun run(target: Float, seconds: Float, dt: Float = 1f / 60f): List<Float> {
        val a = ChassisAttitude()
        return (0 until (seconds / dt).toInt()).map { a.step(dt, target, .2f) }
    }

    @Test fun settlesOnTheTarget() {
        assertEquals(.05f, run(.05f, 3f).last(), .002f)
    }

    @Test fun overshootsALittleButNotWildly() {
        val peak = run(.05f, 3f).max()
        assertTrue("peak $peak", peak > .0505f && peak < .05f * 1.25f)
    }

    @Test fun stableOnLongFramesAndBadInput() {
        val a = ChassisAttitude()
        repeat(200) { a.step(.5f, .09f, .095f) }
        assertTrue(a.angle in -.095f..(.095f))
        val before = a.angle
        assertEquals(before, a.step(Float.NaN, .05f, .1f), 0f)
    }

    @Test fun respondsWithinAFractionOfASecond() {
        val s = run(.06f, .4f)
        assertTrue(s.last() > .06f * .6f)
    }
}
