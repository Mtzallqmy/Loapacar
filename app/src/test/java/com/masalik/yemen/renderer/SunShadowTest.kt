package com.masalik.yemen.renderer

import org.junit.Assert.*
import org.junit.Test

class SunShadowTest {
    @Test fun shadowFallsAwayFromTheSun() {
        val (x, z) = sunShadowShift(.6f, .6f, 0f)
        assertTrue(x < 0f); assertEquals(0f, z, 1e-6f)
        val (x2, z2) = sunShadowShift(0f, .6f, -.5f)
        assertEquals(0f, x2, 1e-6f); assertTrue(z2 > 0f)
    }

    @Test fun lowSunGivesLongerButBoundedShadow() {
        val high = sunShadowShift(.3f, .95f, 0f).first
        val low = sunShadowShift(.9f, .2f, 0f).first
        assertTrue(kotlin.math.abs(low) > kotlin.math.abs(high))
        assertTrue(kotlin.math.abs(low) <= 1.6f)
    }

    @Test fun badInputIsHarmless() {
        assertEquals(0f to 0f, sunShadowShift(Float.NaN, .5f, 0f))
    }
}

class VignetteStrengthTest {
    @Test fun growsWithSpeedAndNightAndIsBounded() {
        val slow = vignetteStrength(0f, 0f, true)
        val fast = vignetteStrength(160f, 0f, true)
        val night = vignetteStrength(160f, 1f, true)
        assertTrue(slow in .1f..fast); assertTrue(fast < night); assertTrue(night <= .5f)
    }

    @Test fun offOnLowQualityOrBadInput() {
        assertEquals(0f, vignetteStrength(100f, 0f, false), 0f)
        assertEquals(0f, vignetteStrength(Float.NaN, 0f, true), 0f)
    }
}
