package com.masalik.yemen.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sign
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

/** Matches the dimensions of the rendered traffic vehicles. */
internal data class TrafficFootprint(val length:Float,val width:Float,val height:Float)
private val TRAFFIC_FOOTPRINTS= arrayOf(
    TrafficFootprint(4.55f,1.84f,1.55f),TrafficFootprint(4.48f,1.96f,1.35f),
    TrafficFootprint(4.98f,2.02f,2.03f),TrafficFootprint(4.50f,1.82f,1.57f),
    TrafficFootprint(5.08f,1.92f,1.91f),TrafficFootprint(3.92f,1.78f,1.60f),
    TrafficFootprint(5.40f,2f,2.42f),TrafficFootprint(6.35f,2.24f,3.12f),
    TrafficFootprint(4.68f,1.88f,1.64f),TrafficFootprint(5.55f,2.04f,2.54f))
internal fun TrafficVehicleType.footprint():TrafficFootprint = TRAFFIC_FOOTPRINTS[ordinal]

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
    var stopTargetIdx: Int = -1,
    var stopDwellSec: Float = 0f,
    var stopCooldownSec: Float = 0f,
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var worldZ: Float = 0f,
    var headingRad: Float = 0f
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
    val isMarketResident: Boolean = false,
    val market: MarketStand? = null,
    var activity: CitizenActivity = CitizenActivity.WALKING,
    var visible: Boolean = true,
    var minibusStopIdx: Int = -1,
    var boardingOfId: Int = -1,
    var alightingFromStopIdx: Int = -1,
    var hiddenUntilSec: Float = -1f,
    var crossingCycle: Int = -1,
    var activityPhaseRad: Float = 0f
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

/** A curbside spot where passengers wait for a passing minibus. */
data class MinibusStop(val station: Float, val side: Int)

// A free-roaming goat on a rural roadside shoulder: drifts a few metres
// around its anchor, nibbling. Yemeni mountain and valley roads are full of
// small herds; they stay off the tarmac.
data class GoatAgent(
    val id: Int,
    val anchorStation: Float,
    var distanceM: Float,
    val sideSign: Int,
    val baseLateralM: Float,
    var lateralOffsetM: Float,
    var headingRad: Float,
    var phase: Float,
    val colorIdx: Int,
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var worldZ: Float = 0f
)

class LivingWorldSimulation {

    /** Test-only: freeze a staged minibus boarding scene for smoke captures. */
    var minibusStopHoldForTest = false

    val minibusStops: List<MinibusStop> by lazy {
        val list = mutableListOf<MinibusStop>()
        var d = 300f
        var idx = 0
        while (d < RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 300f) {
            val smp = RoadSplineNetwork.sampleAt(d)
            if (smp.isUrbanStreet && !smp.hasTunnel && !smp.hasBridge &&
                RoadSplineNetwork.TRAFFIC_INTERSECTIONS.none { abs(it.distanceM - d) < 40f } &&
                parkedCars.none { abs(it.distanceM - d) < 7f }
            ) {
                list.add(MinibusStop(d, if (idx % 2 == 0) 1 else -1))
                d += 620f + (idx % 3) * 130f
                idx++
            } else d += 120f
        }
        list
    }

    // Goat herds on rural shoulders, roughly every 700 m outside the towns.
    val goats: List<GoatAgent> by lazy {
        val list = mutableListOf<GoatAgent>()
        var d = 420f
        var herdIdx = 0
        var gid = 0
        while (d < RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 400f) {
            val smp = RoadSplineNetwork.sampleAt(d)
            if (!smp.isUrbanStreet && !smp.hasTunnel && !smp.hasBridge &&
                RoadSplineNetwork.TRAFFIC_INTERSECTIONS.none { abs(it.distanceM - d) < 200f }
            ) {
                val side = if (herdIdx % 2 == 0) 1 else -1
                val halfRoad = smp.widthM * 0.5f
                val herdSize = 3 + herdIdx % 3
                for (g in 0 until herdSize) {
                    val anchor = d + g * 2.3f - herdSize * 1.1f
                    val lat = halfRoad + 1.4f + (g % 3) * 0.9f
                    list.add(GoatAgent(
                        id = gid,
                        anchorStation = anchor,
                        distanceM = anchor,
                        sideSign = side,
                        baseLateralM = lat,
                        lateralOffsetM = lat,
                        headingRad = smp.headingRad + side * 1.2f,
                        phase = gid * 1.31f,
                        colorIdx = (gid * 7 + g) % 4
                    ))
                    gid++
                }
                herdIdx++
                d += 660f + (herdIdx % 3) * 140f
            } else d += 150f
        }
        list
    }

