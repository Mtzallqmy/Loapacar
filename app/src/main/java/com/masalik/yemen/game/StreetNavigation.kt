package com.masalik.yemen.game

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot

data class MapPoint(val d: Float, val l: Float) {
    fun distance(p: MapPoint) = hypot(d-p.d,l-p.l)
}
data class MapStreet(val a: MapPoint, val b: MapPoint) {
    fun project(p: MapPoint): MapPoint {
        val x = b.d-a.d
        val y = b.l-a.l
        val lengthSquared = x*x+y*y
        if (lengthSquared < .000001f) return a
        val t = (((p.d-a.d)*x + (p.l-a.l)*y)/lengthSquared).coerceIn(0f,1f)
        return MapPoint(a.d+x*t,a.l+y*t)
    }
}
/** The cross streets, service lanes and regional road share the collision network's coordinates. */
object StreetNavigation {
    val streets: List<MapStreet> by lazy {
        val main = sortedSetOf(0f, RoadSplineNetwork.TOTAL_ROAD_LENGTH_M)
        buildList {
            main.add(SabirRoad.start)
            main.add(SabirRoad.end)
            SabirRoad.points.zipWithNext { a,b -> add(MapStreet(a,b)) }
            for (branch in RegionalRoads.all) {
                main.add(branch.start)
                main.add(branch.end)
                branch.points.zipWithNext { a,b -> add(MapStreet(a,b)) }
            }
            val districts=CityStreetNetwork.districts
            val junctions=districts.flatMap { it.junctionsM }.distinct().sorted()
            main.addAll(junctions)
            for (side in listOf(-CityStreetNetwork.SIDE_STREET_OFFSET_M,CityStreetNetwork.SIDE_STREET_OFFSET_M)) {
                junctions.forEach { add(MapStreet(MapPoint(it,0f),MapPoint(it,side))) }
                // Split an overlapping service road at every actual junction,
                // ensuring all visually connected intersections are navigable.
                junctions.zipWithNext { a,b ->
                    if(districts.any { a>=it.junctionsM.first() && b<=it.junctionsM.last() })
                        add(MapStreet(MapPoint(a,side),MapPoint(b,side)))
                }
            }
            main.zipWithNext { a,b -> add(MapStreet(MapPoint(a,0f),MapPoint(b,0f))) }
        }
    }
    private val segmentLengths by lazy { streets.associateWith { measuredLength(it.a, it.b) } }

    // Measure in the same three-dimensional coordinates as the rendered road.
    private fun measuredLength(a: MapPoint, b: MapPoint): Float {
        val steps = kotlin.math.ceil(abs(b.d - a.d) / 5f).toInt().coerceAtLeast(1)
        var length = 0f
        var x = 0f
        var y = 0f
        var z = 0f
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val road = RoadSplineNetwork.sampleAt(a.d + (b.d - a.d) * f)
            val lane = a.l + (b.l - a.l) * f
            val px = road.x + road.rightX * lane
            val pz = road.z + road.rightZ * lane
            val py = RoadSplineNetwork.terrainHeightAt(px, pz, road, lane)
            if (i > 0) length += hypot(hypot(px - x, pz - z), py - y)
            x = px
            y = py
            z = pz
        }
        return length
    }

    fun distanceMetres(a: MapPoint, b: MapPoint): Float {
        if (a == b) return 0f
        return segmentLengths[MapStreet(a,b)] ?: segmentLengths[MapStreet(b,a)] ?: measuredLength(a,b)
    }

    fun distanceMetres(path: List<MapPoint>): Float {
        var total = 0f
        for (i in 1 until path.size) {
            val a = path[i - 1]
            val b = path[i]
            total += distanceMetres(a,b)
        }
        return total
    }

    private fun adjacency(delivery: Boolean): Map<MapPoint,List<MapPoint>> {
        val graph = mutableMapOf<MapPoint,MutableList<MapPoint>>()
        for (edge in streets) {
            if (delivery && MarketDelivery.blocks(edge)) continue
            graph.getOrPut(edge.a) { mutableListOf() }.add(edge.b)
            graph.getOrPut(edge.b) { mutableListOf() }.add(edge.a)
        }
        return graph
    }
    private val openGraph by lazy { adjacency(false) }
    private val deliveryGraph by lazy { adjacency(true) }

    fun route(start: MapPoint, goal: MapPoint, deliveryActive: Boolean=false): List<MapPoint> {
        if (!start.d.isFinite() || !start.l.isFinite() || !goal.d.isFinite() || !goal.l.isFinite()) return emptyList()
        if (deliveryActive && MarketDelivery.inBay(goal.d,goal.l)) return emptyList()
        val source = streets.minBy { it.project(start).distance(start) }
        val dest = streets.minBy { it.project(goal).distance(goal) }
        val from = source.project(start)
        val to = dest.project(goal)
        fun connects(a: MapPoint,b: MapPoint): Boolean =
            !deliveryActive || !MarketDelivery.blocks(MapStreet(a,b))
        if (source == dest && connects(from,to)) return listOf(start,from,to,goal)
        val edges = mutableMapOf<MapPoint,MutableList<MapPoint>>()
        fun link(a: MapPoint,b: MapPoint) {
            if (!connects(a,b)) return
            edges.getOrPut(a) { mutableListOf() }.add(b)
            edges.getOrPut(b) { mutableListOf() }.add(a)
        }
        val graph = if (deliveryActive) deliveryGraph else openGraph
        link(from,source.a); link(from,source.b); link(to,dest.a); link(to,dest.b)
        val cost = mutableMapOf(from to 0f)
        val prev = mutableMapOf<MapPoint,MapPoint>()
        val queue = PriorityQueue<Pair<MapPoint,Float>>(compareBy { it.second })
        queue.add(from to 0f)
        while (!queue.isEmpty()) {
            val (p,g) = queue.remove()
            if (p == to) break
            if (g > cost.getValue(p)) continue
            fun relax(q: MapPoint) {
                val next = g + distanceMetres(p,q)
                if (next < (cost[q] ?: Float.POSITIVE_INFINITY)) {
                    cost[q]=next; prev[q]=p; queue.add(q to next)
                }
            }
            graph[p]?.forEach(::relax)
            edges[p]?.forEach(::relax)
        }
        val reverse = mutableListOf(goal,to)
        var point = to
        while (point != from) { point = prev[point] ?: return emptyList(); reverse.add(point) }
        reverse.add(start)
        return reverse.asReversed()
    }
}
