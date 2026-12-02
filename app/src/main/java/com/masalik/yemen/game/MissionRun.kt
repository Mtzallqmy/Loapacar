package com.masalik.yemen.game

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

@Serializable
data class MissionProgress(val id: String, val stage: Int = 0, val elapsed: Float = 0f,
                           val lateralM: Float = 2.85f, val cargoCondition: Float = 100f,
                           val rivalDistance: Float? = null, val headingOffsetRad: Float = 0f,
                           val checkpointCondition: Float? = null, val checkpointElapsed: Float? = null,
                           val quotedRewardCoins: Int? = null, val marketExit: Boolean? = null,
                           val terraceClimb: Boolean? = null, val rainyEvening: Boolean? = null)

enum class ObjectiveKind { GATE, LOAD, UNLOAD, BOARD, ALIGHT, ATTACH, PARK }
data class RoadObjective(val distance: Float, val lane: Float, val kind: ObjectiveKind,
                         val label: String, val reverseRoute: Boolean = false) {
    val isStop get() = kind != ObjectiveKind.GATE
}
class MissionRun(val mission: MissionDefinition, saved: MissionProgress? = null, quoteCoins: Int = mission.rewardCoins) {
    val quotedRewardCoins = (saved?.quotedRewardCoins ?: quoteCoins).coerceIn(0, 50_000_000)
    val isSabirDelivery = YemenJourneys.taizRoutes.any { it.mission.id == mission.id }
    val rainyEvening = saved?.rainyEvening ?: (isSabirDelivery && mission.timeOfDayPreset == TimeOfDayPreset.SUNSET)
    private val initialMarket = mission.id == "journey_taiz_market"
    var marketExit = saved?.marketExit ?: initialMarket
        private set
    var terraceClimb = saved?.terraceClimb ?: initialMarket
        private set
    var objectives = currentObjectives()
        private set

    private fun currentObjectives(): List<RoadObjective> {
        if (!isSabirDelivery) return objectivesFor(mission)
        val (market, main) = YemenJourneys.taizRoutes
        return market.stops.toMutableList().apply {
            this[1] = (if (marketExit) market else main).stops[1]
            this[2] = (if (terraceClimb) market else main).stops[2]
        }
    }

    val canChooseRoute get() = isSabirDelivery && stage in 1..2 && failure == null
    fun chooseRoute(terraces: Boolean) {
        if (!canChooseRoute) return
        if (stage == 1) marketExit = terraces
        terraceClimb = terraces
        objectives = currentObjectives()
    }

