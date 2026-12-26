package com.masalik.yemen.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class TrafficVehicleType {
    SEDAN,
    SPORTS_COUPE,
    SUV_LUXURY,
    TAXI_YEMEN,
    PICKUP,
    HATCHBACK,
    MINIBUS,
    TRUCK,
    POLICE,
    AMBULANCE
}

data class TrafficVehicleAgent(
    val id: Int,
    var distanceM: Float,
    var speedMs: Float,
    val baseSpeedMs: Float,
    val direction: Int, // +1 forward lane (right), -1 oncoming lane (left)
    var laneOffsetM: Float,
    var targetLaneOffsetM: Float = laneOffsetM,
    var turnSignalDir: Int = 0, // -1 left, 0 none, +1 right
    var laneChangeTimerSec: Float = 6f,
    val type: TrafficVehicleType,
    val colorR: Float,
    val colorG: Float,
    val colorB: Float,
    var braking: Boolean = false,
    var headlightsOn: Boolean = false,
    var wheelSpinRad: Float = 0f,
    var steerAngleRad: Float = 0f,
    var bodyRollDeg: Float = 0f,
    var bodyPitchDeg: Float = 0f,
    var suspensionBobM: Float = 0f,
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var worldZ: Float = 0f,
    var headingRad: Float = 0f,
    var incidentSeconds: Float = 0f
)

enum class PedestrianStyle { THOBE_WHITE, MAAWIS_COLORFUL, SHAWL_ELDER, ABAYA_CLASSIC }

data class PedestrianAgent(
    val id: Int,
    val anchorDistanceM: Float,
    var distanceM: Float,
    var lateralOffsetM: Float,
    val isCrosswalkPedestrian: Boolean,
    val intersectionId: String?,
    val sideSign: Int, // -1 left sidewalk, +1 right sidewalk
    var walkDir: Int, // +1 or -1 along sidewalk or across crosswalk
    val walkSpeedMs: Float,
    val style: PedestrianStyle,
    val accentR: Float,
    val accentG: Float,
    val accentB: Float,
    var walkPhaseRad: Float = 0f,
    var isMoving: Boolean = true,
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var worldZ: Float = 0f,
    var headingRad: Float = 0f,
    val isMarketResident: Boolean = false
)

data class ParkedCarPlacement(
    val distanceM: Float,
    val lateralOffsetM: Float,
    val type: TrafficVehicleType,
    val colorR: Float,
    val colorG: Float,
    val colorB: Float,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val headingRad: Float
)

data class TrafficSignalRuntime(
    val def: TrafficIntersectionDef,
    var phase: TrafficSignalPhase = TrafficSignalPhase.GREEN,
    var secondsRemaining: Int = 10,
    var pedestriansCrossing: Boolean = false
)

data class AtmosphereSnapshot(
    val skyR: Float,
    val skyG: Float,
    val skyB: Float,
    val horizonR: Float,
    val horizonG: Float,
    val horizonB: Float,
    val sunR: Float,
    val sunG: Float,
    val sunB: Float,
    val sunIntensity: Float,
    val ambientIntensity: Float,
    val nightFactor: Float,
    val fogDensity: Float,
    val sunDirX: Float,
    val sunDirY: Float,
    val sunDirZ: Float
)

class LivingWorldSimulation {

    val trafficVehicles: MutableList<TrafficVehicleAgent> = mutableListOf()
    val pedestrians: MutableList<PedestrianAgent> = mutableListOf()
    val parkedCars: List<ParkedCarPlacement>
    val trafficSignals: List<TrafficSignalRuntime> =
        RoadSplineNetwork.TRAFFIC_INTERSECTIONS.map { TrafficSignalRuntime(it) }

    var nearbyTrafficSignal: NearbyTrafficSignalInfo? = null
        private set
    var nearbyRadar: RadarAlertInfo? = null
        private set
    var emergencySirenProximity: Float = 0f
        private set

    private val radarCooldowns = HashMap<String, Float>()
    private var elapsedSec: Float = 0f
    private val carColors = listOf(
        Triple(0.95f, 0.95f, 0.96f), // Pearl Frost White
        Triple(0.78f, 0.81f, 0.85f), // Liquid Silver Metallic
        Triple(0.86f, 0.74f, 0.48f), // Marib Desert Champagne
        Triple(0.11f, 0.44f, 0.86f), // Electric Sapphire Blue
        Triple(0.86f, 0.14f, 0.16f), // Racing Crimson Red
        Triple(0.14f, 0.17f, 0.22f), // Obsidian Charcoal
        Triple(0.94f, 0.68f, 0.08f), // Golden Sunset Amber
        Triple(0.10f, 0.56f, 0.38f), // Ibb Emerald Metallic
        Triple(0.06f, 0.62f, 0.68f), // Socotra Turquoise
        Triple(0.92f, 0.36f, 0.08f), // Volcanic Sunset Orange
        Triple(0.42f, 0.18f, 0.66f), // Royal Amethyst
        Triple(0.52f, 0.10f, 0.18f), // Deep Wine Burgundy
        Triple(0.42f, 0.48f, 0.54f), // Nardo Sport Grey
        Triple(0.12f, 0.58f, 0.86f), // Coastal Sky Metallic
        Triple(0.76f, 0.46f, 0.22f), // Sabir Bronze Copper
        Triple(0.24f, 0.38f, 0.26f)  // Highland Olive
    )

