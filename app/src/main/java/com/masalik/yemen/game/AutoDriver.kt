package com.masalik.yemen.game

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class AutoDriveStyle(
    val labelAr: String,
    val townKmh: Float,
    val openKmh: Float,
    /** Wide modern boulevards inside cities. */
    val boulevardKmh: Float = townKmh,
    /** Highland and escarpment roads. */
    val mountainKmh: Float = openKmh,
    /** Comfortable cornering acceleration, m/s^2 (higher = faster through bends). */
    val lateralAccel: Float = 1.8f,
    /** Throttle cap, so spirited styles can accelerate with purpose. */
    val throttleCap: Float = .62f
) {
    SCENIC("جولة هادئة", 24f, 40f),
    TOURING("سفر", 34f, 58f),
    MOUNTAIN("طريق جبلي", 20f, 32f),
    /** Picks the speed from the street type: slow in lanes, brisk on boulevards, fast on open roads. */
    AUTO("تلقائي حسب الشارع", 42f, 92f, boulevardKmh = 62f, mountainKmh = 54f, lateralAccel = 2.7f, throttleCap = .85f),
    FAST("سريع", 52f, 112f, boulevardKmh = 76f, mountainKmh = 66f, lateralAccel = 3.2f, throttleCap = .95f)
}

enum class AutoDriveStatus(val labelAr: String) {
    CRUISING("يتبع المسار"),
    RECOVERING("يعود إلى المسار بأمان"),
    FOLLOWING("يراعي المركبة الأمامية"),
    HOLDING("يثبّت السيارة"),
    WAITING("ينتظر عند الإشارة أو المعبر"),
    BLOCKED("المسار غير متاح · تولَّ القيادة"),
    ARRIVING("الوصول إلى الوجهة")
}

internal data class AutoDriveCommand(val pedals: ControlInputs, val status: AutoDriveStatus)

internal class AutoDriver {
    fun canEngage(car: VehiclePhysicsEngine): Boolean =
        car.fuelLiters > .01f && car.posX.isFinite() && car.posZ.isFinite() &&
        car.headingRad.isFinite() && car.forwardSpeedMs.isFinite() &&
        car.distanceAlongRoadM.isFinite() && car.lateralOffsetM.isFinite()

    private var mergeTarget: MapPoint? = null
    private var mergeGoal: MapPoint? = null
    private var mergePath: List<MapPoint> = emptyList()
    private var reverseAnchor: MapPoint? = null
    private var reverseSteer = 0f
    private var brakingAfterReverse = false
    private var recoveryProbeTicks = 0
    private var recoveryRetryTicks = 0
    fun reset() { mergeTarget = null; mergeGoal = null; mergePath=emptyList(); reverseAnchor=null; brakingAfterReverse=false; recoveryProbeTicks=0; recoveryRetryTicks=0 }