    // Rebuilt by atomic swap (never mutated in place) so the GL thread can iterate safely.
    @Volatile var trafficVehicles: List<TrafficVehicleAgent> = emptyList(); private set
    @Volatile var pedestrians: List<PedestrianAgent> = emptyList(); private set
    var deliveryActive = false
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
    var hourOfDay: Float = 9f
        private set
    private var density = TrafficDensity.NORMAL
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
        val nextVehicles = mutableListOf<TrafficVehicleAgent>()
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
        for (i in 0 until density.vehicleCount) {
            val dir = if (i % 2 == 0) 1 else -1
            val dist = TrafficFlow.spawnStation(centerDistanceM, if (i%4<2) 1 else -1,
                trafficVehicles.filter { it.direction==dir }.map { it.distanceM }, 38f) ?: continue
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
            nextVehicles.add(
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
        trafficVehicles = nextVehicles
    }

    fun configureTraffic(newDensity: TrafficDensity, centerDistanceM: Float) {
        if (density==newDensity) return
        density=newDensity
        spawnInitialTraffic(centerDistanceM)
    }

    /** Rebuild traffic only when the player explicitly loads a city/journey. */
    fun recenterTraffic(centerDistanceM: Float,newDensity: TrafficDensity) {
        density=newDensity
        spawnInitialTraffic(centerDistanceM)
    }

    private fun spawnCityPedestrians() {
        val nextPedestrians = mutableListOf<PedestrianAgent>()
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
                nextPedestrians.add(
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

        // 1b. Zebra-crossing walkers on the Taiz main street (no signal: they wait for a gap in traffic).
        for ((zi, zebra) in TaizBoulevard.zebras.withIndex()) for (k in 0..1) {
            val side = if (k == 0) -1 else 1
            val sample = RoadSplineNetwork.sampleAt(zebra.d)
            val acc = accents[(zi * 2 + k) % accents.size]
            nextPedestrians.add(
                PedestrianAgent(
                    id = nextId++, anchorDistanceM = zebra.d,
                    distanceM = zebra.d + (if (k == 0) -0.7f else 0.7f),
                    lateralOffsetM = side * (sample.widthM * 0.5f + 1.35f),
                    isCrosswalkPedestrian = true, intersectionId = "zebra_taiz_$zi",
                    sideSign = side, walkDir = -side, walkSpeedMs = 1.35f,
                    style = styles[(zi + k + 1) % styles.size],
                    accentR = acc.first, accentG = acc.second, accentB = acc.third,
                    walkPhaseRad = zi * 1.7f + k
                )
            )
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
                nextPedestrians.add(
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
        // Vendors have a consistent physical stall; customers walk along the adjacent aisle.
        for (stand in CityLife.stands) for (vendor in listOf(true,false)) {
            val id = nextId++
            val lane = if (vendor) stand.vendorLane else stand.customerLane
            if (TerrainDriving.blocked(stand.station,lane,.3f)) continue
            val style = styles[(stand.seed+if(vendor) 0 else 1)%styles.size]
            val acc = accents[stand.seed%accents.size]
            nextPedestrians.add(PedestrianAgent(id,stand.station,stand.station,lane,false,null,-1,
                1,1.1f,style,acc.first,acc.second,acc.third,isMarketResident=true,market=stand,
                activity=if(vendor) CitizenActivity.SELLING else CitizenActivity.SHOPPING))
        }

        // 4. Passengers waiting at minibus stops; a dwelling minibus picks them up.
        for ((si, stopDef) in minibusStops.withIndex()) {
            val smp = RoadSplineNetwork.sampleAt(stopDef.station)
            for (k in 0..1) {
                val acc = accents[(si + k * 2) % accents.size]
                nextPedestrians.add(PedestrianAgent(
                    id = nextId++, anchorDistanceM = stopDef.station,
                    distanceM = stopDef.station + (k - 0.5f) * 2.2f,
                    lateralOffsetM = stopDef.side * (smp.widthM * 0.5f + 1.70f),
                    isCrosswalkPedestrian = false, intersectionId = null,
                    sideSign = stopDef.side, walkDir = -stopDef.side, walkSpeedMs = 1.25f,
                    style = styles[(si + k) % styles.size],
                    accentR = acc.first, accentG = acc.second, accentB = acc.third,
                    isMoving = false, activity = CitizenActivity.WAITING,
                    minibusStopIdx = si, walkPhaseRad = si * 0.8f + k))
            }
        }
        pedestrians = nextPedestrians
    }

    private fun generateRoadsideParkedCars(): List<ParkedCarPlacement> {
        val list = mutableListOf<ParkedCarPlacement>()
        val types = listOf(
            TrafficVehicleType.SUV_LUXURY,
            TrafficVehicleType.SEDAN,
            TrafficVehicleType.PICKUP,
            TrafficVehicleType.HATCHBACK,
            TrafficVehicleType.TAXI_YEMEN,
            TrafficVehicleType.PICKUP,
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

    private fun waitingAtStop(idx: Int) =
        pedestrians.count { it.minibusStopIdx == idx && it.visible && it.boardingOfId < 0 }

    // A van that just pulled over lets a passenger or two out first: they step
    // from the sliding door to the sidewalk while the boarders walk up.
    private fun alightAtStop(idx: Int, van: TrafficVehicleAgent) {
        val stopDef = minibusStops.getOrNull(idx) ?: return
        pedestrians.filter { it.minibusStopIdx == idx && !it.visible && it.boardingOfId < 0 }
            .take(1 + van.id % 2)
            .forEach { ped ->
                ped.visible = true
                ped.hiddenUntilSec = -1f
                ped.distanceM = van.distanceM
                ped.lateralOffsetM = van.laneOffsetM + stopDef.side * 1.05f
                ped.alightingFromStopIdx = idx
                ped.isMoving = true
                ped.activity = CitizenActivity.WALKING
            }
    }

    private fun beginBoardingAtStop(idx: Int, minibusId: Int) {
        pedestrians.filter { it.minibusStopIdx == idx && it.visible && it.boardingOfId < 0 && it.alightingFromStopIdx < 0 }
            .take(2).forEach { it.boardingOfId = minibusId }
    }

    /** Test-only: park the player behind the nearest stop and hold a minibus mid-boarding. */
    fun stageMinibusStopScene(playerDistanceM: Float): Float? {
        val vans = trafficVehicles.filter { it.type == TrafficVehicleType.MINIBUS }
        if (vans.isEmpty()) return null
        // Prefer stops with open sight lines: no parked car within 15 m to hide
        // the walkers from the chase camera.
        val rankedStops = minibusStops.indices.sortedWith(compareBy(
            { si -> parkedCars.any { pc -> abs(pc.distanceM - minibusStops[si].station) < 15f } },
            { si -> abs(minibusStops[si].station - playerDistanceM) }
        ))
        var si = rankedStops.first()
        var van = vans.first()
        var matched = false
        for (cand in rankedStops) {
            val v = vans.filter { it.direction == minibusStops[cand].side }
                .minByOrNull { abs(it.distanceM - minibusStops[cand].station) }
            if (v != null) { si = cand; van = v; matched = true; break }
        }
        if (!matched) {
            si = rankedStops.first()
            van = vans.minByOrNull { abs(it.distanceM - minibusStops[si].station) } ?: return null
        }
        val stopDef = minibusStops[si]
        van.distanceM = stopDef.station - van.direction * 1.2f
        van.speedMs = 0f
        van.stopTargetIdx = si
        van.stopDwellSec = 9999f
        beginBoardingAtStop(si, van.id)
        // One passenger steps off the van as well, so staged captures show
        // alighting as well as boarding.
        pedestrians.firstOrNull { it.minibusStopIdx == si && it.visible && it.boardingOfId < 0 && it.alightingFromStopIdx < 0 }
            ?.let { it.visible = false }
        alightAtStop(si, van)
        // Clear the stage: no other vehicle within 120 m, so nothing occludes the
        // van or queues into the parked player (which would topple the chase camera).
        trafficVehicles.filter { it.id != van.id && abs(it.distanceM - stopDef.station) < 120f }
            .forEach { it.distanceM += 240f }
        android.util.Log.i("MasalikMinibusStop", "staged stop=" + si + " station=" + stopDef.station.toInt() +
            " side=" + stopDef.side + " van=" + van.id + " dir=" + van.direction +
            " boarding=" + pedestrians.count { it.boardingOfId == van.id } +
            " waiting=" + waitingAtStop(si) + " stops=" + minibusStops.size)
        // Freeze the boarding passengers mid-way between the sidewalk and the door.
        val stopSample = RoadSplineNetwork.sampleAt(stopDef.station)
        // Stagger the frozen walkers: identical coordinates would stack the two
        // boarders into one blob, and a parked car can hide a lone figure.
        pedestrians.filter { it.boardingOfId == van.id }.forEachIndexed { i, ped ->
            ped.distanceM = stopDef.station - van.direction * (1.2f + i * 2.3f)
            ped.lateralOffsetM = stopDef.side * (stopSample.widthM * 0.5f - 0.55f)
            ped.headingRad = stopSample.headingRad - stopDef.side * (PI.toFloat() * 0.5f)
            ped.isMoving = true
            ped.activity = CitizenActivity.WALKING
        }
        pedestrians.filter { it.alightingFromStopIdx == si }.forEachIndexed { i, ped ->
            ped.distanceM = stopDef.station - van.direction * (4.6f + i * 1.8f)
            ped.lateralOffsetM = stopDef.side * (stopSample.widthM * 0.5f + 0.85f)
            ped.headingRad = stopSample.headingRad + stopDef.side * (PI.toFloat() * 0.5f)
            ped.isMoving = true
            ped.activity = CitizenActivity.WALKING
        }
        return stopDef.station
    }

    fun update(
        dt: Float,
        playerDistanceM: Float,
        playerLateralM: Float,
        playerSpeedMs: Float,
        nightFactor: Float,
        weather: WeatherPreset = WeatherPreset.CLEAR,
        worldHours: Float = if (nightFactor > .6f) 23f else 9f,
        playerLengthM:Float=4.92f, playerWidthM:Float=1.98f, playerHeadingOffset:Float=0f
    ) {
        val playerLongHalf=(abs(cos(playerHeadingOffset))*playerLengthM+abs(sin(playerHeadingOffset))*playerWidthM)*.5f
        val playerSideHalf=(abs(sin(playerHeadingOffset))*playerLengthM+abs(cos(playerHeadingOffset))*playerWidthM)*.5f
        val playerRoadSpeed=playerSpeedMs*cos(playerHeadingOffset)
        hourOfDay = CityLife.clock(worldHours)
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
        val nearbyPeople = pedestrians.filter { abs(it.anchorDistanceM-playerDistanceM)<=260f }
        for (ped in nearbyPeople) {
            val sample = RoadSplineNetwork.sampleAt(ped.distanceM)
            val halfRoad = sample.widthM * 0.5f

            if (ped.minibusStopIdx >= 0) {
                // Minibus-stop passenger: waits on the sidewalk, boards a dwelling minibus.
                val stopDef = minibusStops[ped.minibusStopIdx]
                if (!ped.visible) {
                    if (ped.hiddenUntilSec > 0f && elapsedSec >= ped.hiddenUntilSec) {
                        ped.distanceM = stopDef.station + (ped.id % 2 - 0.5f) * 2.2f
                        ped.lateralOffsetM = stopDef.side * (halfRoad + 1.70f)
                        ped.visible = true
                        ped.hiddenUntilSec = -1f
                        ped.activity = CitizenActivity.WAITING
                        ped.isMoving = false
                    }
                } else if (ped.alightingFromStopIdx >= 0) {
                    // Stepping off a dwelling minibus: walk from the door to the sidewalk.
                    val targetLat = stopDef.side * (halfRoad + 1.70f)
                    val dLat = targetLat - ped.lateralOffsetM
                    val step = ped.walkSpeedMs * dt
                    if (minibusStopHoldForTest) {
                        ped.isMoving = true
                    } else if (abs(dLat) > 0.15f) {
                        ped.isMoving = true
                        ped.activity = CitizenActivity.WALKING
                        ped.walkPhaseRad = (ped.walkPhaseRad + ped.walkSpeedMs * 4.4f * dt) % (2f * PI.toFloat())
                        ped.lateralOffsetM += sign(dLat) * minOf(abs(dLat), step)
                        ped.headingRad = sample.headingRad + if (dLat > 0f) (PI.toFloat() * 0.5f) else (-PI.toFloat() * 0.5f)
                    } else {
                        ped.alightingFromStopIdx = -1
                        ped.isMoving = false
                        ped.activity = CitizenActivity.WAITING
                    }
                } else if (ped.boardingOfId >= 0) {
                    val van = trafficVehicles.firstOrNull { it.id == ped.boardingOfId }
                    if (van == null || van.stopDwellSec <= 0f || abs(van.distanceM - stopDef.station) > 12f) {
                        ped.boardingOfId = -1
                    } else if (!minibusStopHoldForTest) {
                        val doorLat = van.laneOffsetM + stopDef.side * 1.05f
                        val dLat = doorLat - ped.lateralOffsetM
                        val dLon = van.distanceM - ped.distanceM
                        val step = ped.walkSpeedMs * dt
                        ped.isMoving = true
                        ped.activity = CitizenActivity.WALKING
                        ped.walkPhaseRad = (ped.walkPhaseRad + ped.walkSpeedMs * 4.4f * dt) % (2f * PI.toFloat())
                        if (abs(dLat) > 0.45f) {
                            ped.lateralOffsetM += sign(dLat) * minOf(abs(dLat), step)
                            ped.headingRad = sample.headingRad + if (dLat > 0f) (PI.toFloat() * 0.5f) else (-PI.toFloat() * 0.5f)
                        } else if (abs(dLon) > 0.55f) {
                            ped.distanceM += sign(dLon) * minOf(abs(dLon), step)
                            ped.headingRad = sample.headingRad + if (dLon > 0f) 0f else PI.toFloat()
                        } else {
                            // Reached the door: hop in, and come back to the stop later.
                            ped.visible = false
                            ped.isMoving = false
                            ped.boardingOfId = -1
                            ped.hiddenUntilSec = elapsedSec + 28f + (ped.id % 5) * 6f
                        }
                    }
                } else {
                    ped.isMoving = false
                    ped.activity = CitizenActivity.WAITING
                    ped.headingRad = sample.headingRad - stopDef.side * (PI.toFloat() * 0.5f)
                }
            } else if (ped.isCrosswalkPedestrian) {
                val sig = trafficSignals.firstOrNull { it.def.id == ped.intersectionId }
                val playerVeryClose = abs(ped.distanceM - playerDistanceM) < 9f && abs(playerSpeedMs) > 4f
                val onRoad = abs(ped.lateralOffsetM) < halfRoad + 1.40f && ped.crossingCycle>=0
                val zebra = ped.intersectionId?.startsWith("zebra_") == true
                val cycle = if (zebra) ((elapsedSec + ped.id * 5f) / 22f).toInt()
                    else ((elapsedSec+(sig?.def?.cycleOffsetSec ?: 0f))/26f).toInt()
                val trafficTooClose = trafficVehicles.any { abs(it.distanceM-ped.distanceM)<10f && it.speedMs>2f }
                // Complete a crossing even if the light changes. Start only once
                // per red phase, so pedestrians cannot reverse endlessly on the road.
                val canCross = (zebra || sig?.pedestriansCrossing == true) && cycle!=ped.crossingCycle && !playerVeryClose && !trafficTooClose
                ped.visible = true
                if (canCross && !onRoad) ped.crossingCycle=cycle

                if (canCross || onRoad) {
                    ped.isMoving = true
                    ped.activity = CitizenActivity.CROSSING
                    ped.lateralOffsetM += ped.walkDir * ped.walkSpeedMs * dt
                    if ((ped.walkDir > 0 && ped.lateralOffsetM >= halfRoad + 1.45f) ||
                        (ped.walkDir < 0 && ped.lateralOffsetM <= -(halfRoad + 1.45f))
                    ) {
                        ped.lateralOffsetM = ped.lateralOffsetM.coerceIn(-(halfRoad + 1.45f), halfRoad + 1.45f)
                        ped.walkDir = -ped.walkDir
                        ped.isMoving = false
                        ped.activity = CitizenActivity.WAITING
                    }
                    ped.headingRad = sample.headingRad + if (ped.walkDir > 0) (PI.toFloat() * 0.5f) else (-PI.toFloat() * 0.5f)
                } else {
                    ped.isMoving = false
                    ped.activity = CitizenActivity.WAITING
                    ped.headingRad = sample.headingRad + if (ped.walkDir > 0) (PI.toFloat() * 0.5f) else (-PI.toFloat() * 0.5f)
                }
            } else {
                val market = ped.market
                val vendor = market != null && ped.lateralOffsetM < market.lane
                val present=CityLife.present(ped.id,hourOfDay,density.residentFactor)
                ped.visible = if (market!=null) market.open(hourOfDay) && (vendor || present) else present
                val phase = (elapsedSec + ped.id*1.7f)%18f
                ped.activity = when {
                    !ped.visible -> CitizenActivity.RESTING
                    vendor -> CitizenActivity.SELLING
                    market!=null && phase<9f -> CitizenActivity.SHOPPING
                    market!=null || ped.isMarketResident && phase>9f -> CitizenActivity.CARRYING
                    ped.isMarketResident && phase<7f -> CitizenActivity.WAITING
                    else -> CitizenActivity.WALKING
                }
                ped.isMoving = ped.activity==CitizenActivity.WALKING || ped.activity==CitizenActivity.CARRYING
                if(ped.visible && abs(playerSpeedMs)>1.1f && abs(ped.distanceM-playerDistanceM)<8f && abs(ped.lateralOffsetM-playerLateralM)<1.8f) {
                    val refuge=ped.lateralOffsetM+ped.sideSign*.70f*dt
                    if(market==null && CityLife.clearSidewalk(ped.distanceM,refuge)) ped.lateralOffsetM=refuge
                    ped.activity=CitizenActivity.WAITING;ped.isMoving=false
                }
                val reach = if (market!=null || ped.isMarketResident) 8f else 36f
                if (ped.isMoving) {
                    val next = ped.distanceM+ped.walkDir*ped.walkSpeedMs*dt
                    val nextRoad = RoadSplineNetwork.sampleAt(next)
                    val nextLane = if(market!=null) market.customerLane else ped.sideSign*(nextRoad.widthM*.5f+1.55f+(ped.id%3)*.33f)
                    val occupied = nearbyPeople.any { other -> other.id!=ped.id && other.visible &&
                        abs(other.distanceM-next)<.68f && abs(other.lateralOffsetM-nextLane)<.55f } ||
                        trafficVehicles.any { abs(it.distanceM-next)<4f && abs(it.laneOffsetM-nextLane)<1.3f } ||
                        (abs(playerDistanceM-next)<4.5f && abs(playerLateralM-nextLane)<1.3f)
                    if (abs(next-ped.anchorDistanceM)>reach || !CityLife.clearSidewalk(next,nextLane) || occupied) {
                        ped.walkDir=-ped.walkDir
                        ped.isMoving=false
                    } else { ped.distanceM=next; ped.lateralOffsetM=nextLane }
                }
                ped.headingRad = if (vendor) sample.headingRad+PI.toFloat()*.5f else if(ped.activity==CitizenActivity.SHOPPING) sample.headingRad-PI.toFloat()*.5f else if (ped.walkDir > 0) sample.headingRad else sample.headingRad + PI.toFloat()
            }

            ped.activityPhaseRad = (elapsedSec * 2.1f + ped.id)%(2f*PI.toFloat())
            if (ped.isMoving) {
                ped.walkPhaseRad = (ped.walkPhaseRad + ped.walkSpeedMs * 4.4f * dt) % (2f * PI.toFloat())
            }
            val pedSample = RoadSplineNetwork.sampleAt(ped.distanceM)
            val sidewalkLift = if (abs(ped.lateralOffsetM) > halfRoad && pedSample.isUrbanStreet) 0.18f else 0f
            ped.worldX = pedSample.x + pedSample.rightX * ped.lateralOffsetM
            ped.worldY = pedSample.y + sidewalkLift
            ped.worldZ = pedSample.z + pedSample.rightZ * ped.lateralOffsetM
        }

        // 2b. Goats wander a small patch around their anchor, always on the shoulder.
        for (goat in goats) {
            goat.phase += dt * 0.45f
            goat.distanceM = goat.anchorStation + sin(goat.phase * 0.23f + goat.id * 1.7f) * 3.2f
            goat.lateralOffsetM = goat.sideSign * (goat.baseLateralM + sin(goat.phase * 0.7f + goat.id) * 0.8f)
            val gs = RoadSplineNetwork.sampleAt(goat.distanceM)
            goat.headingRad = gs.headingRad + goat.sideSign * 1.15f + sin(goat.phase * 0.5f) * 0.55f
            goat.worldX = gs.x + gs.rightX * goat.lateralOffsetM
            goat.worldY = gs.y
            goat.worldZ = gs.z + gs.rightZ * goat.lateralOffsetM
        }

        // 3. Update Rule-Following AI Traffic Cars (including Emergency Police/Ambulance & Turn Signals)
        var maxSirenProx = 0f
        for (car in trafficVehicles) {
            val previousLaneOffset = car.laneOffsetM
            // Respawn far-away cars ahead/behind the player to keep every city street bustling
            val deltaToPlayer = car.distanceM - playerDistanceM
            if (abs(deltaToPlayer)>480f || (car.distanceM<=15.1f && car.direction==-1) ||
                (car.distanceM>=RoadSplineNetwork.TOTAL_ROAD_LENGTH_M-15.1f && car.direction==1)) {
                TrafficFlow.spawnStation(playerDistanceM,if(deltaToPlayer>0f) -1 else 1,
                    trafficVehicles.filter { it.id!=car.id && it.direction==car.direction }.map { it.distanceM })?.let {
                    car.distanceM=it; car.speedMs=car.baseSpeedMs*.55f
                    car.laneOffsetM=car.direction*2.75f; car.targetLaneOffsetM=car.laneOffsetM
                }
            }

            if (car.type == TrafficVehicleType.POLICE || car.type == TrafficVehicleType.AMBULANCE) {
                val distAbs = abs(car.distanceM - playerDistanceM)
                if (distAbs < 95f) {
                    maxSirenProx = maxOf(maxSirenProx, (1f - distAbs / 95f))
                }
            }

            val sample = RoadSplineNetwork.sampleAt(car.distanceM)
            val useTerraces = car.id % 5 == 2 && car.distanceM in SabirRoad.start..SabirRoad.end
            val isEmergency = car.type == TrafficVehicleType.POLICE || car.type == TrafficVehicleType.AMBULANCE
            var targetSpeed = car.baseSpeedMs * if (sample.isUrbanStreet && !isEmergency) 0.78f else 1.0f

            val visibilityFactor = when (weather) {
                WeatherPreset.HEAVY_RAIN, WeatherPreset.SANDSTORM -> 0.58f
                WeatherPreset.MOUNTAIN_FOG -> 0.65f
                WeatherPreset.LIGHT_RAIN -> 0.82f
                else -> 1f
            }
            targetSpeed *= visibilityFactor
            val curveLimit = kotlin.math.sqrt(3.5f / abs(sample.curvatureRadPerM).coerceAtLeast(0.003f))
            targetSpeed = minOf(targetSpeed, curveLimit)

            // Dynamic AI Lane Changing with Blinking Turn Signals on Modern 4-Lane Boulevards & Roundabouts
            val nearRoundabout = RoadSplineNetwork.ROUNDABOUTS.any { abs(it.distanceM - car.distanceM) < 22f }
            if (useTerraces) {
                val offset=SabirRoad.offset(car.distanceM)
                car.targetLaneOffsetM=offset+car.direction*1.65f
                targetSpeed=minOf(targetSpeed,7.2f)
                car.turnSignalDir=if (abs(offset)<5f) -car.direction else 0
            } else if (nearRoundabout) {
                car.targetLaneOffsetM = car.direction * 6.4f
                car.turnSignalDir = car.direction
            } else {
                car.laneChangeTimerSec -= dt
                if (car.laneChangeTimerSec <= 0f) {
                    car.laneChangeTimerSec = 7.5f + ((car.id * 17 + elapsedSec.toInt()) % 8)
                    val slowerAhead=trafficVehicles.any { other -> other.id!=car.id && other.direction==car.direction &&
                        abs(other.laneOffsetM-car.laneOffsetM)<1.8f &&
                        (other.distanceM-car.distanceM)*car.direction in 8f..42f &&
                        other.speedMs+1.8f<car.speedMs }
                    car.targetLaneOffsetM = if (sample.isModernBoulevard) {
                        val outer = abs(car.laneOffsetM)>3.4f
                        val preferred = if (slowerAhead && outer) 2.25f else if (!slowerAhead) 4.45f else abs(car.laneOffsetM).coerceIn(2.25f,4.45f)
                        car.direction*preferred
                    } else car.direction*2.75f
                }
                val laneDelta = car.targetLaneOffsetM - car.laneOffsetM
                car.turnSignalDir = when {
                    abs(laneDelta) > 0.25f -> if (laneDelta * car.direction > 0f) 1 else -1
                    else -> 0
                }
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
            if (abs(car.laneOffsetM)<sample.widthM*.5f+1f) {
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
                if (ped.visible && ped.isCrosswalkPedestrian && abs(car.laneOffsetM) < sample.widthM * .5f && abs(ped.lateralOffsetM) < sample.widthM * 0.5f + 0.2f) {
                    val ahead = (ped.distanceM - car.distanceM) * car.direction
                    if (ahead in 2f..22f) {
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
                if (gap in 1f..65f) {
                    val wet=weather==WeatherPreset.HEAVY_RAIN || weather==WeatherPreset.LIGHT_RAIN || weather==WeatherPreset.MOUNTAIN_FOG
                    targetSpeed = minOf(targetSpeed, TrafficFlow.safeSpeed(gap,other.speedMs,car.speedMs,wet))
                }
            }

            // Rule D: Yield cleanly to player vehicle if player is ahead in the same lane
            val footprint=car.type.footprint()
            val sameLaneAsPlayer = abs(playerLateralM - car.laneOffsetM) < playerSideHalf+footprint.width*.5f+.20f
            if (sameLaneAsPlayer) {
                val gapToPlayer = (playerDistanceM - car.distanceM) * car.direction
                if (gapToPlayer in 2f..26f) {
                    val playerDirSpeed = maxOf(0f, playerRoadSpeed * car.direction)
                    targetSpeed = minOf(targetSpeed, TrafficFlow.safeSpeed(gapToPlayer,playerDirSpeed,car.speedMs,false))
                }
            }

            // Rule E: minibuses pull over at curbside stops to collect waiting passengers.
            if (car.type == TrafficVehicleType.MINIBUS) {
                car.stopCooldownSec = (car.stopCooldownSec - dt).coerceAtLeast(0f)
                if (car.stopDwellSec > 0f) {
                    targetSpeed = 0f
                    if (!minibusStopHoldForTest) car.stopDwellSec -= dt
                    if (car.stopTargetIdx >= 0) beginBoardingAtStop(car.stopTargetIdx, car.id)
                    if (car.stopDwellSec <= 0f) {
                        car.stopDwellSec = 0f
                        car.stopTargetIdx = -1
                        car.stopCooldownSec = 45f + (car.id % 30)
                    }
                } else if (sample.isUrbanStreet) {
                    if (car.stopTargetIdx < 0 && car.stopCooldownSec <= 0f) {
                        for ((si, stopDef) in minibusStops.withIndex()) {
                            if (stopDef.side != car.direction) continue
                            val aheadM = (stopDef.station - car.distanceM) * car.direction
                            if (aheadM in 45f..120f && waitingAtStop(si) > 0) { car.stopTargetIdx = si; break }
                        }
                    }
                    if (car.stopTargetIdx >= 0) {
                        val stopDef = minibusStops[car.stopTargetIdx]
                        val distToStop = (stopDef.station - car.distanceM) * car.direction
                        when {
                            distToStop < -8f || distToStop > 140f -> car.stopTargetIdx = -1
                            distToStop <= 2.4f -> {
                                targetSpeed = 0f
                                if (car.speedMs < 0.35f) {
                                    car.stopDwellSec = if (minibusStopHoldForTest) 9999f else 4.5f + (car.id % 3)
                                    alightAtStop(car.stopTargetIdx, car)
                                    beginBoardingAtStop(car.stopTargetIdx, car.id)
                                }
                            }
                            else -> targetSpeed = minOf(targetSpeed, distToStop * 0.32f)
                        }
                    }
                }
            }

            // Smooth acceleration, braking & realistic suspension pitch/roll/steering yaw physics
            val prevSpeed = car.speedMs
            val prevLat = previousLaneOffset
            val rate = if (targetSpeed < car.speedMs) 9.5f else 4.6f
            car.speedMs += (targetSpeed - car.speedMs).coerceIn(-rate * dt, rate * dt)
            car.speedMs = car.speedMs.coerceAtLeast(0f)
            var advance=car.speedMs*dt
            if(sameLaneAsPlayer) advance=TrafficFlow.clearAdvance(advance,(playerDistanceM-car.distanceM)*car.direction,
                playerLongHalf+footprint.length*.5f+.85f)
            for(other in trafficVehicles) {
                if(other.id==car.id || abs(other.laneOffsetM-car.laneOffsetM)>(other.type.footprint().width+footprint.width)*.5f+.12f) continue
                advance=TrafficFlow.clearAdvance(advance,(other.distanceM-car.distanceM)*car.direction,
                    (other.type.footprint().length+footprint.length)*.5f+.65f)
            }
            car.speedMs=minOf(car.speedMs,advance/dt.coerceAtLeast(.001f))
            val accelMs2 = (car.speedMs - prevSpeed) / dt.coerceAtLeast(0.005f)
            car.braking = (targetSpeed < prevSpeed - 0.8f) || car.speedMs < 0.4f
            car.headlightsOn = isEmergency || nightFactor > 0.32f || sample.hasTunnel || visibilityFactor < 0.85f

            car.distanceM = (car.distanceM + car.direction * car.speedMs * dt)
                .coerceIn(15f, RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 15f)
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

            // Recycle cars that drifted out of the living bubble so the streets
            // around the player stay populated instead of emptying after a
            // minute. The fresh station sits beyond the 210 m draw cull
            // (spawnStation's 235 m minimum), so nothing pops into view;
            // same-direction cars re-enter behind the player, oncoming cars
            // ahead of them, which keeps a steady flow past the camera.
            if (abs(car.distanceM - playerDistanceM) > 480f) {
                val occupied = trafficVehicles.filter { it.id != car.id && it.direction == car.direction }.map { it.distanceM }
                val fresh = TrafficFlow.spawnStation(playerDistanceM, if (car.direction > 0) -1 else 1, occupied)
                if (fresh != null) {
                    car.distanceM = fresh
                    car.speedMs = 0f
                    car.braking = false
                }
            }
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
        trafficVehicles = frame.cars.toList()
        pedestrians = frame.people.toList()
        for ((signal, saved) in trafficSignals.zip(frame.signals)) {
            signal.phase = saved.phase
            signal.secondsRemaining = saved.secondsRemaining
            signal.pedestriansCrossing = saved.pedestriansCrossing
        }
    }

    fun trafficOccupies(d:Float,l:Float,longHalf:Float,sideHalf:Float):Boolean = trafficVehicles.any { car ->
        val shape=car.type.footprint()
        abs(d-car.distanceM)<longHalf+shape.length*.5f && abs(l-car.laneOffsetM)<sideHalf+shape.width*.5f
    }

    /** Camera obstruction, in oriented world coordinates, without hiding traffic actors. */
    fun cameraObstructed(x:Float,y:Float,z:Float,centerD:Float):Boolean {
        fun intersects(cx:Float,cy:Float,cz:Float,heading:Float,type:TrafficVehicleType):Boolean {
            val shape=type.footprint();val dx=x-cx;val dz=z-cz
            return y in (cy-.2f)..(cy+shape.height+.2f) &&
                abs(dx*sin(heading)+dz*cos(heading))<shape.length*.5f+.2f &&
                abs(dx*cos(heading)-dz*sin(heading))<shape.width*.5f+.2f
        }
        return trafficVehicles.any { abs(it.distanceM-centerD)<26f && intersects(it.worldX,it.worldY,it.worldZ,it.headingRad,it.type) } ||
            parkedCars.any { abs(it.distanceM-centerD)<26f && intersects(it.worldX,it.worldY,it.worldZ,it.headingRad,it.type) }
    }

    fun checkPlayerTrafficCollision(playerDistM: Float, playerLatM: Float, playerSpeedMs: Float,
                                    longHalf:Float=2.46f,sideHalf:Float=.99f): Float {
        for (car in trafficVehicles) {
            val dDiff = abs(car.distanceM - playerDistM)
            val lDiff = abs(car.laneOffsetM - playerLatM)
            val shape=car.type.footprint()
            if (dDiff < shape.length*.5f+longHalf && lDiff < shape.width*.5f+sideHalf) {
                val rel = abs(playerSpeedMs - car.speedMs * car.direction)
                if (rel > 2.0f) {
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
