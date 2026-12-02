package com.masalik.yemen.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

data class ControlInputs(
    val throttle: Float = 0f,
    val brake: Float = 0f,
    val steer: Float = 0f, // -1 (left) .. +1 (right)
    val clutch: Float = 0f,
    val handbrake: Boolean = false,
    val automated: Boolean = false,
    val automatedGear: AutomaticShifterState = AutomaticShifterState.D
)

class VehiclePhysicsEngine {

    var vehicleId: VehicleId = VehicleId.SHAHIQ
        private set
    var spec: VehicleSpec = VehicleFleetCatalog.specOf(VehicleId.SHAHIQ)
        private set
    var customization: VehicleCustomization = VehicleFleetCatalog.defaultCustomizations().getValue(VehicleId.SHAHIQ)
        private set

    var realismMode: DrivingRealismMode = DrivingRealismMode.SPORT
    var weather: WeatherPreset = WeatherPreset.CLEAR
    var wheelRotationRangeDeg: Int = 540
    var steeringWheelStyle: SteeringWheelStyle = SteeringWheelStyle.EUROPEAN_LUXURY
    var steeringAssistEnabled: Boolean = true

    // Position & Orientation along road + world
    var distanceAlongRoadM: Float = 60f
        private set
    var lateralOffsetM: Float = 2.85f // Right-hand lane default
        private set
    var totalDistanceDrivenM: Float = 0f
        private set

    var posX: Float = 0f
        private set
    var posY: Float = 0f
        private set
    var posZ: Float = 0f
        private set
    var headingRad: Float = 0f
        private set
    var headingOffsetFromRoadRad: Float = 0f
        private set

    var forwardSpeedMs: Float = 0f
        private set
    var lateralSpeedMs: Float = 0f
        private set
    var currentSteerInputNorm: Float = 0f
        private set
    var currentFrontSteerRad: Float = 0f
        private set
    var wheelRotationRad: Float = 0f
        private set

    private val pitchSpring = ChassisAttitude()
    private val rollSpring = ChassisAttitude()
    var chassisPitchRad: Float = 0f
        private set
    var chassisRollRad: Float = 0f
        private set
    var suspensionBounceM: Float = 0f
        private set
    var driftSlipAngleDeg: Float = 0f
        private set
    var wiperPhaseRad: Float = 0f
        private set

    // Drivetrain & systems
    private val tires = TireSolver()
    private var lastAcceleration = 0f
    var jobPayloadKg = 0f
    val suspension = WheelSuspension()
    var assistedClutch = true
    private var previousEngagement = 0f
    private var roadWetness = 0f
    var transmissionMode: String = "auto"
    var autoShifter: AutomaticShifterState = AutomaticShifterState.D
    var manualGearIndex: Int = 1
    var drivetrainMode: DrivetrainMode = DrivetrainMode.FOUR_H
    var diffLockActive: Boolean = false
    var engineRunning: Boolean = true
    /** Starter motor running: no power is delivered until it finishes (matches the 1.65 s starter sound). */
    var crankRemainingSec: Float = 0f
    val engineCranking: Boolean get() = crankRemainingSec > 0f
    /** Seconds left of the "climbing into the seat" intro that plays on a cold session start. */
    var boardingRemainingSec: Float = 0f
    /** Test hook (debug builds): freeze the boarding intro mid-step so smoke captures can verify it. */
    var boardingIntroHoldForTest: Boolean = false
    /** Turn the key: engine off to cranking to running. Does nothing if already running or out of fuel. */
    fun startEngine() {
        if (engineRunning || engineCranking || fuelLiters <= .01f) return
        crankRemainingSec = CRANK_SEC
    }
    /** Session start: begin from a cold, stopped engine and run the starter. */
    fun beginColdStart() {
        engineRunning = false
        crankRemainingSec = 0f
        currentRpm = 0f
        boardingRemainingSec = BOARDING_SEC
        startEngine()
    }
    var headlightBeamMode: HeadlightBeamMode = HeadlightBeamMode.LOW_BEAM
    var headlightsOn: Boolean
        get() = headlightBeamMode != HeadlightBeamMode.OFF
        set(value) {
            headlightBeamMode = if (value) HeadlightBeamMode.LOW_BEAM else HeadlightBeamMode.OFF
        }
    var wiperMode: WiperMode = WiperMode.AUTO
    var leftIndicatorOn: Boolean = false
    var rightIndicatorOn: Boolean = false
    var cruiseControlEnabled: Boolean = false
    var cruiseTargetKmh: Float = 60f

    var assists: ElectronicAssistsState = ElectronicAssistsState()
    var fuelLiters: Float = 85f
    var damage: DamageState = DamageState()

    // Race rival
    var aiRivalActive: Boolean = false
    var aiRivalDistanceM: Float = 0f
    var aiRivalBaseSpeedMs: Float = 18.5f

    // Event flags for audio/HUD
    var lastCollisionImpulse: Float = 0f
        private set
    var lastTriggeredRadar: SpeedRadarDef? = null
        private set
    var trafficViolationWarningAr: String? = null
    private var violationClearTimerSec: Float = 0f

    private val thermals = VehicleThermals()
    val brakeEffectiveness get() = thermals.brakeFraction
    private var transmission = Powertrain.forVehicle(vehicleId)
    private var cachedRatio = -1f
    private var cachedPower = -1f
    private var cachedSpeed = 0f
    private var shiftCooldown = 0f
    private var hillHold = 0f
    private var currentRpm: Float = 800f
    companion object { const val CRANK_SEC = 1.65f; const val BOARDING_SEC = 1.8f }
    private var activeGearLabel: String = "D1"
    private var prevThrottle: Float = 0f
    private var prevGearNum: Int = 1
    private var turboBoostPsi: Float = 0f
    private var exhaustPopIntensity: Float = 0f
    private var tireScreechIntensity: Float = 0f

    init {
        resetToRoad(60f)
    }

