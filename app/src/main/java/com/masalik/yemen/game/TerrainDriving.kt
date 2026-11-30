package com.masalik.yemen.game

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ceil

/**
 * The terrain is driveable, not just scenery. The navigation graph identifies paved roads;
 * only the rendered world's outer edge and actual solid scenery constrain vehicle movement.
 */
object TerrainDriving {
    const val DRIVEABLE_HALF_WIDTH_M = 120f
    const val RENDERED_HALF_WIDTH_M = 150f

    fun isOnRoad(d: Float, lane: Float): Boolean {
        val s = RoadSplineNetwork.sampleAt(d)
        if (abs(lane) <= s.widthM*.5f || SabirRoad.overlaps(d,lane) || RegionalRoads.overlaps(d,lane)) return true
        val grid=CityStreetNetwork
        if (abs(lane)>grid.SIDE_STREET_OFFSET_M+grid.SIDE_HALF_WIDTH_M) return false
        // A nearby district's road remains valid even where two city grids overlap.
        return grid.districts.any { district ->
            district.junctionsM.any { abs(it-d)<=grid.SIDE_HALF_WIDTH_M } ||
                (abs(abs(lane)-grid.SIDE_STREET_OFFSET_M)<=grid.SIDE_HALF_WIDTH_M &&
                    d>=district.junctionsM.first()-grid.SIDE_HALF_WIDTH_M &&
                    d<=district.junctionsM.last()+grid.SIDE_HALF_WIDTH_M)
        }
    }

    fun surfaceAt(d: Float, lane: Float, weather: WeatherPreset = WeatherPreset.CLEAR): SurfaceType {
        val s = RoadSplineNetwork.sampleAt(d)
        if (abs(lane) <= s.widthM*.5f) return s.surface
        RegionalRoads.at(d)?.takeIf { it.overlaps(d,lane) }?.let { return it.surface }
        if (isOnRoad(d, lane)) return SurfaceType.ASPHALT
        val shoulder = abs(lane) <= s.widthM * .5f + 3.6f
        if (shoulder) return SurfaceType.GRAVEL
        return when (s.regionId) {
            RegionId.MASALIK_DESERT, RegionId.TIHAMA_PLAINS, RegionId.COASTAL_ROAD -> SurfaceType.SAND
            RegionId.NAQIL_SAHAB -> SurfaceType.ROCK
            else -> if (weather == WeatherPreset.HEAVY_RAIN || weather == WeatherPreset.LIGHT_RAIN) SurfaceType.MUD else SurfaceType.DIRT
        }
    }

    fun height(d: Float, lane: Float): Float {
        val s = RoadSplineNetwork.sampleAt(d)
        val x = s.x + s.rightX * lane
        val z = s.z + s.rightZ * lane
        return RoadSplineNetwork.terrainHeightAt(x, z, s, lane)
    }

    /** Same authoring dimensions and omissions as the main rendered city buildings. */
    data class Building(val d: Float, val lane: Float, val width: Float, val depth: Float, val hash: Int)
    fun cityBuilding(dInt: Int, side: Int): Building? {
        val d = dInt.toFloat()
        if (d < 22f || d >= RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 20f) return null
        val s = RoadSplineNetwork.sampleAt(d)
        if (!s.isUrbanStreet || s.hasTunnel || CityStreetNetwork.isJunction(d, 15f)) return null
        if (side > 0 && abs(d-YemenJourneys.HARBOUR_M)<115f || abs(d-YemenJourneys.GATE_M)<18f) return null
        val baseHash = ((dInt * 2654435761L) ushr 16).toInt() and 0x7fffffff
        val hash = (baseHash xor (dInt * if (side > 0) 257 else 149)) and 0x7fffffff
        val width = CityArchitectureCatalog.profile(s.regionId).buildingWidthM + hash % 4
        val lane = side * (s.widthM * .5f + 3.9f + width * .52f)
        if (TaizBoulevard.parkClearsBuilding(d,side)) return null
        if (SabirRoad.overlaps(d,lane,width*.5f+3f) || RegionalRoads.overlaps(d,lane,width*.5f+3f)) return null
        return Building(d,lane,width,12f+hash%6,hash)
    }

    private val buildings by lazy {
        (22..(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M.toInt()-20) step 22)
            .associateWith { d -> listOfNotNull(cityBuilding(d,-1),cityBuilding(d,1)) }
    }

    fun blocked(d: Float, lane: Float, radius: Float = 0f): Boolean =
        blockedStructure(d,lane,radius) || (RoadSplineNetwork.sampleAt(d).isUrbanStreet && CityLife.standBlocks(d,lane,radius))