    init {
        parkedCars = generateRoadsideParkedCars()
        spawnInitialTraffic(60f)
        spawnCityPedestrians()
    }

    private fun spawnInitialTraffic(centerDistanceM: Float) {
        trafficVehicles.clear()
        val normalTypes = listOf(
            TrafficVehicleType.SEDAN,
            TrafficVehicleType.SUV_LUXURY,
            TrafficVehicleType.PICKUP,
            TrafficVehicleType.TAXI_YEMEN,
            TrafficVehicleType.PICKUP,
            TrafficVehicleType.SEDAN,
            TrafficVehicleType.HATCHBACK,
            TrafficVehicleType.MINIBUS,
            TrafficVehicleType.TRUCK
        )
        for (i in 0 until 34) {
            val dir = if (i % 2 == 0) 1 else -1
            val dist = (centerDistanceM + (i - 16) * 28f + (i % 3) * 6f)
                .coerceIn(25f, RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 30f)
            val type = when (i) {
                5, 21 -> TrafficVehicleType.POLICE
                13, 29 -> TrafficVehicleType.AMBULANCE
                else -> normalTypes[i % normalTypes.size]
            }
            val baseSpeed = when (type) {
                TrafficVehicleType.SPORTS_COUPE -> 17.8f + (i % 3) * 1.2f
                TrafficVehicleType.POLICE -> 17.5f
                TrafficVehicleType.AMBULANCE -> 16.8f
                TrafficVehicleType.SUV_LUXURY -> 14.4f + (i % 3) * 0.9f
                TrafficVehicleType.SEDAN -> 13.8f + (i % 4) * 1.0f
                TrafficVehicleType.TAXI_YEMEN -> 13.2f + (i % 3) * 0.9f
                TrafficVehicleType.HATCHBACK -> 13.4f + (i % 3) * 1.0f
                TrafficVehicleType.PICKUP -> 12.6f + (i % 3) * 0.9f
                TrafficVehicleType.MINIBUS -> 11.4f + (i % 3) * 0.8f
                TrafficVehicleType.TRUCK -> 9.6f + (i % 3) * 0.7f
            }
            val color = when (type) {
                TrafficVehicleType.POLICE -> Triple(0.95f, 0.96f, 0.98f)
                TrafficVehicleType.AMBULANCE -> Triple(0.98f, 0.98f, 0.98f)
                TrafficVehicleType.TAXI_YEMEN -> Triple(0.96f, 0.76f, 0.08f)
                TrafficVehicleType.SPORTS_COUPE -> listOf(
                    Triple(0.90f, 0.12f, 0.16f),
                    Triple(0.08f, 0.46f, 0.92f),
                    Triple(0.96f, 0.42f, 0.06f),
                    Triple(0.96f, 0.82f, 0.08f),
                    Triple(0.08f, 0.74f, 0.66f)
                )[i % 5]
                else -> carColors[(i * 3) % carColors.size]
            }
            val laneOffset = if (dir > 0) 2.75f else -2.75f
            trafficVehicles.add(
                TrafficVehicleAgent(
                    id = i,
                    distanceM = dist,
                    speedMs = baseSpeed * 0.82f,
                    baseSpeedMs = baseSpeed,
                    direction = dir,
                    laneOffsetM = laneOffset,
                    targetLaneOffsetM = laneOffset,
                    laneChangeTimerSec = 4.5f + (i % 7) * 1.9f,
                    type = type,
                    colorR = color.first,
                    colorG = color.second,
                    colorB = color.third
                )
            )
        }
    }

