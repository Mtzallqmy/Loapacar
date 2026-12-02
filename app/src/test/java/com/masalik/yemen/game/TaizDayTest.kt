package com.masalik.yemen.game

import com.masalik.yemen.audio.TaizStreetSound
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class TaizDayTest {
    @Test fun drivenForksChangeTheGpsAndSurviveReload() {
        val trip = YemenJourneys.taizRoutes.first().mission
        val run = MissionRun(trip.copy(timeOfDayPreset = TimeOfDayPreset.SUNSET), MissionProgress(trip.id, stage=1))
        val moving = VehicleTelemetry(distanceAlongRoadM=315f, lateralOffsetM=2.8f, forwardSpeedMs=5f)
        run.advance(.05f, moving, 0f, 0f)
        assertFalse(run.marketExit)
        assertEquals(2, run.stage)
        run.advance(.05f, moving.copy(distanceAlongRoadM=950f, lateralOffsetM=SabirRoad.offset(950f)), 0f, 0f)
        assertTrue(run.terraceClimb)
        val resumed = MissionRun(trip, run.snapshot(2.8f,null))
        assertEquals(run.target,resumed.target)
        assertTrue(resumed.rainyEvening)
        assertFalse(resumed.marketExit)
        assertTrue(resumed.terraceClimb)
        assertEquals(280f,resumed.payloadKg,0f)
    }

    @Test fun profileMeasuresOutAndBackAndLabelsEachStop() {
        val profiles = YemenJourneys.taizRoutes.map { it.elevationProfile() }
        for ((i,profile) in profiles.withIndex()) {
            assertEquals(YemenJourneys.taizRoutes[i].stops.size,profile.stops.size)
            assertTrue(profile.stops.zipWithNext().all { (a,b) -> a.first < b.first })
            assertEquals(profile.length,profile.stops.last().first,.01f)
            assertTrue(profile.length > 4000f)
            assertEquals(profile.stops.first().second,profile.stops.last().second,.01f)
        }
        assertTrue(abs(profiles.first().length - profiles.last().length) > 1f)
    }

    @Test fun busSignalsBoardsTheQueueThenMergesAndTaxiCompletesItsParkingStop() {
        val sim = LivingWorldSimulation()
        sim.recenterTraffic(110f, TrafficDensity.LIGHT)
        val bus = sim.trafficVehicles.first { it.type == TrafficVehicleType.MINIBUS && it.direction == 1 }
        val taxi = sim.trafficVehicles.first { it.type == TrafficVehicleType.TAXI_YEMEN && it.direction == 1 }
        sim.trafficVehicles.retainAll(listOf(bus,taxi))
        val queue = sim.pedestrians.filter { it.busQueueIndex >= 0 }
        assertEquals(3,queue.size)
        var indicated = false
        var merging = false
        var boarded = false
        var parked = false
        repeat(1400) {
            sim.update(.05f,160f,-17f,0f,0f,WeatherPreset.CLEAR,9f)
            indicated = indicated || (!bus.servedKerb && bus.turnSignalDir == 1)
            merging = merging || (bus.servedKerb && bus.turnSignalDir == -1)
            boarded = boarded || (bus.stopDwellSec > 4f && bus.speedMs < .3f && queue.none { it.visible })
            parked = parked || (taxi.stopDwellSec > 5f && taxi.speedMs < .3f && taxi.turnSignalDir == 1)
        }
        assertTrue("bus should indicate, board and merge: $indicated $boarded $merging at ${bus.distanceM}", indicated && boarded && merging)
        assertTrue("taxi station at ${taxi.distanceM}", parked && taxi.servedKerb)
    }

    @Test fun marketSoundFollowsTheListenerAndRespectsOpeningHours() {
        val s = RoadSplineNetwork.sampleAt(YemenJourneys.TAIZ_MARKET_M)
        val player = VehicleTelemetry(posX=s.x,posZ=s.z,headingRad=s.headingRad)
        val day = TaizStreetSound.sample(player, emptyList(),9f)
        assertTrue(day.crowd > 0f && day.crowdPan > .99f)
        assertTrue(TaizStreetSound.sample(player.copy(headingRad=s.headingRad+Math.PI.toFloat()), emptyList(),9f).crowdPan < -.99f)
        assertEquals(0f,TaizStreetSound.sample(player, emptyList(),2f).crowd,0f)
        assertEquals(0f,TaizStreetSound.sample(player.copy(posX=s.x+500f), emptyList(),9f).crowd,0f)
    }
}