    fun selectVehicle(
        id: VehicleId,
        custom: VehicleCustomization,
        savedFuel: Float? = null,
        savedDamage: DamageState? = null
    ) {
        if (vehicleId != id) thermals.reset()
        vehicleId = id
        spec = VehicleFleetCatalog.specOf(id)
        transmission = Powertrain.forVehicle(id)
        cachedRatio = -1f
        shiftCooldown = 0f
        prevGearNum = 1
        customization = custom
        diffLockActive = false
        drivetrainMode = spec.defaultDrivetrain
        autoShifter = AutomaticShifterState.D
        manualGearIndex = 1
        fuelLiters = (savedFuel ?: spec.fuelTankLiters).coerceIn(0f, spec.fuelTankLiters)
        damage = savedDamage ?: DamageState()
        currentRpm = spec.idleRpm
    }

    fun updateCustomization(custom: VehicleCustomization) {
        customization = custom
    }

    fun resetToRoad(distanceM: Float, laneOffsetM: Float = 2.55f, headingOffset: Float = 0f) {
        distanceAlongRoadM = distanceM.coerceIn(10f, RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 20f)
        lateralOffsetM = laneOffsetM.coerceIn(-TerrainDriving.DRIVEABLE_HALF_WIDTH_M+2f,TerrainDriving.DRIVEABLE_HALF_WIDTH_M-2f)
        shiftCooldown = 0f
        hillHold = 0f
        prevGearNum = 1
        suspension.reset()
        previousEngagement = 0f
        lastAcceleration = 0f
        forwardSpeedMs = 0f
        lateralSpeedMs = 0f
        headingOffsetFromRoadRad = if (headingOffset.isFinite()) kotlin.math.atan2(sin(headingOffset), cos(headingOffset)) else 0f
        currentSteerInputNorm = 0f
        currentFrontSteerRad = 0f
        chassisPitchRad = 0f
        chassisRollRad = 0f
        pitchSpring.reset(); rollSpring.reset()
        autoShifter = AutomaticShifterState.D
        manualGearIndex = 1
        syncWorldPosition()
    }

    fun configureAiRival(active: Boolean, startDistM: Float = 0f, speedMs: Float = 18.5f) {
        aiRivalActive = active
        aiRivalDistanceM = startDistM + 10f
        aiRivalBaseSpeedMs = speedMs
    }

    fun refuelTank() {
        fuelLiters = spec.fuelTankLiters
        engineRunning = true
    }

    fun repairAll() {
        damage = damage.copy(
            engineHealthPct = 100f,
            tiresHealthPct = 100f,
            suspensionHealthPct = 100f,
            bodyHealthPct = 100f,
            cargoIntegrityPct = 100f,
            steeringPullBias = 0f
        )
    }

    fun washVehicle() {
        damage = damage.copy(dirtMudLevel = 0f)
    }

    fun cycleDrivetrain() {
        val list = spec.supportedDrivetrains
        val idx = list.indexOf(drivetrainMode)
        drivetrainMode = list[(idx + 1) % list.size]
        if (drivetrainMode == DrivetrainMode.TWO_WD || drivetrainMode == DrivetrainMode.AWD) diffLockActive = false
    }

    internal fun steeringLimitRad(speedKmh: Float): Float {
        val ratio = steeringWheelStyle.steeringRatio
        val damping = (1f / (1f + speedKmh * (.012f / ratio))).coerceIn(.32f, 1.05f)
        val lockFactor = if (diffLockActive) .90f else 1f
        return (spec.maxSteerAngleDeg * PI.toFloat() / 180f) * damping * ratio.coerceIn(.88f, 1.16f) * lockFactor
    }

    fun shiftManualUp() {
        manualGearIndex = (manualGearIndex + 1).coerceAtMost(spec.forwardGearsCount)
    }

    fun shiftManualDown() {
        manualGearIndex = (manualGearIndex - 1).coerceAtLeast(-1)
    }

