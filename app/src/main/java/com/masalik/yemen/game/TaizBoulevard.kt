package com.masalik.yemen.game

import kotlin.math.abs

/**
 * Authored street slice for the Taiz main street: mid-block zebra crossings with kerb bollards,
 * a small pocket park beside the road, and kerb-side street trees. Everything here is shared by the
 * simulation (zebra walkers, collision) and the renderer so what you see is what you can hit.
 * Fictional layout, not a survey of the real street.
 */
object TaizBoulevard {
    enum class PropKind { BOLLARD, KERB_TREE }
    data class Prop(val kind: PropKind, val d: Float, val side: Int)
    data class Zebra(val d: Float)
    /** Park lot on one side of the road: [d0,d1] along the road, from the sidewalk's outer edge inwards. */
    data class Park(val centerM: Float, val halfLenM: Float, val side: Int, val depthM: Float, val gateHalfM: Float)

    const val SIDEWALK_W = 3.6f
    const val WALL_THICK = .36f
    const val FOUNTAIN_LANE_FROM_WALL = 9f
    const val FOUNTAIN_R = 2.2f

    val centerM: Float by lazy {
        val hub = RoadSplineNetwork.YEMEN_CITY_HUBS.first { it.id == "city_taiz_sabir" }
        CityStreetNetwork.districtAt(hub.distanceM)?.centerM ?: hub.distanceM
    }

    val busStopM get() = centerM - 47f
    val parkingStopM get() = centerM + 113f

    val zebras: List<Zebra> by lazy { listOf(centerM - 102f, centerM - 32f, centerM + 100f).map { Zebra(it) } }

    /** Pocket park on the right side between the first two junctions west of the hub centre. */
    val park: Park by lazy { Park(centerM - 32f, 17f, 1, 17f, 2.2f) }

    val props: List<Prop> by lazy {
        val out = ArrayList<Prop>()
        // Bollards: kerb-side, flanking each zebra on both sides of the road.
        for (z in zebras) for (side in intArrayOf(-1, 1)) for (k in intArrayOf(-1, 1))
            out += Prop(PropKind.BOLLARD, z.d + k * 4.6f, side)
        // Street trees in kerb planters, between lamp stations (lamps sit on multiples of 44).
        var d = (centerM - 132f)
        while (d <= centerM + 132f) {
            val st = Math.round(d / 44f) * 44f + 22f
            if (st in (centerM - 132f)..(centerM + 132f) && isFreeStation(st)) {
                out += Prop(PropKind.KERB_TREE, st, if (((st / 44f).toInt()) % 2 == 0) 1 else -1)
            }
            d += 44f
        }
        out.distinct()
    }

    private fun isFreeStation(d: Float): Boolean {
        if (CityStreetNetwork.isJunction(d, 14f)) return false
        if (RoadSplineNetwork.TRAFFIC_INTERSECTIONS.any { abs(it.distanceM - d) < 14f }) return false
        if (zebras.any { abs(it.d - d) < 8f }) return false
        return true
    }

    fun parkFrontLane(roadWidthM: Float) = roadWidthM * .5f + SIDEWALK_W
    fun inParkSpan(d: Float, pad: Float = 0f) = abs(d - park.centerM) <= park.halfLenM + pad

    /** True when the (d, side) building slot is taken by the park lot. */
    fun parkClearsBuilding(d: Float, side: Int): Boolean = side == park.side && inParkSpan(d, 11f)

    /** Park tree trunks as (offset along road from the lot centre, depth from the wall). */
    val parkTrees: List<Pair<Float, Float>> = listOf(-11f to 5f, 11f to 5f, -11f to 13f, 11f to 13f, 0f to 14.5f)
    /** Benches beside the path: (offset along road, depth from the wall). Visual and solid. */
    val parkBenches: List<Pair<Float, Float>> = listOf(-3.2f to 5f, 3.2f to 5f)
    const val TREE_TRUNK_R = .45f

    fun fountainD() = park.centerM
    fun fountainLane(roadWidthM: Float) = park.side * (parkFrontLane(roadWidthM) + FOUNTAIN_LANE_FROM_WALL)

    /** Solid pieces: park wall (with a gate in front of the zebra) and the fountain basin. */
    fun blocks(d: Float, lane: Float, radius: Float, roadWidthM: Float): Boolean {
        if (!inParkSpan(d, radius + 1f)) return false
        val front = parkFrontLane(roadWidthM)
        val l = lane * park.side
        if (l <= 0f) return false
        val dd = d - park.centerM
        // wall along the road, with a gate
        val inGate = abs(d - zebras[1].d) < park.gateHalfM - radius
        if (!inGate && abs(l - front - WALL_THICK * .5f) < WALL_THICK * .5f + radius && abs(dd) <= park.halfLenM + radius) return true
        // side walls at both ends of the lot
        if (abs(abs(dd) - park.halfLenM) < WALL_THICK * .5f + radius && l in front..(front + park.depthM + radius)) return true
        // back wall
        if (abs(l - front - park.depthM) < WALL_THICK * .5f + radius && abs(dd) <= park.halfLenM + radius) return true
        // fountain
        val fl = front + FOUNTAIN_LANE_FROM_WALL
        val ddx = dd; val ddl = l - fl
        if (ddx * ddx + ddl * ddl < (FOUNTAIN_R + radius) * (FOUNTAIN_R + radius)) return true
        for ((o, depth) in parkTrees) {
            val tx = dd - o; val tl = l - (front + depth)
            if (tx * tx + tl * tl < (TREE_TRUNK_R + radius) * (TREE_TRUNK_R + radius)) return true
        }
        for ((o, depth) in parkBenches) {
            if (abs(dd - o) < .30f + radius && abs(l - (front + depth)) < .88f + radius) return true
        }
        return false
    }

    fun propLane(roadWidthM: Float, kind: PropKind, side: Int): Float =
        side * (roadWidthM * .5f + if (kind == PropKind.BOLLARD) .42f else 1.05f)
}
