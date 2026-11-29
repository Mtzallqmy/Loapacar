package com.masalik.yemen.game

import kotlin.math.abs

/** Fictional scenic roads in the Yemen-inspired world. One source for geometry,
 * navigation, tire contact and terrain shaping; stations refer to the main spline. */
object RegionalRoads {
    data class Branch(val id: String, val nameAr: String, val surface: SurfaceType,
                      val bends: List<MapPoint>, val halfWidth: Float = 4.3f) {
        val start get() = bends.first().d
        val end get() = bends.last().d
        fun contains(d: Float) = d in start..end
        fun center(d: Float): Float {
            if (d <= start || d >= end) return 0f
            val i = bends.indexOfFirst { it.d >= d }
            val a = bends[i - 1]; val b = bends[i]
            val t = (d-a.d)/(b.d-a.d)
            return a.l + (b.l-a.l)*t*t*(3f-2f*t)
        }
        val points: List<MapPoint> by lazy {
            (start.toInt()..end.toInt() step 10).map { MapPoint(it.toFloat(), center(it.toFloat())) }
        }
        fun overlaps(d: Float, lane: Float, margin: Float = 0f) =
            contains(d) && abs(lane-center(d)) <= halfWidth + margin
        fun terrainBlend(d: Float, lane: Float): Float {
            if (!contains(d)) return 0f
            val clearance = abs(lane-center(d)) - halfWidth - 3f
            val u = (1f-clearance/12f).coerceIn(0f,1f)
            return u*u*(3f-2f*u)
        }
        val lengthM: Float get() = points.zipWithNext().sumOf { (a,b) -> a.distance(b).toDouble() }.toFloat()
    }

    private fun branch(id: String, label: String, surface: SurfaceType, vararg points: Pair<Int,Int>) =
        Branch(id,label,surface,points.map { MapPoint(it.first.toFloat(),it.second.toFloat()) })

    // Avoid the existing tunnel, bridge and dense urban meshes. All six join the
    // main route at both ends, and remain inside the driveable terrain strip.
    val all = listOf(
        branch("ibb_farms", "درب مزارع إب", SurfaceType.GRAVEL,
            4900 to 0, 4980 to -26, 5070 to -39, 5110 to -30, 5180 to 0),
        branch("rayhan_coffee", "طريق مزارع البن — وادي ريحان", SurfaceType.DIRT,
            5280 to 0, 5380 to -24, 5520 to -58, 5680 to -42, 5800 to -66, 5900 to -28, 5980 to 0),
        branch("samara_scenic", "طريق مطل نقيل سمارة", SurfaceType.GRAVEL,
            8810 to 0, 8920 to -29, 9080 to -57, 9220 to -42, 9360 to -64, 9490 to -25, 9580 to 0),
        branch("dhamar_rural", "الطريق الريفي — ذمار", SurfaceType.ASPHALT,
            12100 to 0, 12250 to -32, 12430 to -61, 12630 to -39, 12820 to -73,
            13040 to -53, 13220 to -32, 13370 to 0),
        branch("marib_oasis", "طريق واحة مأرب", SurfaceType.DIRT,
            17600 to 0, 17700 to -31, 17800 to -54, 17900 to -29, 17980 to 0),
        branch("tihama_palms", "درب نخيل تهامة", SurfaceType.GRAVEL,
            20560 to 0, 20650 to -28, 20730 to -43, 20800 to -29, 20890 to 0)
    )

    fun at(distanceM: Float): Branch? = all.firstOrNull { it.contains(distanceM) }
    fun overlaps(d: Float, lane: Float, margin: Float = 0f) = at(d)?.overlaps(d,lane,margin) == true
    fun terrainBlend(d: Float, lane: Float) = at(d)?.terrainBlend(d,lane) ?: 0f
}