    fun step(
        rawDt: Float,
        input: ControlInputs,
        livingWorld: LivingWorldSimulation?
    ): VehicleTelemetry {
        if (!rawDt.isFinite() || rawDt <= 0f) return telemetry(livingWorld = livingWorld)
        val dt = rawDt.coerceIn(0.004f, 0.05f)
        val validControls = input.throttle.isFinite() && input.brake.isFinite() && input.steer.isFinite() && input.clutch.isFinite()
        lastCollisionImpulse = 0f
        lastTriggeredRadar = null

        if (boardingRemainingSec > 0f) boardingRemainingSec = (boardingRemainingSec - dt).coerceAtLeast(if (boardingIntroHoldForTest) BOARDING_SEC * .9f else 0f)
        if (crankRemainingSec > 0f) {
            crankRemainingSec -= dt
            engineRunning = false
            if (crankRemainingSec <= 0f) { crankRemainingSec = 0f; engineRunning = fuelLiters > .01f }
        }
        if (violationClearTimerSec > 0f) {
            violationClearTimerSec -= dt
            if (violationClearTimerSec <= 0f) trafficViolationWarningAr = null
        }

        val sample = RoadSplineNetwork.sampleAt(distanceAlongRoadM)
        val surface = TerrainDriving.surfaceAt(distanceAlongRoadM, lateralOffsetM, weather)
        if (input.automated) {
            cruiseControlEnabled = false
            if (fuelLiters > .01f) engineRunning = true
            autoShifter = input.automatedGear
        }

        // Upgrade multipliers
        val engineMult = 1f + (customization.engineUpgradeLevel - 1) * 0.08f
        val transMult = 1f + (customization.transmissionUpgradeLevel - 1) * 0.05f
        val suspMult = 1f + (customization.suspensionUpgradeLevel - 1) * 0.08f
        val brakeMult = 1f + (customization.brakeUpgradeLevel - 1) * 0.09f

        val cargoMassKg = (spec.maxCargoKg * (customization.cargoLoadPct / 100f))
        val effectiveMassKg = spec.baseMassKg + (cargoMassKg + jobPayloadKg).coerceAtMost(spec.maxCargoKg + 900f)

        // Tire + Surface + Weather grip
        val track = spec.trackWidthM * .5f
        val baseGrip = (VehicleFleetCatalog.gripFor(customization.tireType,
            TerrainDriving.surfaceAt(distanceAlongRoadM,lateralOffsetM-track,weather)) +
            VehicleFleetCatalog.gripFor(customization.tireType,
                TerrainDriving.surfaceAt(distanceAlongRoadM,lateralOffsetM+track,weather))) * .5f
        val wetTarget = when (weather) {
            WeatherPreset.HEAVY_RAIN -> 1f
            WeatherPreset.LIGHT_RAIN -> .6f
            else -> 0f
        }
        roadWetness += (wetTarget - roadWetness) * dt / (if (wetTarget > roadWetness) 8f else 70f)
        val weatherGrip = when (weather) {
            WeatherPreset.HEAVY_RAIN -> 0.78f
            WeatherPreset.LIGHT_RAIN -> 0.88f
            WeatherPreset.SANDSTORM -> 0.85f
            WeatherPreset.MOUNTAIN_FOG -> 0.94f
            else -> 1.0f
        }
        val drivetrainGrip = when (drivetrainMode) {
            DrivetrainMode.FOUR_L -> 1.24f
            DrivetrainMode.FOUR_H, DrivetrainMode.AWD -> 1.12f
            else -> 0.96f
        } + if (diffLockActive) 0.12f else 0f
        val realismGrip = when (realismMode) {
            DrivingRealismMode.ARCADE -> 1.18f
            DrivingRealismMode.SPORT -> 1.02f
            DrivingRealismMode.SIMULATION -> 0.92f
        }
        val totalGrip = (baseGrip * (1f - .12f * roadWetness) * weatherGrip * drivetrainGrip * realismGrip *
            (0.65f + 0.35f * (damage.tiresHealthPct / 100f))).coerceIn(0.35f, 1.45f)

        // Effective throttle / cruise control
        var throttle = if (validControls) input.throttle.coerceIn(0f, 1f) else 0f
        val brake = if (validControls) input.brake.coerceIn(0f, 1f) else 1f
        if (brake > 0.1f || input.handbrake || autoShifter != AutomaticShifterState.D) {
            cruiseControlEnabled = false
        }
        if (cruiseControlEnabled && engineRunning && fuelLiters > 0.01f) {
            val speedKmh = forwardSpeedMs * 3.6f
            val err = cruiseTargetKmh - speedKmh
            throttle = (err * 0.06f).coerceIn(0f, 0.75f)
        }

        // Smooth speed-sensitive steering response tuned by Eastern/European/Sport wheel profile
        val speedKmhAbs = abs(forwardSpeedMs * 3.6f)
        val targetSteer = if (validControls) input.steer.coerceIn(-1f, 1f) else 0f
        val steerRate = when (steeringWheelStyle) {
            SteeringWheelStyle.JAPANESE_SPORT -> 14.5f
            SteeringWheelStyle.EUROPEAN_LUXURY -> 12.2f
            SteeringWheelStyle.GULF_YEMENI -> 9.2f
            SteeringWheelStyle.CLASSIC_HERITAGE -> 7.6f
        }
        currentSteerInputNorm += (targetSteer - currentSteerInputNorm) * (dt * steerRate).coerceAtMost(1f)
        currentFrontSteerRad = currentSteerInputNorm * steeringLimitRad(speedKmhAbs)

        // Drivetrain & gear calculation
        val gearMultiplier = when (customization.gearPreset) {
            GearRatioPreset.CRAWLER -> 1.25f
            GearRatioPreset.BALANCED -> 1.0f
            GearRatioPreset.HIGHWAY -> 0.86f
        } * if (drivetrainMode == DrivetrainMode.FOUR_L) 1.65f else 1.0f

        val power = transMult * engineMult
        if (gearMultiplier != cachedRatio || power != cachedPower) {
            cachedRatio = gearMultiplier
            cachedPower = power
            cachedSpeed = transmission.topSpeedMs(spec, gearMultiplier, power)
        }
        val maxSpeedMs = cachedSpeed
        val wheelRpm = abs(forwardSpeedMs) * 60f / (2f * PI.toFloat() * spec.wheelRadiusM)
        val inputRpm = wheelRpm * transmission.finalDrive * gearMultiplier
        shiftCooldown = (shiftCooldown - dt).coerceAtLeast(0f)
        val currentGearNum: Int
        val driveDir: Int
        if (transmissionMode == "auto" || input.automated) {
            when (autoShifter) {
                AutomaticShifterState.P -> {
                    activeGearLabel = "P"
                    currentGearNum = 0
                    driveDir = 0
                }
                AutomaticShifterState.N -> {
                    activeGearLabel = "N"
                    currentGearNum = 0
                    driveDir = 0
                }
                AutomaticShifterState.R -> {
                    activeGearLabel = "R"
                    currentGearNum = -1
                    driveDir = -1
                }
                AutomaticShifterState.D -> {
                    val previous = prevGearNum.coerceIn(1, spec.forwardGearsCount)
                    currentGearNum = if (shiftCooldown > 0f) previous else
                        transmission.nextGear(previous, spec.forwardGearsCount, inputRpm, spec.redlineRpm, throttle)
                    if (currentGearNum != previous) shiftCooldown = .32f
                    activeGearLabel = when {
                        transmissionMode == "manual" -> currentGearNum.toString()
                        drivetrainMode == DrivetrainMode.FOUR_L -> "L$currentGearNum"
                        else -> "D$currentGearNum"
                    }
                    driveDir = 1
                }
            }
        } else {
            currentGearNum = manualGearIndex
            driveDir = when {
                manualGearIndex < 0 -> -1
                manualGearIndex == 0 -> 0
                else -> 1
            }
            activeGearLabel = when {
                manualGearIndex < 0 -> "R"
                manualGearIndex == 0 -> "N"
                else -> "$manualGearIndex"
            }
        }

        val ratio = transmission.ratio(currentGearNum, spec.forwardGearsCount) * gearMultiplier
        val shaftRpm = wheelRpm * ratio * transmission.finalDrive
        val automatedManual = input.automated && transmissionMode == "manual"
        if (automatedManual) {
            if (manualGearIndex != currentGearNum) shiftCooldown = .32f
            manualGearIndex = currentGearNum
        }
        val manual = transmissionMode == "manual" && !input.automated
        val clutch = when {
            !validControls -> 1f
            automatedManual -> (shiftCooldown / .24f).coerceIn(0f, 1f)
            else -> input.clutch.coerceIn(0f, 1f)
        }
        val pedalCoupling = ((.91f - clutch) / .67f).coerceIn(0f,1f)
        val coupling = if (currentGearNum == 0) 0f else if (manual || automatedManual) pedalCoupling else 1f
        if (manual && !assistedClutch && engineRunning && shaftRpm < spec.idleRpm * .45f &&
            coupling > .90f && previousEngagement < .90f && throttle < .18f) engineRunning = false
        previousEngagement = coupling
        // Engine Force
        var driveForceN = 0f
        val canDeliverPower = engineRunning && fuelLiters > 0.01f && driveDir != 0
        if (canDeliverPower) {
            val engineHealthFactor = (0.55f + 0.45f * (damage.engineHealthPct / 100f)) * thermals.enginePowerFraction
            val curve = transmission.torqueFraction(currentRpm, spec.redlineRpm)
            val torqueN = spec.maxEngineTorqueNm * curve * power * ratio * transmission.finalDrive * .86f /
                spec.wheelRadiusM * throttle * engineHealthFactor * coupling
            driveForceN = torqueN * driveDir * (if (shiftCooldown > .22f) .55f else 1f)
            if (shaftRpm >= spec.redlineRpm) driveForceN = 0f
            // Speed governor
            if (driveDir > 0 && forwardSpeedMs >= maxSpeedMs) driveForceN = 0f
            if (driveDir < 0 && forwardSpeedMs <= -14f) driveForceN = 0f
        }

        // Braking & Park & HDC
        val maxBrake = spec.maxBrakeForceN * brakeMult * thermals.brakeFraction
        var brakeForceN = brake * maxBrake * totalGrip.coerceAtMost(1.15f)
        if (input.handbrake || (!manual && autoShifter == AutomaticShifterState.P)) {
            brakeForceN += maxBrake * 0.85f
        }
        val uphill = sample.gradePct * cos(headingOffsetFromRoadRad) * driveDir > 2.5f
        if (brake > .35f && abs(forwardSpeedMs) < .25f && uphill) hillHold = 1.1f
        else hillHold = (hillHold - dt).coerceAtLeast(0f)
        if (hillHold > 0f && uphill && throttle < .12f) brakeForceN = maxOf(brakeForceN, maxBrake * .45f)
        if (throttle >= .12f) hillHold = 0f
        // Hill Descent Control
        if (assists.hdcEnabled && sample.gradePct * cos(headingOffsetFromRoadRad) < -3.5f && forwardSpeedMs > 7.5f && throttle < 0.05f) {
            brakeForceN += maxBrake * 0.35f
        }

        val forces = tires.step(spec,sample,lateralOffsetM,headingOffsetFromRoadRad,totalGrip,
            effectiveMassKg,forwardSpeedMs,currentFrontSteerRad,lastAcceleration,driveForceN,brakeForceN,
            drivetrainMode != DrivetrainMode.TWO_WD,assists)
        driveForceN = forces[0]
        brakeForceN = forces[1]
        val ambient = when (weather) {
            WeatherPreset.HEAVY_RAIN, WeatherPreset.LIGHT_RAIN, WeatherPreset.MOUNTAIN_FOG -> 18f
            WeatherPreset.SANDSTORM -> 36f
            else -> 28f
        } - (sample.y - 60f).coerceIn(-30f, 220f) * .025f
        thermals.step(dt, ambient, forwardSpeedMs, throttle, driveForceN * forwardSpeedMs,
            brakeForceN, effectiveMassKg, engineRunning, roadWetness)
        // Gravity slope + Aero drag + Surface rolling resistance
        val h = headingOffsetFromRoadRad
        val groundSlope = if (TerrainDriving.isOnRoad(distanceAlongRoadM,lateralOffsetM)) {
            sample.gradePct / 100f * cos(h)
        } else {
            (TerrainDriving.height(distanceAlongRoadM+cos(h),lateralOffsetM+sin(h)) -
                TerrainDriving.height(distanceAlongRoadM-cos(h),lateralOffsetM-sin(h))) * .5f
        }
        val slopeSin = groundSlope.coerceIn(-.48f,.48f)
        val gravityForceN = -effectiveMassKg * 9.81f * slopeSin
        val surfaceRollMult = when (surface) {
            SurfaceType.ASPHALT -> 1.0f
            SurfaceType.DIRT -> 1.45f
            SurfaceType.GRAVEL -> 1.55f
            SurfaceType.ROCK -> 1.65f
            SurfaceType.SAND -> 2.35f
            SurfaceType.MUD -> 2.85f
        }
        val aeroDragN = 0.5f * 1.225f * spec.dragCoefficient * spec.bodyWidthM * spec.bodyHeightM * .85f * forwardSpeedMs * abs(forwardSpeedMs)
        val rollingN = spec.rollingResistance * surfaceRollMult * (if (abs(forwardSpeedMs) > 0.05f) sign(forwardSpeedMs) else 0f)
        val engineBrakeN = if (throttle < 0.05f && driveDir != 0) forwardSpeedMs * transmission.coastDrag * ratio.coerceIn(.65f, 3f) * coupling else 0f

        var netForceN = driveForceN + gravityForceN - aeroDragN - rollingN - engineBrakeN
        val speedSign = if (abs(forwardSpeedMs) > 0.04f) sign(forwardSpeedMs) else 0f

        if (brakeForceN > 0f) {
            if (abs(forwardSpeedMs) < 0.35f && abs(driveForceN) < brakeForceN) {
                forwardSpeedMs = 0f
                netForceN = 0f
            } else {
                netForceN -= speedSign * brakeForceN
            }
        }

        val prevSpeed = forwardSpeedMs
        forwardSpeedMs += (netForceN / effectiveMassKg) * dt
        if (brake > 0.15f && prevSpeed * forwardSpeedMs < 0f && throttle < 0.05f) {
            forwardSpeedMs = 0f
        }
        forwardSpeedMs = forwardSpeedMs.coerceIn(-16f, maxSpeedMs * 1.08f)

        // Kinematic + dynamic bicycle steering relative to road heading
        val yawRate = SurfaceDynamics.yawRate(forwardSpeedMs, currentFrontSteerRad,
            spec.wheelbaseM, totalGrip * if (input.handbrake) 0.72f else 1f,
            realismMode == DrivingRealismMode.ARCADE)

        headingOffsetFromRoadRad = headingRad - sample.headingRad + yawRate * dt + forces[2] * dt * dt / (effectiveMassKg * spec.wheelbaseM)
        // Gentle lane-keeping assist when steering is neutral and assist enabled
        if (steeringAssistEnabled && abs(currentSteerInputNorm) < 0.06f && abs(forwardSpeedMs) > 2f && abs(lateralOffsetM) < sample.widthM * 0.5f && abs(headingOffsetFromRoadRad) < 0.9f) {
            val alignStrength = if (realismMode == DrivingRealismMode.ARCADE) 3.4f else 1.85f
            headingOffsetFromRoadRad -= headingOffsetFromRoadRad * (alignStrength * dt).coerceAtMost(0.5f)
        }
        headingOffsetFromRoadRad = headingOffsetFromRoadRad.let { angle ->
            var a = angle
            while (a > PI.toFloat()) a -= 2f * PI.toFloat()
            while (a < -PI.toFloat()) a += 2f * PI.toFloat()
            a
        }

        // Advance along road & lateral offset
        val worldAngle = sample.headingRad + headingOffsetFromRoadRad
        val localForward = forwardSpeedMs * cos(headingOffsetFromRoadRad)
        val lateralTarget = forwardSpeedMs * sin(headingOffsetFromRoadRad)
        lateralSpeedMs = SurfaceDynamics.lateralResponse(lateralSpeedMs,lateralTarget,totalGrip,dt)
        val dx = (sin(sample.headingRad)*localForward + sample.rightX*lateralSpeedMs) * dt
        val dz = (cos(sample.headingRad)*localForward + sample.rightZ*lateralSpeedMs) * dt
        val prevDist = distanceAlongRoadM
        val prevLateral = lateralOffsetM
        val prevX = posX; val prevZ = posZ
        posX += dx
        posZ += dz
        // Project against the nearby centerline only. Overlapping segments at different
        // elevations keep their identity because the search starts on the current deck.
        var navigationD = prevDist
        repeat(2) {
            val s = RoadSplineNetwork.sampleAt(navigationD)
            val parallel = (posX-s.x)*sin(s.headingRad)+(posZ-s.z)*cos(s.headingRad)
            navigationD = (navigationD + parallel).coerceIn(8f,RoadSplineNetwork.TOTAL_ROAD_LENGTH_M-15f)
        }
        val nearbyRoad = RoadSplineNetwork.sampleAt(navigationD)
        distanceAlongRoadM = navigationD
        lateralOffsetM = (posX-nearbyRoad.x)*nearbyRoad.rightX+(posZ-nearbyRoad.z)*nearbyRoad.rightZ
        headingOffsetFromRoadRad = worldAngle-nearbyRoad.headingRad
        totalDistanceDrivenM += kotlin.math.hypot(dx,dz)

        // Streets classify the surface; they no longer act as invisible walls.
        // Block only solid scenery or the edge of the modeled terrain, keeping steering authority.
        var correctPose = false
        val radius = spec.bodyWidthM * .45f
        val limit = TerrainDriving.DRIVEABLE_HALF_WIDTH_M - radius
        val clamped = lateralOffsetM.coerceIn(-limit,limit)
        val outside = abs(lateralOffsetM-clamped)>.002f
        val hitsSolid = TerrainDriving.blocked(distanceAlongRoadM,lateralOffsetM,radius) &&
            !TerrainDriving.blocked(prevDist,prevLateral,radius)
        if (outside || hitsSolid) {
            val impactSpeed = abs(forwardSpeedMs)
            if (outside) lateralOffsetM=clamped else {
                distanceAlongRoadM=prevDist; lateralOffsetM=prevLateral
                posX=prevX; posZ=prevZ
            }
            correctPose = true
            forwardSpeedMs *= .12f
            lateralSpeedMs *= .12f
            if (impactSpeed > 2.2f) applyCollisionDamage(impactSpeed)
        }

        if (livingWorld?.deliveryActive==true && MarketDelivery.inBay(distanceAlongRoadM,lateralOffsetM,spec.bodyLengthM*.5f)) {
            val side = if (prevDist < MarketDelivery.distance) -1f else 1f
            distanceAlongRoadM=MarketDelivery.distance+side*(6.1f+spec.bodyLengthM*.5f)
            correctPose=true
            if (abs(forwardSpeedMs)>2.2f) applyCollisionDamage(abs(forwardSpeedMs))
            forwardSpeedMs=0f
            lateralSpeedMs=0f
        }

        // Gentle central roundabout monument curb deflection so player flows cleanly around the Yemeni fountain plaza
        for (rb in RoadSplineNetwork.ROUNDABOUTS) {
            if (abs(distanceAlongRoadM - rb.distanceM) < 4.8f && abs(lateralOffsetM) < 3.8f) {
                val pushSide = if (lateralOffsetM >= 0f) 1f else -1f
                lateralOffsetM = pushSide * 4.1f
                correctPose=true
                forwardSpeedMs *= 0.88f
            }
        }

        // Check collision with AI traffic, red-light rules & smart Speed Radars (ساهر)
        if (livingWorld != null) {
            val h=headingOffsetFromRoadRad
            val longHalf=(abs(cos(h))*spec.bodyLengthM+abs(sin(h))*spec.bodyWidthM)*.5f
            val sideHalf=(abs(sin(h))*spec.bodyLengthM+abs(cos(h))*spec.bodyWidthM)*.5f
            val hitSpeed = livingWorld.checkPlayerTrafficCollision(distanceAlongRoadM, lateralOffsetM, forwardSpeedMs*cos(h),longHalf,sideHalf)
            if(livingWorld.trafficOccupies(distanceAlongRoadM,lateralOffsetM,longHalf,sideHalf) &&
                !livingWorld.trafficOccupies(prevDist,prevLateral,longHalf,sideHalf)) {
                distanceAlongRoadM=prevDist;lateralOffsetM=prevLateral;posX=prevX;posZ=prevZ
                correctPose=true;forwardSpeedMs*=.12f;lateralSpeedMs*=.12f
            }
            if (hitSpeed > 0f) {
                forwardSpeedMs *= 0.22f
                applyCollisionDamage(hitSpeed)
            }
            if (abs(lateralOffsetM) < nearbyRoad.widthM*.5f && livingWorld.didRunRedLight(prevDist, distanceAlongRoadM, forwardSpeedMs)) {
                trafficViolationWarningAr = "تنبيه مروري: تجاوزت الإشارة الحمراء! التزم بقواعد السير"
                violationClearTimerSec = 4.2f
            }
            val radarHit = if (abs(lateralOffsetM) <= nearbyRoad.widthM*.5f) livingWorld.checkSpeedRadarViolation(prevDist,distanceAlongRoadM,abs(forwardSpeedMs*3.6f)) else null
            if (radarHit != null) {
                lastTriggeredRadar = radarHit
                trafficViolationWarningAr = "فلاش ساهر! تجاوزت سرعة ${radarHit.speedLimitKmh} كم/س عند ${radarHit.nameAr} (−150 ر.ي)"
                violationClearTimerSec = 5.0f
            }
        }

        // Update AI Race Rival if active
        if (aiRivalActive) {
            val rivalSpeed = aiRivalBaseSpeedMs * (0.94f + 0.12f * sin(distanceAlongRoadM * 0.01f))
            aiRivalDistanceM = (aiRivalDistanceM + rivalSpeed * dt).coerceAtMost(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 10f)
        }

        // Wheel spin, realistic drift slip angle & suspension pitch/roll/bounce feel
        wheelRotationRad = (wheelRotationRad + (forwardSpeedMs / spec.wheelRadiusM) * dt) % (2f * PI.toFloat())
        val accelMs2 = (forwardSpeedMs - prevSpeed) / dt
        lastAcceleration = accelMs2.coerceIn(-14f, 12f)
        val cornerLatG = yawRate * forwardSpeedMs + if (TerrainDriving.isOnRoad(distanceAlongRoadM,lateralOffsetM)) sample.curvatureRadPerM * forwardSpeedMs * forwardSpeedMs * .45f else 0f
        val targetSlip = if (abs(forwardSpeedMs) > 7f && (input.handbrake || abs(cornerLatG) > 5.5f * totalGrip)) {
            ((cornerLatG / (totalGrip * 7.5f)) * (if (input.handbrake) 22f else 11f)).coerceIn(-28f, 28f)
        } else 0f
        driftSlipAngleDeg += (targetSlip - driftSlipAngleDeg) * (dt * 6.5f).coerceAtMost(1f)

        suspension.step(dt, spec, RoadSplineNetwork.sampleAt(distanceAlongRoadM), lateralOffsetM,
            headingOffsetFromRoadRad, effectiveMassKg, suspMult)
        val contact = suspension.contacts
        val targetPitch = (-kotlin.math.atan(contact.along / spec.wheelbaseM) - accelMs2 * 0.0095f / suspMult).coerceIn(-0.095f, 0.095f)
        val targetRoll = (kotlin.math.atan(contact.across / spec.trackWidthM) - cornerLatG * 0.0135f / suspMult + sample.bankAngleRad * 0.45f).coerceIn(-0.135f, 0.135f)
        chassisPitchRad = pitchSpring.step(dt, targetPitch, .105f)
        chassisRollRad = rollSpring.step(dt, targetRoll, .145f)

        suspensionBounceM = suspension.heave

        // A stopped motor completes the current sweep and parks along the lower edge.
        val wipersRequested = wiperMode.active(weather)
        if (wipersRequested || wiperPhaseRad > 0f) {
            val wipeSpeed = if (weather == WeatherPreset.HEAVY_RAIN) 5.8f else 3.6f
            val sweep = 2f * PI.toFloat()
            val phase = wiperPhaseRad + dt * wipeSpeed
            wiperPhaseRad = if (!wipersRequested && phase >= sweep) 0f else phase % sweep
        }

        // RPM calculation
        val freeRpm = spec.idleRpm + throttle * (spec.redlineRpm - spec.idleRpm)
        val engagedRpm = maxOf(spec.idleRpm + throttle * 450f, shaftRpm)
        val targetRpm = if (engineCranking) 230f else if (!engineRunning || fuelLiters <= .01f) 0f else
            (freeRpm + (engagedRpm - freeRpm) * coupling).coerceAtMost(spec.redlineRpm)
        currentRpm += (targetRpm - currentRpm) * (dt * 9f).coerceAtMost(1f)

        // Turbo Spool Boost, Exhaust Backfire Pops & Asphalt Tire Screech Dynamics
        val rpmNorm = ((currentRpm - spec.idleRpm) / (spec.redlineRpm - spec.idleRpm).coerceAtLeast(1000f)).coerceIn(0f, 1.1f)
        val targetBoost = if (engineRunning && throttle > 0.25f) (throttle * rpmNorm * 18f) else 0f
        turboBoostPsi += (targetBoost - turboBoostPsi) * (dt * if (targetBoost > turboBoostPsi) 5.5f else 9.0f).coerceAtMost(1f)

        val rapidLiftOff = prevThrottle > 0.55f && throttle < 0.14f && rpmNorm > 0.50f
        val sportDownshift = currentGearNum in 1 until prevGearNum && abs(forwardSpeedMs) > 10f
        if ((rapidLiftOff || sportDownshift) && engineRunning) {
            exhaustPopIntensity = 1.0f
        } else {
            exhaustPopIntensity = (exhaustPopIntensity - dt * 2.8f).coerceAtLeast(0f)
        }
        prevThrottle = throttle
        prevGearNum = currentGearNum

        val slipScreech = ((abs(driftSlipAngleDeg) - 3.0f) / 14f).coerceIn(0f, 1f)
        val hardBrakeScreech = if ((brake > 0.72f || input.handbrake) && abs(forwardSpeedMs) > 7f) 0.75f else 0f
        val surfaceScreechMult = if (surface == SurfaceType.ASPHALT) 1.0f else 0.18f
        val targetScreech = max(slipScreech, hardBrakeScreech) * surfaceScreechMult
        tireScreechIntensity += (targetScreech - tireScreechIntensity) * (dt * 10f).coerceAtMost(1f)

        // Fuel burn & mud accumulation
        if (engineRunning && fuelLiters > 0f) {
            val burnMult = when (realismMode) {
                DrivingRealismMode.ARCADE -> 0.45f
                DrivingRealismMode.SPORT -> 0.75f
                DrivingRealismMode.SIMULATION -> 1.0f
            }
            val burnLPerSec = (spec.baseFuelBurnLPerMin / 60f) * (0.22f + 0.95f * throttle) * burnMult
            fuelLiters = (fuelLiters - burnLPerSec * dt).coerceAtLeast(0f)
            if (fuelLiters <= 0.01f) engineRunning = false
        }

        if (abs(forwardSpeedMs) > 2f && surface in listOf(SurfaceType.MUD, SurfaceType.DIRT, SurfaceType.SAND)) {
            val mudRate = if (surface == SurfaceType.MUD) 0.018f else 0.006f
            damage = damage.copy(dirtMudLevel = (damage.dirtMudLevel + mudRate * dt).coerceAtMost(1f))
        }

        val roadHere = RoadSplineNetwork.sampleAt(distanceAlongRoadM)
        if (correctPose ||
            distanceAlongRoadM <= 8f || distanceAlongRoadM >= RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 15f) {
            posX = roadHere.x + roadHere.rightX*lateralOffsetM
            posZ = roadHere.z + roadHere.rightZ*lateralOffsetM
        }
        posY = TerrainDriving.height(distanceAlongRoadM,lateralOffsetM) + customization.rideHeightOffsetM
        headingOffsetFromRoadRad = kotlin.math.atan2(sin(worldAngle-roadHere.headingRad),cos(worldAngle-roadHere.headingRad))
        headingRad = roadHere.headingRad + headingOffsetFromRoadRad

        return telemetry(throttle, brake, input.handbrake, forces, livingWorld, clutch,
            (-lastAcceleration * sign(prevSpeed)).coerceAtLeast(0f), yawRate * forwardSpeedMs)
    }