    fun step(car: VehiclePhysicsEngine, world: LivingWorldSimulation, style: AutoDriveStyle,
             route: DriverRoute? = null, stopAtGoal: Boolean = true): AutoDriveCommand {
        fun command(input: ControlInputs, status: AutoDriveStatus,
                    gear: AutomaticShifterState = AutomaticShifterState.D) =
            AutoDriveCommand(input.copy(automated=true,automatedGear=gear),status)
        if (!canEngage(car)) return command(ControlInputs(brake=.9f),AutoDriveStatus.BLOCKED)
        if (route?.reachable == false) return command(ControlInputs(brake=.88f),AutoDriveStatus.BLOCKED)
        // Check the full rear corridor against moving traffic and crossing pedestrians.
        fun rearClear(here: MapPoint, rear: MapPoint): Boolean {
            val radius = car.spec.bodyWidthM * .5f
            if (!TerrainDriving.clearSegment(here, rear, radius)) return false
            val minD = minOf(here.d, rear.d) - car.spec.bodyLengthM - 2f
            val maxD = maxOf(here.d, rear.d) + car.spec.bodyLengthM + 2f
            val minL = minOf(here.l, rear.l) - radius - 1.5f
            val maxL = maxOf(here.l, rear.l) + radius + 1.5f
            return world.trafficVehicles.none { it.distanceM in minD..maxD && it.laneOffsetM in minL..maxL } &&
                world.pedestrians.none { it.visible && it.distanceM in minD..maxD && it.lateralOffsetM in minL..maxL }
        }
        if (brakingAfterReverse) {
            if (abs(car.forwardSpeedMs)>.15f) return command(ControlInputs(brake=.9f),AutoDriveStatus.RECOVERING,AutomaticShifterState.R)
            brakingAfterReverse=false
        }
        reverseAnchor?.let { anchor ->
            val here=MapPoint(car.distanceAlongRoadM,car.lateralOffsetM)
            val h=car.headingOffsetFromRoadRad
            val rear=MapPoint(here.d-cos(h)*3f,here.l-sin(h)*3f)
            if (anchor.distance(here)>4f || !rearClear(here,rear)) {
                reverseAnchor=null
                brakingAfterReverse=true
                return command(ControlInputs(brake=.9f),AutoDriveStatus.RECOVERING,AutomaticShifterState.R)
            }
            if (car.forwardSpeedMs>.15f) return command(ControlInputs(brake=.9f),AutoDriveStatus.RECOVERING)
            return command(ControlInputs(throttle=if(car.forwardSpeedMs > -2f) .35f else 0f,
                brake=if(car.forwardSpeedMs < -2.6f) .4f else 0f,steer=reverseSteer),
                AutoDriveStatus.RECOVERING,AutomaticShifterState.R)
        }
        if (car.forwardSpeedMs < -.08f) {
            return command(ControlInputs(brake = .85f), AutoDriveStatus.HOLDING)
        }
        val distance = car.distanceAlongRoadM
        val sample = RoadSplineNetwork.sampleAt(distance)
        val speed = car.forwardSpeedMs.coerceAtLeast(0f)
        val lookAhead = (6f + speed * .66f).coerceIn(6f, 30f)
        val here = MapPoint(distance,car.lateralOffsetM)
        val guide = route?.guide(here,lookAhead)
        // Aim further along the lane when approaching from the shoulder. A target
        // immediately abeam makes the vehicle cross the lane almost sideways.
        val laneError = abs(here.l - laneAt(distance))
        val mergeLead = (laneError - 3.4f).coerceIn(0f, 32f)
        val laneDistance = (distance + lookAhead + mergeLead)
            .coerceAtMost(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 18f)
        val preferred = guide?.aim ?: MapPoint(laneDistance, laneAt(laneDistance))
        val offRoad = !TerrainDriving.isOnRoad(distance,car.lateralOffsetM)
        val offLane = guide?.let { it.error > 5f } ?: (abs(car.lateralOffsetM-laneAt(distance)) > 3.4f)
        val needsRecovery = offRoad || offLane || (route == null && abs(car.headingOffsetFromRoadRad) > 1.05f)
        val radius = car.spec.bodyWidthM*.45f
        val aim = if (needsRecovery) {
            // Preserve the detour around a row of buildings until each corner
            // has been reached, instead of recalculating a greedy heading every tick.
            while (mergePath.size>1 && here.distance(mergePath.first())<3f) mergePath=mergePath.drop(1)
            if (mergePath.isNotEmpty()) mergeTarget=mergePath.first()
            val old = mergeTarget
            val goal = mergeGoal
            recoveryProbeTicks++
            val recheck = recoveryProbeTicks>=20
            if (recheck) recoveryProbeTicks=0
            val nearOld=old?.let { here.distance(it) } ?: Float.POSITIVE_INFINITY
            recoveryRetryTicks = (recoveryRetryTicks - 1).coerceAtLeast(0)
            if (recoveryRetryTicks == 0 && (old == null || goal == null || (mergePath.size<=1 && nearOld in .75f..lookAhead) ||
                (nearOld < .75f && recheck) ||
                goal.distance(preferred) > 35f || (recheck && !TerrainDriving.clearSegment(here,old,radius)))) {
                mergePath = TerrainDriving.recoveryPath(here,preferred,radius)
                mergeTarget = mergePath.firstOrNull()
                mergeGoal = preferred
                // A blocked/short detour can require a costly search. Re-evaluate
                // at most four times per second instead of on every physics tick.
                recoveryRetryTicks = 15
            }
            mergeTarget ?: preferred
        } else {
            mergeTarget=null; mergeGoal=null; mergePath=emptyList(); recoveryRetryTicks=0
            preferred
        }
        val lead = RoadSplineNetwork.sampleAt(aim.d)
        val lane = aim.l
        val dx = lead.x + lead.rightX * lane - car.posX
        val dz = lead.z + lead.rightZ * lane - car.posZ
        val carHeading = car.headingRad
        val side = dx * cos(carHeading) - dz * sin(carHeading)
        val forward = dx*sin(carHeading)+dz*cos(carHeading)
        // A pure-pursuit target behind the car needs a controlled turn instead of
        // disengagement. Select a stable turn direction even at exactly 180 degrees.
        val turnError = kotlin.math.atan2(side,forward)
        val steeringLimit = car.steeringLimitRad(speed * 3.6f).coerceAtLeast(.05f)
        val steerAngle = atan(2f * car.spec.wheelbaseM * side / (dx * dx + dz * dz).coerceAtLeast(1f))
        val steering = if (forward < 0f) {
            if (abs(side) < .08f) 1f else if (turnError > 0f) 1f else -1f
        } else (steerAngle / steeringLimit).coerceIn(-1f, 1f)
        if (needsRecovery || forward < 0f) {
            val h=car.headingOffsetFromRoadRad
            val nose=MapPoint(here.d+cos(h)*5f,here.l+sin(h)*5f)
            val rear=MapPoint(here.d-cos(h)*5f,here.l-sin(h)*5f)
            if (!TerrainDriving.clearSegment(here,nose,radius) &&
                rearClear(here,rear)) {
                reverseAnchor=here
                reverseSteer=-steering
                return command(ControlInputs(brake=.9f),AutoDriveStatus.RECOVERING)
            }
        }
        // No safe waypoint: stop instead of accelerating toward solid scenery.
        if (needsRecovery && here.distance(aim) < .75f) {
            return command(ControlInputs(brake=.95f),AutoDriveStatus.BLOCKED)
        }
        val direction = if (cos(car.headingOffsetFromRoadRad) >= 0f) 1f else -1f

        val grip = when (TerrainDriving.surfaceAt(distance,car.lateralOffsetM,car.weather)) {
            SurfaceType.ASPHALT -> 1f
            SurfaceType.DIRT, SurfaceType.GRAVEL, SurfaceType.ROCK -> .76f
            SurfaceType.SAND, SurfaceType.MUD -> .52f
        } * when (car.weather) {
            WeatherPreset.HEAVY_RAIN, WeatherPreset.SANDSTORM -> .66f
            WeatherPreset.LIGHT_RAIN, WeatherPreset.MOUNTAIN_FOG -> .79f
            else -> 1f
        }
        val turn = maxOf(abs(sample.curvatureRadPerM), abs(lead.curvatureRadPerM), .001f)
        fun roadKmh(road: RoadSample): Float = when {
            road.isModernBoulevard -> style.boulevardKmh
            road.isUrbanStreet -> style.townKmh
            road.regionId == RegionId.TAIZ_HIGHLANDS || road.regionId == RegionId.IBB_GREEN_PEAKS ||
                road.regionId == RegionId.WADI_RAYHAN || road.regionId == RegionId.NAQIL_SAHAB ||
                road.regionId == RegionId.SANAA_HIGHLANDS -> style.mountainKmh
            else -> style.openKmh
        } * when (road.surface) {
            SurfaceType.ASPHALT -> 1f
            SurfaceType.DIRT, SurfaceType.GRAVEL -> .88f
            SurfaceType.ROCK -> .8f
            SurfaceType.SAND, SurfaceType.MUD -> .78f
        }
        fun roadTargetMs(road: RoadSample, curvature: Float): Float = minOf(
            roadKmh(road) / 3.6f * sqrt(grip),
            sqrt(style.lateralAccel * grip / maxOf(abs(curvature), .001f))
        )
        var target = roadTargetMs(sample, turn).let { minOf(it, roadTargetMs(lead, turn)) }
        if (needsRecovery || guide?.tight == true || abs(turnError) > .45f) target=minOf(target,if (offRoad) 3.4f else 2.6f)
        if (sample.gradePct*direction < -3.5f) target *= .78f
        val brakeRate = (1.6f + grip) * car.brakeEffectiveness
        val halfLength = car.spec.bodyLengthM * .5f
        var status = if (needsRecovery || forward < 0f) AutoDriveStatus.RECOVERING else AutoDriveStatus.CRUISING
        fun limit(gap: Float, leadSpeed: Float, reason: AutoDriveStatus) {
            val room = gap.coerceAtLeast(0f)
            // Solve for speed given both stopping distance and a time gap before braking.
            val headway = if (reason == AutoDriveStatus.FOLLOWING) 1.6f else .55f
            val reaction = brakeRate * headway
            val permitted = (sqrt(reaction * reaction + 2f * brakeRate * room + leadSpeed * leadSpeed) - reaction)
                .coerceAtLeast(0f)
            if (permitted <= target) {
                target = permitted
                status = reason
            }
        }

        // Look down the road for slower sections (bends, town entrances, rough surface)
        // and start easing off early enough to arrive at their speed.
        if (!needsRecovery && direction > 0f && speed > 4f) {
            val comfortDecel = minOf(brakeRate, 3.2f) * .8f
            val horizon = (speed * speed / (2f * comfortDecel) + 20f).coerceAtMost(220f)
            var ahead = 12f
            while (ahead <= horizon) {
                val d = (distance + ahead).coerceAtMost(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 5f)
                val road = RoadSplineNetwork.sampleAt(d)
                val vAhead = roadTargetMs(road, road.curvatureRadPerM)
                val allowed = sqrt(vAhead * vAhead + 2f * comfortDecel * ahead)
                if (allowed < target) target = allowed
                ahead += 12f
            }
        }
        if (guide != null && stopAtGoal) {
            limit(guide.remaining-.55f,0f,AutoDriveStatus.ARRIVING)
            if (route!!.goal.distance(MapPoint(distance,car.lateralOffsetM)) < 1.1f)
                return command(ControlInputs(brake=.9f),AutoDriveStatus.ARRIVING)
        } else if (guide == null && !needsRecovery)
            limit(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 28f - distance, 0f, AutoDriveStatus.ARRIVING)
        for (signal in world.trafficSignals) {
            val gap = (signal.def.distanceM - distance)*direction
            val crosses = world.pedestrians.any { it.visible && it.intersectionId==signal.def.id && it.activity==CitizenActivity.CROSSING }
            if (abs(car.lateralOffsetM)<sample.widthM*.55f && gap in 0f..85f && (signal.phase != TrafficSignalPhase.GREEN || crosses)) {
                limit(gap - halfLength - 3f, 0f, AutoDriveStatus.WAITING)
            }
        }
        for (pedestrian in world.pedestrians) {
            val gap = (pedestrian.distanceM - distance)*direction
            if (pedestrian.visible && pedestrian.isCrosswalkPedestrian && gap in -1f..50f &&
                abs(pedestrian.lateralOffsetM - (if (guide != null) lane else laneAt(pedestrian.distanceM))) < 2.4f) {
                limit(gap - halfLength - 3f, 0f, AutoDriveStatus.WAITING)
            }
            // The car may be following a side-street or recovering in a market.
            // Account for all people in its swept heading corridor, not only zebra crossings.
            if(pedestrian.visible && (needsRecovery || guide!=null) && abs(pedestrian.distanceM-distance)<40f) {
                val h=car.headingOffsetFromRoadRad
                val d=pedestrian.distanceM-distance;val l=pedestrian.lateralOffsetM-here.l
                val along=d*cos(h)+l*sin(h);val sideGap=abs(-d*sin(h)+l*cos(h))
                if(along in 0f..28f && sideGap<radius+.65f) limit(along-halfLength-2.4f,0f,AutoDriveStatus.WAITING)
            }
        }
        for (other in world.trafficVehicles) {
            if (needsRecovery && abs(car.lateralOffsetM-lane)>2.5f && abs(other.laneOffsetM-lane)<2.2f &&
                abs(other.distanceM-aim.d)< maxOf(10f,other.speedMs*1.6f)) {
                limit(0f,0f,AutoDriveStatus.WAITING)
            }
            val gap = (other.distanceM - distance)*direction
            if (gap in 0f..75f && abs(other.laneOffsetM - (if (guide != null) lane else laneAt(other.distanceM))) < 2f) {
                limit(gap - halfLength - 5.5f, (other.speedMs * other.direction * direction).coerceAtLeast(0f),
                    AutoDriveStatus.FOLLOWING)
            }
        }

        val error = target - speed
        val inputs = if (target < .18f && speed < .45f) {
            ControlInputs(brake = .75f, steer = steering)
        } else {
            ControlInputs(
                throttle = if (needsRecovery && target > .5f && speed < 1f)
                    (error * .30f + .15f).coerceIn(0f,.85f)
                    else (error * .24f).coerceIn(0f,style.throttleCap),
                brake = ((-error - .18f) * .33f).coerceIn(0f, .90f),
                steer = steering
            )
        }
        return command(inputs, status)
    }

    private fun laneAt(distance: Float): Float {
        for (junction in RoadSplineNetwork.ROUNDABOUTS) {
            val weight = ((22f - abs(distance - junction.distanceM)) / 12f).coerceIn(0f, 1f)
            if (weight > 0f) return 2.65f + 2.1f * weight
        }
        return 2.65f
    }
}