    private fun followDrivenRoad(t: VehicleTelemetry) {
        if (!canChooseRoute || t.forwardSpeedMs < .2f) return
        val d = t.distanceAlongRoadM
        val l = t.lateralOffsetM
        if (stage == 1 && d in 308f..343f) {
            val inMarket = abs(l - CityStreetNetwork.SIDE_STREET_OFFSET_M) < 4f
            val onMain = abs(l) < 6f
            if ((marketExit && onMain) || (!marketExit && inMarket)) chooseRoute(inMarket)
        } else if (stage == 2 && d in 720f..1387f) {
            val hill = SabirRoad.offset(d)
            if (abs(hill) < 16f) return
            if (!terraceClimb && abs(l - hill) < SabirRoad.halfWidth) chooseRoute(true)
            else if (terraceClimb && abs(l) < 5f) chooseRoute(false)
        }
    }
    var stage = (saved?.stage ?: 0).coerceIn(0, objectives.lastIndex)
        private set
    var elapsed = saved?.elapsed ?: 0f
        private set
    var waitingForAction = false
        private set
    private var actionTaken = false
    fun useEquipment() {
        if (waitingForAction) actionTaken = true
    }
    private var checkpointCondition = saved?.checkpointCondition ?: saved?.cargoCondition ?: 100f
    private var checkpointElapsed = saved?.checkpointElapsed ?: saved?.elapsed ?: 0f
    private fun completeStage() {
        stage++
        checkpointCondition=condition
        checkpointElapsed=elapsed
    }
    fun segmentStart(): Pair<Float,MissionProgress> {
        val last=objectives.getOrNull(stage-1)
        val d=last?.distance ?: mission.startDistanceM
        val l=last?.lane ?: if (mission.id==MissionsCatalog.PARKING_LESSON_ID) 34f else 2.55f
        val yaw=if(last?.reverseRoute==true) Math.PI.toFloat() else 0f
        return d to MissionProgress(mission.id,stage,checkpointElapsed,l,checkpointCondition,headingOffsetRad=yaw,
            checkpointCondition=checkpointCondition,checkpointElapsed=checkpointElapsed,quotedRewardCoins=quotedRewardCoins,marketExit=marketExit,terraceClimb=terraceClimb,rainyEvening=rainyEvening)
    }
    private var lastSpeed: Float? = null
    val payloadKg: Float get() {
        var payload = 0f
        for (i in 0 until stage) when (objectives[i].kind) {
            ObjectiveKind.LOAD -> payload = 280f
            ObjectiveKind.BOARD -> payload += 140f
            ObjectiveKind.ATTACH -> payload = 820f
            ObjectiveKind.ALIGHT, ObjectiveKind.UNLOAD -> payload = 0f
            else -> Unit
        }
        return payload
    }
    /** People standing at the kerb for the current boarding stop. */
    val waitingPassengers: Int get() = if (target?.kind == ObjectiveKind.BOARD) PASSENGERS_PER_STOP else 0
    /** People seated in the car: each completed boarding stop adds a group, an alighting stop empties it. */
    val seatedPassengers: Int get() {
        var n = 0
        for (i in 0 until stage) when (objectives[i].kind) {
            ObjectiveKind.BOARD -> n += PASSENGERS_PER_STOP
            ObjectiveKind.ALIGHT -> n = 0
            else -> Unit
        }
        return n.coerceAtMost(MAX_SEATED)
    }
    private var dwell = 0f
    private var cargoWarningRemainingSec = 0f
    val showCargoWarning get() = cargoWarningRemainingSec > 0f && payloadKg > 0f
    var condition = saved?.cargoCondition ?: 100f
        private set
    var failure: String? = null
        private set
    val finished get() = stage == objectives.size
    val target get() = objectives.getOrNull(stage)
    fun snapshot(lateral: Float, rival: Float?, headingOffsetRad: Float = 0f) =
        MissionProgress(mission.id, stage, elapsed, lateral, condition, rival, headingOffsetRad,checkpointCondition,checkpointElapsed,quotedRewardCoins,marketExit,terraceClimb,rainyEvening)

    fun advance(dt: Float, t: VehicleTelemetry, headingOffset: Float, impact: Float, manualDriving: Boolean = true) {
        if (manualDriving) followDrivenRoad(t)
        val goal = target ?: return
        if (failure != null) return
        elapsed += dt
        cargoWarningRemainingSec = (cargoWarningRemainingSec - dt).coerceAtLeast(0f)
        if (stage > 0 && (!isSabirDelivery || payloadKg > 0f)) {
            val conditionLoss = when {
                impact > 1f -> impact * 1.8f
                isSabirDelivery -> {
                    // Light braking and smooth turns keep the stacked bags stable.
                    val acceleration = hypot(t.decelerationMs2, t.corneringAccelerationMs2)
                    val excessAcceleration = (acceleration - 3.2f).coerceAtLeast(0f)
                    if (excessAcceleration > 0.5f) cargoWarningRemainingSec = 2f
                    excessAcceleration * dt * 1.1f
                }
                else -> 0f
            }
            condition = (condition - conditionLoss).coerceAtLeast(0f)
        }
        if (mission.hasAiRival && (elapsed > mission.targetTimeSec ||
                    (t.aiRivalDistanceM ?: 0f) >= mission.finishDistanceM && t.distanceAlongRoadM < mission.finishDistanceM - 5f)) {
            failure = "انتهى السباق قبل وصولك. أعد المحاولة من قائمة المهام."
            return
        }
        if (mission.cargoRequiredPct > 0 && condition < mission.cargoRequiredPct) {
            failure = "تضررت الشحنة أثناء النقل. أعد المحاولة بقيادة أهدأ."
            return
        }
        val speedBefore = lastSpeed ?: t.forwardSpeedMs
        lastSpeed = t.forwardSpeedMs
        if (mission.category == GameModeCategory.PASSENGER && stage > 0) {
            val acceleration = abs(t.forwardSpeedMs-speedBefore) / dt.coerceAtLeast(.001f)
            condition = (condition - (acceleration-4f).coerceAtLeast(0f)*dt*.65f).coerceAtLeast(0f)
            if (condition < 45f) { failure = "تعذّر إكمال الرحلة بسبب انزعاج الركاب من القيادة"; return }
        }
        val spec = VehicleFleetCatalog.specOf(t.vehicleId)
        val relativeYaw = abs(kotlin.math.sin(headingOffset))
        val longitudinal = abs(cos(headingOffset))
        val halfLength = (spec.bodyLengthM * longitudinal + relativeYaw * spec.bodyWidthM) * .5f
        val halfWidth = (spec.bodyWidthM * longitudinal + relativeYaw * spec.bodyLengthM) * .5f
        val inZone = abs(t.distanceAlongRoadM - goal.distance) <= (if (goal.isStop) (6f-halfLength).coerceAtLeast(.8f) else 8f) &&
            abs(t.lateralOffsetM - goal.lane) <= (if (goal.isStop) (2.4f-halfWidth).coerceAtLeast(.35f) else 6f)
        val alignment = cos(headingOffset) * (if (goal.reverseRoute) -1f else 1f)
        if (!goal.isStop) {
            if (inZone && alignment * t.forwardSpeedMs > 0.15f) completeStage()
            return
        }
        val secured = t.handbrake || (t.transmissionMode == "auto" && t.autoShifter == AutomaticShifterState.P)
        if (!inZone || t.speedKmh > 0.8f || abs(alignment) < 0.90f || !secured) {
            dwell = 0f
            waitingForAction = false
            actionTaken = false
            return
        }
        waitingForAction = goal.kind != ObjectiveKind.PARK && !actionTaken
        if (waitingForAction) return
        dwell += dt
        if (dwell >= 2f) { completeStage(); dwell = 0f; actionTaken = false; waitingForAction = false }
    }