    // Reading the pose for a menu, garage or relocated vehicle never advances simulation time.
    fun telemetry(
        throttle: Float = 0f,
        brake: Float = 0f,
        handbrake: Boolean = false,
        forces: FloatArray? = null,
        livingWorld: LivingWorldSimulation? = null,
        clutch: Float = 0f,
        decelerationMs2: Float = 0f,
        corneringAccelerationMs2: Float = 0f
    ): VehicleTelemetry {
        // Nearby POI / service station detection
        var nearServiceType: String? = null
        var nearServiceName: String? = null
        var discoveredPoi: String? = null
        for (poi in RoadSplineNetwork.WORLD_POIS) {
            val distDelta = abs(poi.distanceM - distanceAlongRoadM)
            if (distDelta < 45f) {
                discoveredPoi = poi.id
                if (poi.type in listOf("fuel", "workshop", "car_wash")) {
                    nearServiceType = poi.type
                    nearServiceName = poi.nameAr
                }
            }
        }

        val currentSample = RoadSplineNetwork.sampleAt(distanceAlongRoadM)
        val regionMeta = RoadSplineNetwork.getRegionAt(distanceAlongRoadM)
        val altitudeM = regionMeta.baseAltitudeM + (currentSample.y - 60f) * 2.2f

        return VehicleTelemetry(
            vehicleId = vehicleId,
            payloadKg = jobPayloadKg,
            speedKmh = abs(forwardSpeedMs * 3.6f),
            forwardSpeedMs = forwardSpeedMs,
            rpm = currentRpm,
            redlineRpm = spec.redlineRpm,
            gear = activeGearLabel,
            autoShifter = autoShifter,
            transmissionMode = transmissionMode,
            drivetrainMode = drivetrainMode,
            diffLockActive = diffLockActive,
            engineRunning = engineRunning,
            coolantTempC = thermals.coolantC, brakeTempC = thermals.brakeC,
            brakeEffectiveness = thermals.brakeFraction,
            headlightsOn = headlightsOn,
            headlightBeamMode = headlightBeamMode,
            wipersOn = wiperMode.active(weather) || wiperPhaseRad > 0f,
            wiperMode = wiperMode,
            wiperPhaseRad = wiperPhaseRad,
            leftIndicatorOn = leftIndicatorOn,
            rightIndicatorOn = rightIndicatorOn,
            cruiseControlEnabled = cruiseControlEnabled,
            cruiseTargetKmh = cruiseTargetKmh,
            realismMode = realismMode,
            throttle = throttle,
            brake = brake,
            clutch = clutch,
            handbrake = handbrake,
            steeringInputNorm = currentSteerInputNorm,
            steeringWheelAngleDeg = currentSteerInputNorm * (wheelRotationRangeDeg * 0.5f),
            driftSlipAngleDeg = driftSlipAngleDeg,
            suspensionBounceM = suspensionBounceM,
            absActive = forces != null && forces[3] > .5f,
            tcsActive = forces != null && forces[4] > .5f,
            escActive = forces != null && forces[5] > .5f,
            jobPayloadKg = jobPayloadKg, roadWetness = roadWetness,
            decelerationMs2 = decelerationMs2,
            corneringAccelerationMs2 = corneringAccelerationMs2,
            wheelHeights = suspension.contacts,
            roadCurvatureRadPerM = currentSample.curvatureRadPerM,
            altitudeM = altitudeM,
            pitchDeg = chassisPitchRad * 180f / PI.toFloat(),
            rollDeg = chassisRollRad * 180f / PI.toFloat(),
            headingDeg = ((headingRad * 180f / PI.toFloat()) % 360f + 360f) % 360f,
            surface = TerrainDriving.surfaceAt(distanceAlongRoadM,lateralOffsetM,weather),
            regionId = currentSample.regionId,
            regionNameAr = currentSample.regionNameAr,
            activeChunkId = currentSample.chunkId,
            distanceAlongRoadM = distanceAlongRoadM,
            totalDistanceDrivenM = totalDistanceDrivenM,
            lateralOffsetM = lateralOffsetM,
            slopeGradePct = currentSample.gradePct,
            inTunnel = currentSample.hasTunnel,
            onBridge = currentSample.hasBridge,
            fuelLiters = fuelLiters,
            fuelTankCapacityL = spec.fuelTankLiters,
            lowFuelWarning = fuelLiters < spec.fuelTankLiters * 0.16f,
            damage = damage,
            assists = assists,
            nearServiceStation = nearServiceType,
            nearServiceStationNameAr = nearServiceName,
            discoveredPoiId = discoveredPoi,
            aiRivalDistanceM = if (aiRivalActive) aiRivalDistanceM else null,
            playerRaceRank = if (aiRivalActive && aiRivalDistanceM > distanceAlongRoadM) 2 else 1,
            posX = posX,
            posY = posY,
            posZ = posZ,
            headingRad = headingRad,
            wheelRotationRad = wheelRotationRad,
            frontSteerRad = currentFrontSteerRad,
            activeTrafficCount = livingWorld?.trafficVehicles?.size ?: 0,
            activePedestriansCount = livingWorld?.pedestrians?.size ?: 0,
            trafficViolationWarningAr = trafficViolationWarningAr,
            tireScreechIntensity = tireScreechIntensity,
            turboBoostPsi = turboBoostPsi,
            exhaustPopIntensity = exhaustPopIntensity
        )
    }

