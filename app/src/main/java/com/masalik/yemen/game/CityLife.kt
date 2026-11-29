package com.masalik.yemen.game

import kotlin.math.abs

/** Authored, fictional market layouts shared by the simulation and renderer. */
enum class MarketGoods { PRODUCE, COFFEE_SPICES, TEXTILES, FISH, GROCERIES }
enum class CitizenActivity { WALKING, SHOPPING, SELLING, CARRYING, WAITING, RESTING, CROSSING }

data class MarketStand(val station: Float, val lane: Float, val goods: MarketGoods, val seed: Int) {
    val opensAt = if (goods == MarketGoods.FISH || goods == MarketGoods.PRODUCE) 5f else 7f
    val closesAt = if (goods == MarketGoods.FISH) 15f else 22f
    val vendorLane = lane - 1.15f
    val customerLane = lane + 1.05f
    fun open(hour: Float) = CityLife.clock(hour) in opensAt..<closesAt
}

data class CityParkingBay(val labelAr: String,val position: MapPoint)

object CityLife {
    val stands: List<MarketStand> by lazy {
        RoadSplineNetwork.YEMEN_CITY_HUBS.flatMapIndexed { index, hub ->
            (-3..3).mapNotNull { slot ->
                val d = hub.distanceM + slot*16f
                val s = RoadSplineNetwork.sampleAt(d)
                if (!s.isUrbanStreet || s.hasTunnel || CityStreetNetwork.isJunction(d, 13f)) return@mapNotNull null
                val lane = -(s.widthM*.5f+3.30f)
                if (TerrainDriving.blockedStructure(d,lane,.65f) || TerrainDriving.blockedStructure(d,lane-1.15f,.30f)) return@mapNotNull null
                val seed = index*17+slot+3
                val coastal = s.regionId == RegionId.COASTAL_ROAD || s.regionId == RegionId.TIHAMA_PLAINS
                val goods = if (coastal && slot%3==0) MarketGoods.FISH else
                    listOf(MarketGoods.PRODUCE,MarketGoods.COFFEE_SPICES,MarketGoods.TEXTILES,MarketGoods.GROCERIES)[(seed and Int.MAX_VALUE)%4]
                MarketStand(d,lane,goods,seed)
            }
        }.distinctBy { it.station.toInt() }
    }

    val parkingBays: List<CityParkingBay> by lazy {
        CityStreetNetwork.districts.mapNotNull { district ->
            val (a,b)=district.junctionsM.zipWithNext().maxBy { it.second-it.first }
            val d=(a+b)*.5f
            val lane=CityStreetNetwork.SIDE_STREET_OFFSET_M+2.5f
            if (TerrainDriving.blockedStructure(d,lane,1.1f)) return@mapNotNull null
            val city=RoadSplineNetwork.YEMEN_CITY_HUBS.minBy { abs(it.distanceM-district.centerM) }
            CityParkingBay("موقف ${city.nameAr.substringBefore('—').trim()}",MapPoint(d,lane))
        }.distinctBy { it.position }
    }

    fun standBlocks(d:Float,l:Float,radius:Float) = stands.any { abs(it.station-d)<1.7f+radius && abs(it.lane-l)<.72f+radius }

    fun clock(hour: Float): Float = if (hour.isFinite()) ((hour%24f)+24f)%24f else 9f

    /** Morning commute, a quieter midday, evening commerce and sparse late night. */
    fun attendance(hour: Float): Float = when (clock(hour)) {
        in 5f..<8f -> .72f
        in 8f..<13f -> .95f
        in 13f..<16f -> .64f
        in 16f..<22f -> 1f
        else -> .22f
    }

    fun present(id: Int, hour: Float, density: Float=1f): Boolean = ((id*47L+13L)%100L)/100f < attendance(hour)*density

    fun clearSidewalk(d: Float, l: Float): Boolean = !TerrainDriving.blocked(d,l,.30f)
}