    private fun spawnCityPedestrians() {
        pedestrians.clear()
        var nextId = 1
        val styles = PedestrianStyle.entries
        val accents = listOf(
            Triple(0.85f, 0.22f, 0.20f),
            Triple(0.15f, 0.52f, 0.42f),
            Triple(0.86f, 0.62f, 0.18f),
            Triple(0.24f, 0.42f, 0.74f),
            Triple(0.62f, 0.28f, 0.46f)
        )

        // 1. Crosswalk pedestrians at every traffic light intersection (2 per intersection)
        for ((idx, sig) in RoadSplineNetwork.TRAFFIC_INTERSECTIONS.withIndex()) {
            for (k in 0..1) {
                val side = if (k == 0) -1 else 1
                val style = styles[(idx + k) % styles.size]
                val acc = accents[(idx + k * 2) % accents.size]
                val sample = RoadSplineNetwork.sampleAt(sig.distanceM + 2.5f)
                val lat = side * (sample.widthM * 0.5f + 1.35f)
                pedestrians.add(
                    PedestrianAgent(
                        id = nextId++,
                        anchorDistanceM = sig.distanceM + 2.5f,
                        distanceM = sig.distanceM + 2.5f + (if (k == 0) -0.8f else 0.8f),
                        lateralOffsetM = lat,
                        isCrosswalkPedestrian = true,
                        intersectionId = sig.id,
                        sideSign = side,
                        walkDir = -side,
                        walkSpeedMs = 1.45f,
                        style = style,
                        accentR = acc.first,
                        accentG = acc.second,
                        accentB = acc.third,
                        walkPhaseRad = (idx * 1.3f + k)
                    )
                )
            }
        }

        // 2. Sidewalk residents strolling through every Yemeni city hub & village market
        for ((hubIdx, hub) in RoadSplineNetwork.YEMEN_CITY_HUBS.withIndex()) {
            val countForHub = if (hub.id in listOf("city_taiz_sabir", "city_sanaa_old", "city_shibam_hadramout", "city_aden_mokha_coast")) 22 else 14
            for (p in 0 until countForHub) {
                val offsetAlong = (p - countForHub / 2) * 8f + ((hubIdx * 13 + p * 7) % 15)
                val dist = (hub.distanceM + offsetAlong).coerceIn(25f, RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 40f)
                val sample = RoadSplineNetwork.sampleAt(dist)
                val side = if (p % 2 == 0) -1 else 1
                val lat = side * (sample.widthM * 0.5f + 1.65f + (p % 3) * 0.45f)
                val style = styles[(hubIdx + p) % styles.size]
                val acc = accents[(hubIdx * 3 + p) % accents.size]
                pedestrians.add(
                    PedestrianAgent(
                        id = nextId++,
                        anchorDistanceM = dist,
                        distanceM = dist,
                        lateralOffsetM = lat,
                        isCrosswalkPedestrian = false,
                        intersectionId = null,
                        sideSign = side,
                        walkDir = if (p % 3 == 0) -1 else 1,
                        walkSpeedMs = 1.05f + (p % 4) * 0.18f,
                        style = style,
                        accentR = acc.first,
                        accentG = acc.second,
                        accentB = acc.third,
                        isMarketResident = p % 3 == 0,
                        walkPhaseRad = p * 0.9f
                    )
                )
            }
        }
        // Local walkers stay on the inner shoulder at village bends.
        for ((i,station) in listOf(230,490,780,1170,1450,2090,3100,4060,5620,8380,9780).withIndex()) {
            for (offset in listOf(-12,12)) {
                val d=Ascent.START+station+offset
                val a=RoadSplineNetwork.sampleAt(d)
                val side=if(Ascent.ground(a.x+a.rightX*14f,a.z+a.rightZ*14f) >
                    Ascent.ground(a.x-a.rightX*14f,a.z-a.rightZ*14f)) 1 else -1
                val color=accents[nextId%accents.size]
                pedestrians.add(PedestrianAgent(nextId++,d,d,side*(a.widthM*.5f+.29f),false,null,
                    side, if(offset>0) 1 else -1,1.08f,styles[i%styles.size],
                    color.first,color.second,color.third,isMarketResident=true))
            }
        }
    }

    private fun generateRoadsideParkedCars(): List<ParkedCarPlacement> {
        val list = mutableListOf<ParkedCarPlacement>()
        val types = listOf(
            TrafficVehicleType.SUV_LUXURY,
            TrafficVehicleType.SEDAN,
            TrafficVehicleType.PICKUP,
            TrafficVehicleType.HATCHBACK,
            TrafficVehicleType.TAXI_YEMEN,
            TrafficVehicleType.SPORTS_COUPE,
            TrafficVehicleType.MINIBUS
        )
        var d = 46f
        var idx = 0
        while (d < RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 60f) {
            val sample = RoadSplineNetwork.sampleAt(d)
            if (sample.isUrbanStreet && !sample.hasTunnel && !sample.hasBridge) {
                val nearSignal = RoadSplineNetwork.TRAFFIC_INTERSECTIONS.any { abs(it.distanceM - d) < 26f }
                if (!nearSignal) {
                    val side = if (idx % 2 == 0) 1 else -1
                    val lat = side * (sample.widthM * 0.5f + 0.15f)
                    val tType = types[idx % types.size]
                    val color = if (tType == TrafficVehicleType.TAXI_YEMEN) {
                        Triple(0.96f, 0.76f, 0.08f)
                    } else {
                        carColors[(idx * 5 + 2) % carColors.size]
                    }
                    val heading = if (side > 0) sample.headingRad else sample.headingRad + PI.toFloat()
                    list.add(
                        ParkedCarPlacement(
                            distanceM = d,
                            lateralOffsetM = lat,
                            type = tType,
                            colorR = color.first,
                            colorG = color.second,
                            colorB = color.third,
                            worldX = sample.x + sample.rightX * lat,
                            worldY = sample.y,
                            worldZ = sample.z + sample.rightZ * lat,
                            headingRad = heading
                        )
                    )
                }
                d += 30f + (idx % 3) * 12f
            } else {
                d += 140f
            }
            idx++
        }
        return list
    }