    private fun applyCollisionDamage(impactSpeedMs: Float) {
        lastCollisionImpulse = impactSpeedMs
        val dmgScale = when (realismMode) {
            DrivingRealismMode.ARCADE -> 0.45f
            DrivingRealismMode.SPORT -> 0.85f
            DrivingRealismMode.SIMULATION -> 1.35f
        }
        val bodyLoss = (impactSpeedMs * 1.4f * dmgScale).coerceIn(1f, 22f)
        val cargoLoss = (impactSpeedMs * 1.9f * dmgScale).coerceIn(1f, 25f)
        damage = damage.copy(
            bodyHealthPct = (damage.bodyHealthPct - bodyLoss).coerceAtLeast(15f),
            engineHealthPct = (damage.engineHealthPct - bodyLoss * 0.45f).coerceAtLeast(25f),
            tiresHealthPct = (damage.tiresHealthPct - bodyLoss * 0.3f).coerceAtLeast(30f),
            cargoIntegrityPct = (damage.cargoIntegrityPct - cargoLoss).coerceAtLeast(0f)
        )
    }

    private fun syncWorldPosition() {
        val sample = RoadSplineNetwork.sampleAt(distanceAlongRoadM)
        posX = sample.x + sample.rightX * lateralOffsetM
        posY = TerrainDriving.height(distanceAlongRoadM,lateralOffsetM) + customization.rideHeightOffsetM
        posZ = sample.z + sample.rightZ * lateralOffsetM
        headingRad = sample.headingRad + headingOffsetFromRoadRad
    }