    companion object {
        fun objectivesFor(m: MissionDefinition): List<RoadObjective> {
            YemenJourneys.byId[m.id]?.let { return it.stops }
            fun at(f: Float) = m.startDistanceM + (m.finishDistanceM - m.startDistanceM) * f
            fun stop(f: Float, kind: ObjectiveKind, label: String) = RoadObjective(at(f), 2.85f, kind, label)
            fun gate(f: Float) = RoadObjective(at(f), 2.85f, ObjectiveKind.GATE, "اعبر نقطة المسار بالاتجاه الصحيح")
            if (m.id == MissionsCatalog.PARKING_LESSON_ID) return listOf(
                RoadObjective(m.finishDistanceM, 34f, ObjectiveKind.PARK, "اصطف داخل الإطار ثم اسحب الجلنط"))
            if (m.id == "story_2") return listOf(
                RoadObjective(230f, 34f, ObjectiveKind.LOAD, "سوق تعز · ادخل الشارع الموازي شرق الطريق وثبّت المركبة لتحميل البن"),
                gate(.55f), stop(1f, ObjectiveKind.UNLOAD, "خزان المطل · ثبّت المركبة لتسليم البن"),
                RoadObjective(1150f, -2.85f, ObjectiveKind.GATE, "عُد إلى السوق عبر المنحدر", true),
                RoadObjective(230f, 34f, ObjectiveKind.PARK, "موقف السوق · ثبّت المركبة لإنهاء العودة", true))
            return when {
                m.hasAiRival -> listOf(gate(.3f), gate(.7f), gate(1f))
                m.category == GameModeCategory.PASSENGER || m.id == "story_17" -> listOf(
                    stop(.06f, ObjectiveKind.BOARD,"توقف لصعود الركاب"), stop(.52f,ObjectiveKind.BOARD,"المحطة الثانية · انتظر الركاب"),
                    stop(1f,ObjectiveKind.ALIGHT,"المحطة الأخيرة · أنزل الركاب"))
                m.category == GameModeCategory.RESCUE || m.id == "story_13" -> listOf(
                    stop(.36f,ObjectiveKind.ATTACH,"توقف لإعداد مركبة الإنقاذ"),gate(.7f),stop(1f,ObjectiveKind.PARK,"توقف عند الورشة"))
                m.cargoRequiredPct > 0 || m.category == GameModeCategory.CARGO -> listOf(
                    stop(.06f,ObjectiveKind.LOAD,"توقف لتحميل الشحنة"),gate(.55f),stop(1f,ObjectiveKind.UNLOAD,"توقف لتسليم الشحنة"))
                m.category == GameModeCategory.CHALLENGE -> listOf(gate(.33f),gate(.67f),stop(1f,ObjectiveKind.PARK,"اصطف داخل إطار الموقف"))
                else -> listOf(gate(.42f),gate(1f))
            }
        }
    }
}

const val PASSENGERS_PER_STOP = 2
const val MAX_SEATED = 4