    fun update(
        dt: Float,
        playerDistanceM: Float,
        playerLateralM: Float,
        playerSpeedMs: Float,
        nightFactor: Float,
        weather: WeatherPreset = WeatherPreset.CLEAR
    ) {
        elapsedSec += dt
        val cdIter = radarCooldowns.entries.iterator()
        while (cdIter.hasNext()) {
            val e = cdIter.next()
            e.setValue(e.value - dt)
            if (e.value <= 0f) cdIter.remove()
        }

        // Update closest Speed Radar ahead (within 180m)
        var closestRadar: RadarAlertInfo? = null
        var bestRadarAhead = 185f
        for (rad in RoadSplineNetwork.SPEED_RADARS) {
            val ahead = rad.distanceM - playerDistanceM
            if (ahead in -5f..bestRadarAhead) {
                bestRadarAhead = ahead
                closestRadar = RadarAlertInfo(rad.id, rad.nameAr, ahead.coerceAtLeast(0f), rad.speedLimitKmh)
            }
        }
        nearbyRadar = closestRadar

        // 1. Update Traffic Signals (26-second realistic cycle: 12s Green, 3s Yellow, 11s Red)
        var closestSignalAhead: NearbyTrafficSignalInfo? = null
        var bestAheadDist = 115f
        for (sig in trafficSignals) {
            val cyclePos = (elapsedSec + sig.def.cycleOffsetSec) % 26f
            when {
                cyclePos < 12f -> {
                    sig.phase = TrafficSignalPhase.GREEN
                    sig.secondsRemaining = (12f - cyclePos).toInt().coerceAtLeast(1)
                    sig.pedestriansCrossing = false
                }
                cyclePos < 15f -> {
                    sig.phase = TrafficSignalPhase.YELLOW
                    sig.secondsRemaining = (15f - cyclePos).toInt().coerceAtLeast(1)
                    sig.pedestriansCrossing = false
                }
                else -> {
                    sig.phase = TrafficSignalPhase.RED
                    sig.secondsRemaining = (26f - cyclePos).toInt().coerceAtLeast(1)
                    sig.pedestriansCrossing = cyclePos < 24.5f
                }
            }
            val ahead = sig.def.distanceM - playerDistanceM
            if (ahead in -4f..bestAheadDist) {
                bestAheadDist = ahead
                closestSignalAhead = NearbyTrafficSignalInfo(
                    id = sig.def.id,
                    nameAr = sig.def.nameAr,
                    distanceAheadM = ahead.coerceAtLeast(0f),
                    phase = sig.phase,
                    secondsRemaining = sig.secondsRemaining,
                    pedestriansCrossing = sig.pedestriansCrossing
                )
            }
        }
        nearbyTrafficSignal = closestSignalAhead

        // 2. Update Pedestrians (Sidewalk stroll + Crosswalk signal-obeying crossing)
        for (ped in pedestrians) {
            if (abs(ped.anchorDistanceM - playerDistanceM) > 260f) continue
            val sample = RoadSplineNetwork.sampleAt(ped.distanceM)
            val halfRoad = sample.widthM * 0.5f

            if (ped.isCrosswalkPedestrian) {
                val sig = trafficSignals.firstOrNull { it.def.id == ped.intersectionId }
                val clearanceTime = (halfRoad + 1.5f) / ped.walkSpeedMs.coerceAtLeast(.5f)
                val approach = (ped.distanceM - playerDistanceM) * kotlin.math.sign(playerSpeedMs)
                val playerVeryClose = abs(playerSpeedMs) > .8f &&
                    approach in -3f..(abs(playerSpeedMs) * clearanceTime + 4f)
                val trafficClose = trafficVehicles.any { vehicle ->
                    val gap = (ped.distanceM - vehicle.distanceM) * vehicle.direction
                    vehicle.speedMs > 1f && gap in -3f..(vehicle.speedMs * 1.4f + vehicle.speedMs * vehicle.speedMs / 12f + 4f)
                }
                val onRoad = abs(ped.lateralOffsetM) < halfRoad + 0.4f
                val canCross = (sig?.pedestriansCrossing == true) && !playerVeryClose && !trafficClose

                if (canCross || onRoad) {
                    ped.isMoving = true
                    ped.lateralOffsetM += ped.walkDir * ped.walkSpeedMs * dt
                    if ((ped.walkDir > 0 && ped.lateralOffsetM >= halfRoad + 1.45f) ||
                        (ped.walkDir < 0 && ped.lateralOffsetM <= -(halfRoad + 1.45f))
                    ) {
                        ped.lateralOffsetM = ped.lateralOffsetM.coerceIn(-(halfRoad + 1.45f), halfRoad + 1.45f)
                        ped.walkDir = -ped.walkDir
                        ped.isMoving = false
                    }
                    ped.headingRad = sample.headingRad + if (ped.walkDir > 0) (PI.toFloat() * 0.5f) else (-PI.toFloat() * 0.5f)
                } else {
                    ped.isMoving = false
                    ped.headingRad = sample.headingRad + if (ped.walkDir > 0) (PI.toFloat() * 0.5f) else (-PI.toFloat() * 0.5f)
                }
            } else {
                // Sidewalk resident walking back and forth along Yemeni street shops
                ped.isMoving = !ped.isMarketResident || ((elapsedSec + ped.id * 1.7f) % 14f) > 8f
                if (ped.isMoving) ped.distanceM += ped.walkDir * ped.walkSpeedMs * dt
                if (abs(ped.distanceM - ped.anchorDistanceM) > if (ped.isMarketResident) 8f else 36f) {
                    ped.walkDir = -ped.walkDir
                }
                ped.headingRad = if (ped.walkDir > 0) sample.headingRad else sample.headingRad + PI.toFloat()
            }

            if (ped.isMoving) {
                ped.walkPhaseRad = (ped.walkPhaseRad + ped.walkSpeedMs * 4.4f * dt) % (2f * PI.toFloat())
            }
            val pedSample = RoadSplineNetwork.sampleAt(ped.distanceM)
            if (ped.distanceM >= Ascent.START) ped.lateralOffsetM=ped.sideSign*(pedSample.widthM*.5f+.29f)
            val sidewalkLift = if (abs(ped.lateralOffsetM) > halfRoad && pedSample.isUrbanStreet) 0.18f else 0f
            ped.worldX = pedSample.x + pedSample.rightX * ped.lateralOffsetM
            ped.worldY = pedSample.y + sidewalkLift
            ped.worldZ = pedSample.z + pedSample.rightZ * ped.lateralOffsetM
        }

        // 3. Update Rule-Following AI Traffic Cars (including Emergency Police/Ambulance & Turn Signals)
        var maxSirenProx = 0f
        for (car in trafficVehicles) {
            val previousLaneOffset = car.laneOffsetM
            // Respawn far-away cars ahead/behind the player to keep every city street bustling
            if (Ascent.lower(car.distanceM) != Ascent.lower(playerDistanceM)) {
                val side=if (playerDistanceM+360f<=Ascent.upper(playerDistanceM)) 1 else -1
                car.distanceM=playerDistanceM+side*(38f+car.id*9f)
                car.laneOffsetM=car.direction*(if (playerDistanceM>=Ascent.START) 2.1f else 2.75f)
                car.targetLaneOffsetM=car.laneOffsetM
                car.incidentSeconds=0f
            }
            val gapToCamera = car.distanceM - playerDistanceM
            val lower = Ascent.lower(playerDistanceM)
            val upper = Ascent.upper(playerDistanceM)
            if (gapToCamera !in -390f..390f || car.distanceM <= lower+15f || car.distanceM >= upper-15f) {
                // Use distinct slots outside the car draw distance. At the stage ends
                // recycle departing traffic instead of queueing on the last gate.
                val ahead = when {
                    playerDistanceM < lower+405f -> true
                    playerDistanceM > upper-405f -> false
                    else -> car.direction < 0
                }
                val side = if (ahead) 1f else -1f
                val lane = car.direction * (if (lower == Ascent.START) 2.1f else 2.75f)
                for (slot in 0..16) {
                    val d = playerDistanceM + side * (223f + 9.5f * ((car.id/2 + slot) % 17))
                    if (trafficVehicles.none { it.id!=car.id && it.direction==car.direction && abs(it.distanceM-d)<8f }) {
                        car.distanceM=d
                        break
                    }
                }
                car.laneOffsetM=lane
                car.targetLaneOffsetM=lane
                car.incidentSeconds=0f
            }

            if (car.type == TrafficVehicleType.POLICE || car.type == TrafficVehicleType.AMBULANCE) {
                val distAbs = abs(car.distanceM - playerDistanceM)
                if (distAbs < 95f) {
                    maxSirenProx = maxOf(maxSirenProx, (1f - distAbs / 95f))
                }
            }

            val sample = RoadSplineNetwork.sampleAt(car.distanceM)
            val isEmergency = car.type == TrafficVehicleType.POLICE || car.type == TrafficVehicleType.AMBULANCE
            var targetSpeed = car.baseSpeedMs * if (sample.isUrbanStreet && !isEmergency) 0.78f else 1.0f

            val visibilityFactor = when (weather) {
                WeatherPreset.HEAVY_RAIN, WeatherPreset.SANDSTORM -> 0.58f
                WeatherPreset.MOUNTAIN_FOG -> 0.65f
                WeatherPreset.LIGHT_RAIN -> 0.82f
                else -> 1f
            }
            targetSpeed *= visibilityFactor
            val lookAhead = RoadSplineNetwork.sampleAt(car.distanceM + car.direction * (9f + car.speedMs * 1.35f))
            val bend = maxOf(abs(sample.curvatureRadPerM), abs(lookAhead.curvatureRadPerM))
            val curveLimit = kotlin.math.sqrt(3.5f * visibilityFactor / bend.coerceAtLeast(.003f))
            targetSpeed = minOf(targetSpeed, curveLimit)

            // Dynamic AI Lane Changing with Blinking Turn Signals on Modern 4-Lane Boulevards & Roundabouts
            val nearRoundabout = RoadSplineNetwork.ROUNDABOUTS.any { abs(it.distanceM - car.distanceM) < 22f }
            if (nearRoundabout) {
                car.targetLaneOffsetM = car.direction * 6.4f
                car.turnSignalDir = car.direction
            } else {
                car.laneChangeTimerSec -= dt
                if (car.laneChangeTimerSec <= 0f) {
                    car.laneChangeTimerSec = 7.5f + ((car.id * 17 + elapsedSec.toInt()) % 8)
                    car.targetLaneOffsetM = if (sample.isModernBoulevard) {
                        val outer = abs(car.targetLaneOffsetM) < 3.4f
                        car.direction * (if (outer) 4.45f else 2.25f)
                    } else {
                        car.direction * 2.75f
                    }
                }
                val laneDelta = car.targetLaneOffsetM - car.laneOffsetM
                car.turnSignalDir = when {
                    abs(laneDelta) > 0.25f -> if (laneDelta * car.direction > 0f) 1 else -1
                    else -> 0
                }
            }
            if (playerDistanceM >= Ascent.START) {
                car.targetLaneOffsetM=car.direction*2.1f
                car.turnSignalDir=0
                targetSpeed=minOf(targetSpeed, 14f)
            }
            // A target lane must be clear ahead AND behind before merging.
            val unsafeMerge = trafficVehicles.any { other ->
                other.id != car.id && other.direction == car.direction &&
                abs(other.laneOffsetM - car.targetLaneOffsetM) < 1.9f &&
                abs(other.distanceM - car.distanceM) < 8f + maxOf(other.speedMs, car.speedMs) * 1.2f
            } || (abs(playerLateralM - car.targetLaneOffsetM) < 2f && abs(playerDistanceM - car.distanceM) < 20f)
            if (unsafeMerge) car.targetLaneOffsetM = car.laneOffsetM
            car.laneOffsetM += (car.targetLaneOffsetM - car.laneOffsetM).coerceIn(-2.2f * dt, 2.2f * dt)

            // Rule A: Stop cleanly at RED or YELLOW traffic signals before the crosswalk (Emergency may cruise cautiously)
            if (!isEmergency) {
                for (sig in trafficSignals) {
                    val distToStopLine = (sig.def.distanceM - car.distanceM) * car.direction - 4.8f
                    if (distToStopLine in -1.5f..36f) {
                        if (sig.phase == TrafficSignalPhase.RED || (sig.phase == TrafficSignalPhase.YELLOW && distToStopLine > 7f)) {
                            targetSpeed = if (distToStopLine <= 2.2f) 0f else minOf(targetSpeed, distToStopLine * 0.42f)
                        }
                    }
                }
            }

            // Rule B: Yield to any pedestrian currently on the road ahead
            for (ped in pedestrians) {
                if (ped.isCrosswalkPedestrian && abs(ped.lateralOffsetM) < sample.widthM * 0.5f + 0.2f) {
                    val ahead = (ped.distanceM - car.distanceM) * car.direction
                    if (ahead in -1f..(6f + car.speedMs * .8f + car.speedMs * car.speedMs / (13f * visibilityFactor))) {
                        targetSpeed = 0f
                        break
                    }
                }
            }

            // Rule C: Maintain safe following distance from other AI cars in same lane
            for (other in trafficVehicles) {
                if (other.id == car.id || other.direction != car.direction) continue
                if (abs(other.laneOffsetM - car.laneOffsetM) > 1.8f) continue
                val gap = (other.distanceM - car.distanceM) * car.direction
                val closing = (car.speedMs - other.speedMs).coerceAtLeast(0f)
                val margin = 7f + car.speedMs * 1.35f / visibilityFactor + closing * closing / (12f * visibilityFactor)
                if (gap in 0f..margin) {
                    val safeLimit = minOf((gap - 7f).coerceAtLeast(0f) * .85f,
                        (other.speedMs + (gap - margin) * .45f).coerceAtLeast(0f))
                    targetSpeed = minOf(targetSpeed, safeLimit)
                }
            }

            // Rule D: Yield cleanly to player vehicle if player is ahead in the same lane
            val sameLaneAsPlayer = abs(playerLateralM - car.laneOffsetM) < 2.15f
            if (sameLaneAsPlayer) {
                val gapToPlayer = (playerDistanceM - car.distanceM) * car.direction
                if (gapToPlayer in 2f..26f) {
                    val playerDirSpeed = maxOf(0f, playerSpeedMs * car.direction)
                    targetSpeed = if (gapToPlayer < 12f) 0f else minOf(targetSpeed, playerDirSpeed * 0.9f)
                }
            }

            if (car.incidentSeconds > 0f) {
                car.incidentSeconds = (car.incidentSeconds - dt).coerceAtLeast(0f)
                car.turnSignalDir = 0
                car.targetLaneOffsetM = car.laneOffsetM
                targetSpeed = 0f
            }
            // Smooth acceleration, braking & realistic suspension pitch/roll/steering yaw physics
            val prevSpeed = car.speedMs
            val prevLat = previousLaneOffset
            val rate = if (targetSpeed < car.speedMs) 9.5f else 4.6f
            car.speedMs += (targetSpeed - car.speedMs).coerceIn(-rate * dt, rate * dt)
            car.speedMs = car.speedMs.coerceAtLeast(0f)
            val accelMs2 = (car.speedMs - prevSpeed) / dt.coerceAtLeast(0.005f)
            car.braking = (targetSpeed < prevSpeed - 0.8f) || car.speedMs < 0.4f
            car.headlightsOn = isEmergency || nightFactor > 0.32f || sample.hasTunnel || visibilityFactor < 0.85f

            car.distanceM = (car.distanceM + car.direction * car.speedMs * dt)
                .coerceIn(Ascent.lower(playerDistanceM)+15f, Ascent.upper(playerDistanceM)-15f)
            car.wheelSpinRad = (car.wheelSpinRad + (car.speedMs / 0.38f) * dt) % (2f * PI.toFloat())

            val updatedSample = RoadSplineNetwork.sampleAt(car.distanceM)
            val latVel = (car.laneOffsetM - prevLat) / dt.coerceAtLeast(0.005f)
            val laneYawRad = if (car.speedMs > 1.5f) {
                (latVel / car.speedMs).coerceIn(-0.22f, 0.22f) * car.direction
            } else 0f

            // Visible front-wheel steering angle into curves & lane changes
            val curveSteer = (updatedSample.curvatureRadPerM * 26f * car.direction).coerceIn(-0.42f, 0.42f)
            val targetSteer = (curveSteer + laneYawRad * 1.4f).coerceIn(-0.48f, 0.48f)
            car.steerAngleRad += (targetSteer - car.steerAngleRad) * (dt * 9f).coerceAtMost(1f)

            // Realistic chassis lean (body roll) in turns + brake nose-dive (body pitch) + organic road bob
            val targetRoll = ((updatedSample.curvatureRadPerM * car.speedMs * car.speedMs * 2.2f + latVel * 1.4f) * car.direction)
                .coerceIn(-4.2f, 4.2f)
            val targetPitch = (-accelMs2 * 0.38f).coerceIn(-2.8f, 3.4f)
            car.bodyRollDeg += (targetRoll - car.bodyRollDeg) * (dt * 7.5f).coerceAtMost(1f)
            car.bodyPitchDeg += (targetPitch - car.bodyPitchDeg) * (dt * 8.0f).coerceAtMost(1f)
            car.suspensionBobM = sin(elapsedSec * 5.2f + car.id * 1.7f) * (0.012f + (car.speedMs / 18f) * 0.018f)

            car.worldX = updatedSample.x + updatedSample.rightX * car.laneOffsetM
            car.worldY = updatedSample.y + car.suspensionBobM
            car.worldZ = updatedSample.z + updatedSample.rightZ * car.laneOffsetM
            car.headingRad = (if (car.direction > 0) updatedSample.headingRad else updatedSample.headingRad + PI.toFloat()) + laneYawRad
        }
        emergencySirenProximity = maxSirenProx
    }