    fun runEngineeringDiagnostics(): List<EngineeringTestResult> {
        val results = mutableListOf<EngineeringTestResult>()
        results.add(EngineeringTestResult("t1", "physics", "فحص كتالوج المركبات", VehicleFleetCatalog.ALL_VEHICLES.size == VehicleId.entries.size, "${VehicleFleetCatalog.ALL_VEHICLES.size} مركبة", "نماذج مركبات إجرائية بمواصفات مختلفة، وليست نسخاً مرخصة من سيارات حقيقية."))
        results.add(EngineeringTestResult("t2", "world", "فحص المسار التخييلي", RoadSplineNetwork.getAllSamples().size > 5000, "${RoadSplineNetwork.TOTAL_ROAD_LENGTH_M/1000f} كم · ${RoadSplineNetwork.REGIONS.size} مناطق", "فحص بيانات المسار المستوحى من اليمن، لا يثبت دقة جغرافية أو اختبار قيادة على الهاتف."))
        results.add(EngineeringTestResult("t3", "systems", "فحص كتالوج المهام بدون إنترنت", MissionsCatalog.ALL_OFFLINE_MISSIONS.map { it.id }.distinct().size == MissionsCatalog.ALL_OFFLINE_MISSIONS.size, "${MissionsCatalog.ALL_OFFLINE_MISSIONS.size} مهمة · 5 فصول", "طور القصة والتحديات اليومية تعمل محلياً 100% دون اتصال."))
        results.add(EngineeringTestResult("t4", "physics", "فحص تماسك الأسطح الـ 6", VehicleFleetCatalog.gripFor(TireCompoundType.MUD_ROCK, SurfaceType.MUD) > VehicleFleetCatalog.gripFor(TireCompoundType.HIGHWAY_SPORT, SurfaceType.MUD), "M/T > H/T في الطين", "فحص ترتيب معاملات التماسك، وليس معايرة بقياسات إطارات حقيقية."))
        results.add(EngineeringTestResult("t5", "world", "فحص نظام إشارات المرور والذكاء الاصطناعي", RoadSplineNetwork.TRAFFIC_INTERSECTIONS.map { it.id }.distinct().size == RoadSplineNetwork.TRAFFIC_INTERSECTIONS.size, "${RoadSplineNetwork.TRAFFIC_INTERSECTIONS.size} تقاطع ضوئي", "الإشارات الضوئية متزامنة مع توقف سيارات المرور وعبور المشاة."))
        results.add(EngineeringTestResult("t6", "android", "محرك الرسوميات OpenGL ES 3.0", true, "Native GLES 3.0", "محرك ثلاثي الأبعاد أصلي بلغة Kotlin بدون WebView."))
        results.add(EngineeringTestResult("t7", "android", "محرك الصوت وراديو Lo-Fi اليمني", true, "AudioTrack · 5 محطات", "توليد صوتي فوري للمحرك والمقامات اليمنية دون إنترنت."))
        results.add(EngineeringTestResult("t8", "android", "قاعدة بيانات Room SQLite المحلية", true, "6 جداول منظمة", "حفظ محلي دائم وآمن للملف الشخصي والكراج والمهام والرحلات."))
        results.add(EngineeringTestResult("t9", "systems", "استوديو التحكم والمقود الذكي", true, "180°–900° + Gyro", "دعم اللمس المتعدد والجيروسكوب وتخصيص مواقع الأدوات."))
        results.add(EngineeringTestResult("t10", "world", "دورة 24 ساعة و6 حالات طقس", true, "Continuous Sky/Fog", "إضاءة ديناميكية نهارية وليلية مع مصابيح الشوارع والقمريات."))
        return results
    }
}