    internal fun blockedStructure(d: Float, lane: Float, radius: Float = 0f): Boolean {
        if (!d.isFinite() || !lane.isFinite() || !radius.isFinite() || radius < 0f) return true
        if (d < 8f + radius || d > RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 15f - radius || abs(lane) > DRIVEABLE_HALF_WIDTH_M - radius) return true
        val s = RoadSplineNetwork.sampleAt(d)
        if (s.hasTunnel && abs(lane) > s.widthM*.5f - radius) return true
        if (!s.isUrbanStreet && abs(lane) < 35f) return false
        if (s.isUrbanStreet && TaizBoulevard.blocks(d,lane,radius,s.widthM)) return true
        val start = (floor((d-22f)/22f).toInt()*22).coerceAtLeast(22)
        for (di in start..(start+66) step 22) for (b in buildings[di].orEmpty()) {
            val side = if (b.lane>0f) 1 else -1
            if (abs(d-b.d)<b.depth*.5f+radius && abs(lane-b.lane)<b.width*.5f+radius) return true
            // Existing authored second-row blocks share the same deterministic placement.
            val bs = RoadSplineNetwork.sampleAt(b.d)
            val coastal = bs.regionId == RegionId.COASTAL_ROAD || bs.regionId == RegionId.TIHAMA_PLAINS
            val mosque = di % 264 == 0 && side == -1
            if (!mosque && b.hash % 8 != 0 && b.hash % 3 != 0 && di % 44 == 0 && !(coastal && side > 0)) {
                val second = side*(48f+b.hash%6)
                if (!SabirRoad.overlaps(b.d,second,10f) && !RegionalRoads.overlaps(b.d,second,10f) && abs(d-b.d)<b.depth*.65f+radius &&
                    abs(lane-second)<b.width*.64f+radius) return true
            }
        }
        return false
    }

    fun clearSegment(a: MapPoint, b: MapPoint, radius: Float): Boolean {
        if (!a.d.isFinite() || !a.l.isFinite() || !b.d.isFinite() || !b.l.isFinite() || !radius.isFinite() || radius < 0f) return false
        val length = a.distance(b)
        // Reject pathological requests instead of silently undersampling obstacles.
        if (!length.isFinite() || length > 500f) return false
        val steps = ceil(length / 0.75f).toInt().coerceAtLeast(1)
        return (1..steps).all { i ->
            val t = i.toFloat()/steps
            !blocked(a.d+(b.d-a.d)*t, a.l+(b.l-a.l)*t, radius)
        }
    }

    /** Find an unobstructed sequence back to the chosen road, never teleporting. */
    fun recoveryPath(from: MapPoint, preferred: MapPoint, radius: Float): List<MapPoint> {
        if (clearSegment(from,preferred,radius)) return listOf(preferred)
        val detour=RecoveryPathSearch.plan(from,preferred) { a,b -> clearSegment(a,b,radius) }
        if (detour.isNotEmpty()) return detour
        val candidates = mutableListOf<MapPoint>()
        for (offset in listOf(0f,12f,-12f,24f,-24f,40f,-40f,65f,-65f)) {
            val d = (preferred.d+offset).coerceIn(10f,RoadSplineNetwork.TOTAL_ROAD_LENGTH_M-20f)
            val lanes=mutableListOf(preferred.l,2.65f,-2.65f)
            RegionalRoads.at(d)?.let { branch -> lanes.add(branch.center(d)+1.65f); lanes.add(branch.center(d)-1.65f) }
            if (d in SabirRoad.start..SabirRoad.end) { lanes.add(SabirRoad.offset(d)+1.65f); lanes.add(SabirRoad.offset(d)-1.65f) }
            for (lane in lanes) if (isOnRoad(d,lane)) candidates.add(MapPoint(d,lane))
        }
        val direct = candidates.filter { clearSegment(from,it,radius) }.minByOrNull {
            from.distance(it)+.85f*preferred.distance(it)
        }
        if (direct != null) return listOf(direct)
        // Select an intermediate free point to move around building corners and entrance walls.
        val steps = listOf(-12f,-6f,0f,6f,12f)
        val intermediate=steps.flatMap { d -> steps.map { l -> MapPoint(from.d+d,from.l+l) } }
            .filter { from.distance(it)>3f && clearSegment(from,it,radius) }
            .minByOrNull { it.distance(preferred)+.12f*from.distance(it) } ?: from
        return listOf(intermediate)
    }

    fun recoveryTarget(from: MapPoint, preferred: MapPoint, radius: Float): MapPoint =
        recoveryPath(from,preferred,radius).firstOrNull() ?: from
}