    fun checkSpeedRadarViolation(prevDistM: Float, newDistM: Float, speedKmh: Float): SpeedRadarDef? {
        for (rad in RoadSplineNetwork.SPEED_RADARS) {
            if (radarCooldowns.containsKey(rad.id)) continue
            val crossed = (prevDistM < rad.distanceM && newDistM >= rad.distanceM) ||
                (prevDistM > rad.distanceM && newDistM <= rad.distanceM)
            if (crossed && speedKmh > rad.speedLimitKmh + 8f) {
                radarCooldowns[rad.id] = 18f
                return rad
            }
        }
        return null
    }

    fun captureNearby(distance: Float) = WorldTrafficFrame(
        trafficVehicles.filter { abs(it.distanceM - distance) < 320f }.map { it.copy() },
        pedestrians.filter { abs(it.distanceM - distance) < 180f }.map { it.copy() },
        trafficSignals.map { it.copy() })

    fun showRecorded(frame: WorldTrafficFrame) {
        trafficVehicles.clear()
        trafficVehicles.addAll(frame.cars)
        pedestrians.clear()
        pedestrians.addAll(frame.people)
        for ((signal, saved) in trafficSignals.zip(frame.signals)) {
            signal.phase = saved.phase
            signal.secondsRemaining = saved.secondsRemaining
            signal.pedestriansCrossing = saved.pedestriansCrossing
        }
    }

