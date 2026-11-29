package com.masalik.yemen.game

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.sqrt

/** Bounded local A* in the game's map plane. A vehicle-sized swept-clearance
 * predicate is checked on every edge, including diagonal edges and final smoothing. */
internal object RecoveryPathSearch {
    private const val CELL_M = 4f
    private const val MAX_CELL = 40
    private const val MAX_EXPANSIONS = 2400
    private data class Cell(val x: Int, val y: Int)
    private data class Visit(val cell: Cell, val cost: Float, val estimate: Float)

    fun plan(from: MapPoint, goal: MapPoint, clear: (MapPoint,MapPoint) -> Boolean): List<MapPoint> {
        if (!from.d.isFinite() || !from.l.isFinite() || !goal.d.isFinite() || !goal.l.isFinite()) return emptyList()
        if (from.distance(goal)>CELL_M*MAX_CELL) return emptyList()
        if (clear(from,goal)) return listOf(goal)
        val origin=Cell(0,0)
        fun point(c: Cell) = MapPoint(from.d+c.x*CELL_M,from.l+c.y*CELL_M)
        val costs=mutableMapOf(origin to 0f)
        val parents=mutableMapOf<Cell,Cell>()
        val queue=PriorityQueue<Visit>(compareBy<Visit> { it.estimate }.thenBy { it.cost })
        queue.add(Visit(origin,0f,from.distance(goal)))
        var expanded=0
        while (queue.isNotEmpty() && expanded<MAX_EXPANSIONS) {
            val current=queue.remove()
            if (current.cost>costs.getValue(current.cell)+.001f) continue
            expanded++
            val here=point(current.cell)
            if (here.distance(goal)<=CELL_M*2f && clear(here,goal)) {
                val reverse=mutableListOf(goal)
                var cursor=current.cell
                while (cursor!=origin) {
                    reverse.add(point(cursor))
                    cursor=parents[cursor] ?: return emptyList()
                }
                val raw=reverse.asReversed()
                // Greedy line-of-sight simplification avoids the usual 45-degree
                // stair-step grid steering without cutting across an obstacle.
                val smooth=mutableListOf<MapPoint>()
                var anchor=from
                var first=0
                while (first<raw.size) {
                    var last=raw.lastIndex
                    while (last>first && !clear(anchor,raw[last])) last--
                    if (!clear(anchor,raw[last])) return emptyList()
                    anchor=raw[last]
                    smooth.add(anchor)
                    first=last+1
                }
                return smooth
            }
            for (dx in -1..1) for (dy in -1..1) {
                if (dx==0 && dy==0) continue
                val next=Cell(current.cell.x+dx,current.cell.y+dy)
                if (abs(next.x)>MAX_CELL || abs(next.y)>MAX_CELL) continue
                val there=point(next)
                val cost=current.cost+CELL_M*(if (dx!=0 && dy!=0) sqrt(2f) else 1f)
                if (cost >= (costs[next] ?: Float.POSITIVE_INFINITY) || !clear(here,there)) continue
                costs[next]=cost
                parents[next]=current.cell
                queue.add(Visit(next,cost,cost+there.distance(goal)))
            }
        }
        return emptyList()
    }
}
