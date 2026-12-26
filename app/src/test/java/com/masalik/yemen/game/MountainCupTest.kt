package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test

class MountainCupTest {
    @Test fun medalsAndRollover() {
        assertEquals("1:00.0", MountainCup.clock(59.99f))
        assertEquals("ذهبية", MountainCup.medal(40f, 40))
        assertEquals("فضية", MountainCup.medal(50f, 40))
        assertEquals("برونزية", MountainCup.medal(50.1f, 40))
    }

    @Test fun orderedGatesSurviveResumeAndRejectReverse() {
        for (track in MountainCup.tracks) {
            assertEquals(track, MissionsCatalog.ALL_OFFLINE_MISSIONS.single { it.id == track.id })
            var run = MissionRun(track)
            assertEquals(4, run.objectives.size)
            assertEquals(track.finishDistanceM, run.objectives.last().distance, .01f)
            fun pass(d: Float, speed: Float) {
                run.advance(.1f, VehicleTelemetry(distanceAlongRoadM = d, lateralOffsetM = 2.55f,
                    forwardSpeedMs = speed), 0f, 0f)
            }
            pass(track.finishDistanceM, 10f)
            pass(run.target!!.distance, -10f)
            assertEquals(0, run.stage)
            pass(run.target!!.distance, 10f)
            run = MissionRun(track, run.snapshot(2.55f, null))
            assertEquals(1, run.stage)
            assertEquals(.3f, run.elapsed, .001f)
            repeat(3) { pass(run.target!!.distance, 10f) }
            assertTrue(run.finished)
        }
    }

    @Test fun bendWarningsMatchRoadAndStopAtFinish() {
        val cues = MountainCup.tracks.flatMap { track ->
            assertEquals("تابع المسار", MountainCup.cue(track.finishDistanceM, track.finishDistanceM))
            (track.startDistanceM.toInt()..track.finishDistanceM.toInt() step 5).map {
                MountainCup.cue(it.toFloat(), track.finishDistanceM)
            }
        }
        assertTrue(cues.any { it.startsWith("يمين") })
        assertTrue(cues.any { it.startsWith("يسار") })
    }

    @Test fun brakesHoldOnlyWithEnoughForceAndNeverReverseMotion() {
        val downhill = GradeDynamics.gravityN(1600f, -10f, 0f)
        assertEquals(1561.8f, downhill, 1f)
        assertEquals(-downhill, GradeDynamics.gravityN(1600f, -10f, kotlin.math.PI.toFloat()), .1f)
        assertEquals(0f, GradeDynamics.brakedSpeed(0f, downhill, 2000f, 1600f, .02f), 0f)
        assertTrue(GradeDynamics.brakedSpeed(0f, downhill, 400f, 1600f, .02f) > 0f)
        for (v in listOf(.1f, -.1f)) {
            assertEquals(0f, GradeDynamics.brakedSpeed(v, 0f, 12000f, 1600f, .02f), 0f)
        }
    }

    @Test fun heightAndGradeChangeSmoothlyAcrossRegionalJoins() {
        val samples = RoadSplineNetwork.getAllSamples()
        for ((a, b) in samples.asList().zipWithNext()) {
            assertTrue("height step at ${a.distanceM}", kotlin.math.abs(a.y - b.y) < .8f)
            assertTrue("grade step at ${a.distanceM}", kotlin.math.abs(a.gradePct - b.gradePct) < 1f)
        }
    }
}