    fun checkPlayerTrafficCollision(playerDistM: Float, playerLatM: Float, playerSpeedMs: Float): Float {
        for (car in trafficVehicles) {
            val dDiff = abs(car.distanceM - playerDistM)
            val lDiff = abs(car.laneOffsetM - playerLatM)
            val carHalfLen = if (car.type == TrafficVehicleType.TRUCK) 3.4f else 2.5f
            if (dDiff < carHalfLen + 1.8f && lDiff < 1.95f) {
                val rel = abs(playerSpeedMs - car.speedMs * car.direction)
                if (rel > 2.0f && car.incidentSeconds <= 0f) {
                    car.incidentSeconds = (rel * .18f).coerceIn(1.5f, 6f)
                    car.speedMs = 0f
                    return rel
                }
            }
        }
        return 0f
    }

    fun didRunRedLight(prevDistM: Float, newDistM: Float, speedMs: Float): Boolean {
        if (speedMs < 3.5f) return false
        for (sig in trafficSignals) {
            if (sig.phase == TrafficSignalPhase.RED && prevDistM < sig.def.distanceM && newDistM >= sig.def.distanceM) {
                return true
            }
        }
        return false
    }

    companion object {
        fun formatWorldTime(rawHours: Float): String {
            val h = ((rawHours % 24f) + 24f) % 24f
            val hh = floor(h).toInt()
            val mm = floor((h - hh) * 60f).toInt()
            return "%02d:%02d".format(hh, mm)
        }

        fun hoursToPreset(rawHours: Float): TimeOfDayPreset {
            val h = ((rawHours % 24f) + 24f) % 24f
            return when {
                h in 4.8f..5.9f -> TimeOfDayPreset.DAWN
                h in 5.9f..7.2f -> TimeOfDayPreset.SUNRISE
                h in 7.2f..11.2f -> TimeOfDayPreset.MORNING
                h in 11.2f..14.5f -> TimeOfDayPreset.NOON
                h in 14.5f..17.2f -> TimeOfDayPreset.AFTERNOON
                h in 17.2f..19.3f -> TimeOfDayPreset.SUNSET
                else -> TimeOfDayPreset.NIGHT
            }
        }

        fun sampleAtmosphere(rawHours: Float, weather: WeatherPreset): AtmosphereSnapshot {
            val h = ((rawHours % 24f) + 24f) % 24f
            val sunAngle = ((h - 6f) / 12f) * PI.toFloat()
            val sunY = sin(sunAngle).coerceIn(-0.4f, 0.98f)
            val sunX = cos(sunAngle) * 0.72f
            val sunZ = 0.48f

            val dayFactor = ((sunY + 0.12f) / 0.55f).coerceIn(0f, 1f)
            val sunsetFactor = (1f - abs(sunY - 0.08f) * 3.8f).coerceIn(0f, 1f)
            val nightFactor = (1f - dayFactor).coerceIn(0f, 1f)

            var skyR = lerp(0.03f, 0.36f, dayFactor) + sunsetFactor * 0.42f
            var skyG = lerp(0.05f, 0.62f, dayFactor) + sunsetFactor * 0.14f
            var skyB = lerp(0.11f, 0.92f, dayFactor) - sunsetFactor * 0.28f

            var horR = lerp(0.06f, 0.72f, dayFactor) + sunsetFactor * 0.25f
            var horG = lerp(0.09f, 0.80f, dayFactor) + sunsetFactor * 0.06f
            var horB = lerp(0.16f, 0.92f, dayFactor) - sunsetFactor * 0.35f

            var fogDensity = 0.0022f
            var sunIntensity = lerp(0.28f, 1.15f, dayFactor)

            when (weather) {
                WeatherPreset.CLOUDY -> {
                    skyR *= 0.80f; skyG *= 0.82f; skyB *= 0.86f
                    fogDensity = 0.0038f
                    sunIntensity *= 0.75f
                }
                WeatherPreset.LIGHT_RAIN -> {
                    skyR = lerp(skyR, 0.34f, 0.55f); skyG = lerp(skyG, 0.40f, 0.55f); skyB = lerp(skyB, 0.48f, 0.55f)
                    fogDensity = 0.0055f
                    sunIntensity *= 0.62f
                }
                WeatherPreset.HEAVY_RAIN -> {
                    skyR = lerp(skyR, 0.20f, 0.7f); skyG = lerp(skyG, 0.25f, 0.7f); skyB = lerp(skyB, 0.32f, 0.7f)
                    fogDensity = 0.0085f
                    sunIntensity *= 0.45f
                }
                WeatherPreset.MOUNTAIN_FOG -> {
                    skyR = lerp(skyR, 0.68f, 0.65f); skyG = lerp(skyG, 0.72f, 0.65f); skyB = lerp(skyB, 0.76f, 0.65f)
                    horR = skyR; horG = skyG; horB = skyB
                    fogDensity = 0.0135f
                    sunIntensity *= 0.55f
                }
                WeatherPreset.SANDSTORM -> {
                    skyR = lerp(skyR, 0.76f, 0.78f); skyG = lerp(skyG, 0.56f, 0.78f); skyB = lerp(skyB, 0.32f, 0.78f)
                    horR = 0.78f; horG = 0.58f; horB = 0.34f
                    fogDensity = 0.0145f
                    sunIntensity *= 0.58f
                }
                WeatherPreset.CLEAR -> Unit
            }

            return AtmosphereSnapshot(
                skyR = skyR.coerceIn(0.02f, 0.96f),
                skyG = skyG.coerceIn(0.04f, 0.96f),
                skyB = skyB.coerceIn(0.09f, 0.98f),
                horizonR = horR.coerceIn(0.04f, 0.96f),
                horizonG = horG.coerceIn(0.06f, 0.96f),
                horizonB = horB.coerceIn(0.12f, 0.96f),
                sunR = (1.0f).coerceIn(0f, 1f),
                sunG = (lerp(0.68f, 0.96f, dayFactor) - sunsetFactor * 0.2f).coerceIn(0.45f, 1f),
                sunB = (lerp(0.85f, 0.88f, dayFactor) - sunsetFactor * 0.45f).coerceIn(0.28f, 1f),
                sunIntensity = sunIntensity,
                ambientIntensity = lerp(0.32f, 0.56f, dayFactor),
                nightFactor = nightFactor,
                fogDensity = fogDensity,
                sunDirX = sunX,
                sunDirY = maxOf(0.18f, sunY),
                sunDirZ = sunZ
            )
        }

        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    }
}
