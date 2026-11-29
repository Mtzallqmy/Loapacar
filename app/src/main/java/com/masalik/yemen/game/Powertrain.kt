package com.masalik.yemen.game

import kotlin.math.PI

/** Fictional fleet calibrations. Ratios are dimensionless, height in metres. */
internal class Powertrain(
    val finalDrive: Float, val frontWeight: Float, val cgHeight: Float, val frontDriven: Boolean,
    val peakTorqueFraction: Float, val coastDrag: Float, private val gears: FloatArray
) {
    fun ratio(gear: Int, count: Int): Float {
        if (gear <= 0) return if (gear == 0) 0f else 3.35f
        val index = (gear.coerceIn(1, count)-1) * gears.lastIndex.toFloat() / (count-1).coerceAtLeast(1)
        val lo = index.toInt()
        return gears[lo] + (gears[(lo+1).coerceAtMost(gears.lastIndex)] - gears[lo]) * (index-lo)
    }

    fun torqueFraction(rpm: Float, redline: Float): Float {
        val speed = (rpm/redline).coerceIn(0f,1f)
        return if (speed < peakTorqueFraction) .58f + .42f * speed / peakTorqueFraction
        else 1f - .32f * (speed-peakTorqueFraction)/(1f-peakTorqueFraction)
    }

    fun nextGear(current: Int, count: Int, inputRpm: Float, redline: Float, throttle: Float): Int {
        val gear = current.coerceIn(1,count)
        val shaft = inputRpm * ratio(gear,count)
        val up = redline * (.47f + .40f * throttle)
        if (shaft > up && gear < count) return gear + 1
        if (gear > 1 && shaft < redline*(.22f + .095f*throttle) &&
            inputRpm*ratio(gear-1,count) < up*.95f) return gear-1
        return gear
    }

    fun topSpeedMs(spec: VehicleSpec, gearMultiplier: Float, powerMultiplier: Float): Float {
        val wheel = spec.wheelRadiusM * 2f * PI.toFloat() / 60f
        val gearing = spec.redlineRpm * wheel / (finalDrive * ratio(spec.forwardGearsCount,spec.forwardGearsCount) * gearMultiplier)
        val area = spec.bodyWidthM*spec.bodyHeightM*.85f
        val drag = .5f*1.225f*area*spec.dragCoefficient
        // Fixed iterations only on vehicle or configuration change.
        var low = 0f
        var high = gearing
        repeat(15) {
            val v = (low+high)*.5f
            if ((drag*v*v + spec.rollingResistance)*v < spec.maxPowerHp*745.7f*.86f*powerMultiplier) low=v else high=v
        }
        return high
    }

    companion object {
        private val sedan = Powertrain(3.65f,.60f,.52f,true,.55f,62f,floatArrayOf(3.82f,2.16f,1.51f,1.16f,.89f,.70f))
        private val pickup = Powertrain(3.91f,.55f,.78f,false,.43f,115f,floatArrayOf(4.15f,2.30f,1.48f,1f,.79f))
        private val bus = Powertrain(4.56f,.52f,1.02f,false,.39f,152f,floatArrayOf(4.65f,2.62f,1.69f,1.24f,.97f,.77f))
        private val suv = Powertrain(3.91f,.54f,.73f,false,.50f,92f,floatArrayOf(3.88f,2.29f,1.53f,1.13f,.86f,.68f))
        private val compactTaxi = Powertrain(3.92f,.62f,.49f,true,.58f,58f,floatArrayOf(3.73f,2.14f,1.48f,1.10f,.86f,.72f))
        private val luxury = Powertrain(3.15f,.53f,.56f,false,.52f,76f,floatArrayOf(4.42f,2.71f,1.84f,1.41f,1.00f,.82f,.65f))
        private val tourer = Powertrain(3.73f,.53f,.82f,false,.47f,104f,floatArrayOf(4.05f,2.32f,1.61f,1.18f,.87f,.70f))
        private val desert = Powertrain(4.10f,.52f,.88f,false,.46f,122f,floatArrayOf(4.62f,2.80f,1.86f,1.39f,1.04f,.80f,.66f))
        private val rescue = Powertrain(4.21f,.51f,.87f,false,.45f,130f,floatArrayOf(4.36f,2.66f,1.70f,1.22f,.92f,.76f))
        private val heavy = Powertrain(4.88f,.49f,1.16f,false,.35f,185f,floatArrayOf(5.40f,3.73f,2.58f,1.89f,1.42f,1.10f,.89f,.73f))
        private val sport = Powertrain(3.20f,.48f,.44f,false,.66f,70f,floatArrayOf(3.87f,2.59f,1.92f,1.47f,1.19f,.97f,.77f))
        private val minibus = Powertrain(4.34f,.57f,.93f,false,.42f,137f,floatArrayOf(4.25f,2.57f,1.58f,1.15f,.87f,.74f))
        private val lightPickup = Powertrain(4.10f,.58f,.71f,false,.44f,98f,floatArrayOf(4.00f,2.34f,1.47f,1f,.81f))
        private val prado = Powertrain(3.583f,.54f,.75f,false,.48f,96f,
            floatArrayOf(4.413f,2.808f,1.95f,1.511f,1.274f,1f,.793f,.651f))
        private val lc79 = Powertrain(4.10f,.55f,.85f,false,.46f,118f,
            floatArrayOf(3.60f,2.09f,1.49f,1f,.687f,.58f))
        private val shaas25 = Powertrain(4.10f,.55f,.85f,false,.44f,118f,
            floatArrayOf(4.53f,2.53f,1.54f,1.00f,.86f))
        private val hilux25 = Powertrain(3.909f,.55f,.78f,false,.43f,112f,
            floatArrayOf(4.20f,2.43f,1.49f,1.00f,.80f,.65f))
        private val lc76 = Powertrain(4.10f,.54f,.82f,false,.47f,104f,
            floatArrayOf(3.60f,2.09f,1.49f,1f,.69f,.58f))
        private val hiace25 = Powertrain(3.727f,.50f,.85f,false,.42f,96f,
            floatArrayOf(4.20f,2.40f,1.50f,1.00f,.80f,.65f))
        fun forVehicle(id: VehicleId) = when(id) {
            VehicleId.SHAAS_2025 -> shaas25
            VehicleId.HILUX_2025 -> hilux25
            VehicleId.LC76_2025 -> lc76
            VehicleId.HIACE_2025 -> hiace25
            VehicleId.PRADO_2024 -> prado
            VehicleId.LC79_2024 -> lc79
            VehicleId.SHAHIQ -> suv
            VehicleId.SAQR -> pickup
            VehicleId.MADINA -> sedan
            VehicleId.ASIL -> luxury
            VehicleId.HAFILAT -> bus
            VehicleId.RAHHAL -> tourer
            VehicleId.BADIYA -> desert
            VehicleId.MUNQIDH -> rescue
            VehicleId.JABAL -> heavy
            VehicleId.BARQ -> sport
            VehicleId.SAHIL -> compactTaxi
            VehicleId.QAFILA -> minibus
            VehicleId.NIMR -> lightPickup
            else -> LivingFleet.powertrain(id)
        }
    }
}
