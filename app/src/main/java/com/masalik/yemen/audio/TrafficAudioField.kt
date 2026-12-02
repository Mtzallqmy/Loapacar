package com.masalik.yemen.audio

import com.masalik.yemen.game.CityLife
import com.masalik.yemen.game.RoadSplineNetwork
import com.masalik.yemen.game.CityStreetNetwork
import com.masalik.yemen.game.YemenJourneys
import com.masalik.yemen.game.TrafficVehicleAgent
import com.masalik.yemen.game.TrafficVehicleType
import com.masalik.yemen.game.VehicleTelemetry
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class TrafficAudioField(val gain: Float = 0f, val pan: Float = 0f, val pitchHz: Float = 55f) {
    companion object {
        fun sample(player: VehicleTelemetry, cars: List<TrafficVehicleAgent>): TrafficAudioField {
            var nearest: TrafficVehicleAgent? = null
            var gap = 38f
            for (car in cars) {
                val d = hypot(car.worldX - player.posX, car.worldZ - player.posZ)
                if (d < gap) { nearest = car; gap = d }
            }
            val car = nearest ?: return TrafficAudioField()
            val dx = car.worldX - player.posX
            val dz = car.worldZ - player.posZ
            val side = dx * cos(player.headingRad) - dz * sin(player.headingRad)
            val along = dx * sin(player.headingRad) + dz * cos(player.headingRad)
            val closing = (player.forwardSpeedMs - car.speedMs * car.direction) * if (along >= 0) 1f else -1f
            val base = when (car.type) {
                TrafficVehicleType.TRUCK, TrafficVehicleType.MINIBUS -> 42f
                TrafficVehicleType.SPORTS_COUPE -> 78f
                else -> 55f
            }
            val pitch = (base + abs(car.speedMs) * 4.2f) * (343f / (343f - closing.coerceIn(-50f, 50f)))
            return TrafficAudioField((1f - gap / 38f).let { it * it }, (side / gap.coerceAtLeast(1f)).coerceIn(-1f, 1f), pitch)
        }
    }
}

internal data class TaizStreetSound(val crowd: Float = 0f, val crowdPan: Float = 0f,
                                    val busBrake: Float = 0f, val busPan: Float = 0f) {
    companion object {
        private val market by lazy { RoadSplineNetwork.sampleAt(YemenJourneys.TAIZ_MARKET_M) }

        fun sample(player: VehicleTelemetry, cars: List<TrafficVehicleAgent>, hour: Float): TaizStreetSound {
            val marketX = market.x + market.rightX * CityStreetNetwork.SIDE_STREET_OFFSET_M
            val marketZ = market.z + market.rightZ * CityStreetNetwork.SIDE_STREET_OFFSET_M
            val dx = marketX - player.posX
            val dz = marketZ - player.posZ
            val distance = hypot(dx,dz)
            val crowd = if (CityLife.clock(hour) in 7f..<22f)
                (1f - distance / 66f).coerceIn(0f,1f) * CityLife.attendance(hour) else 0f
            val rx = cos(player.headingRad)
            val rz = -sin(player.headingRad)
            val crowdPan = (dx*rx + dz*rz) / distance.coerceAtLeast(1f)
            var hiss = 0f
            var busPan = 0f
            for (bus in cars) {
                if (bus.type != TrafficVehicleType.MINIBUS || bus.stopDwellSec !in .001f..1.1f) continue
                val bx = bus.worldX - player.posX
                val bz = bus.worldZ - player.posZ
                val gap = hypot(bx,bz)
                val gain = (1f-gap/36f).coerceIn(0f,1f) * (1f-bus.stopDwellSec/1.1f)
                if (gain > hiss) {
                    hiss = gain
                    busPan = (bx*rx + bz*rz) / gap.coerceAtLeast(1f)
                }
            }
            return TaizStreetSound(crowd,crowdPan,hiss,busPan)
        }
    }
}
