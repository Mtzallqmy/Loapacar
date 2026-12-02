package com.masalik.yemen.game

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

class VehicleMeasurementsTest {
    @Test fun compareMarketAccelerationAndBrakingFromThirty() {
        val step = 1f / 60f
        val distances = mutableMapOf<Triple<VehicleId, Float, WeatherPreset>, Float>()
        val scenarios = listOf(
            Triple(VehicleId.MADINA, 0f, WeatherPreset.CLEAR),
            Triple(VehicleId.SAQR, 0f, WeatherPreset.CLEAR),
            Triple(VehicleId.SAQR, 280f, WeatherPreset.CLEAR),
            Triple(VehicleId.SAQR, 0f, WeatherPreset.HEAVY_RAIN),
            Triple(VehicleId.SAQR, 280f, WeatherPreset.HEAVY_RAIN)
        )
        for ((id, payload, weather) in scenarios) {
            val vehicle = VehiclePhysicsEngine()
            vehicle.selectVehicle(id, VehicleFleetCatalog.defaultCustomizations().getValue(id))
            vehicle.resetToRoad(256f, CityStreetNetwork.SIDE_STREET_OFFSET_M)
            vehicle.jobPayloadKg = payload
            vehicle.weather = weather
            if (weather == WeatherPreset.HEAVY_RAIN) {
                repeat(600) { vehicle.step(step, ControlInputs(handbrake = true), null) }
                assertTrue(vehicle.telemetry().roadWetness > 0.65f)
            }
            var ticks = 0
            while (vehicle.forwardSpeedMs < 30f / 3.6f && ticks < 1200) {
                vehicle.step(step, ControlInputs(throttle = 1f), null)
                ticks++
            }
            assertTrue("$id reaches 30 km/h", ticks < 1200)
            val brakeAt = vehicle.totalDistanceDrivenM
            val entrySpeed = vehicle.forwardSpeedMs * 3.6f
            var brakingTicks = 0
            var peakDeceleration = 0f
            while (abs(vehicle.forwardSpeedMs) > .05f && brakingTicks < 600) {
                val telemetry = vehicle.step(step, ControlInputs(brake = 1f), null)
                peakDeceleration = maxOf(peakDeceleration, telemetry.decelerationMs2)
                brakingTicks++
            }
            val distance = vehicle.totalDistanceDrivenM - brakeAt
            assertTrue("$id stops under service brake", brakingTicks < 600 && distance > 0f)
            assertTrue("Braking is reflected in live vehicle telemetry", peakDeceleration > 3.2f)
            distances[Triple(id, payload, weather)] = distance
            println(String.format(Locale.ROOT,
                "%s %s payload=%.0f kg acceleration=%.3f s brake_entry=%.2f km/h stopping_distance=%.2f m",
                id, weather, payload, ticks * step, entrySpeed, distance))
        }
        val empty = distances.getValue(Triple(VehicleId.SAQR, 0f, WeatherPreset.CLEAR))
        val loaded = distances.getValue(Triple(VehicleId.SAQR, 280f, WeatherPreset.CLEAR))
        val wetEmpty = distances.getValue(Triple(VehicleId.SAQR, 0f, WeatherPreset.HEAVY_RAIN))
        val wetLoaded = distances.getValue(Triple(VehicleId.SAQR, 280f, WeatherPreset.HEAVY_RAIN))
        assertTrue("The loaded pickup should need additional braking distance on the test strip",
            loaded - empty in .12f..1.2f)
        assertTrue("Wet asphalt should increase stopping distance at either load",
            wetEmpty > empty && wetLoaded > loaded)
        assertTrue("The load should increase stopping distance on wet asphalt", wetLoaded > wetEmpty)
    }
}
