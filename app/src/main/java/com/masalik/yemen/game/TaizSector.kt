package com.masalik.yemen.game

import java.util.Base64
import java.util.zip.InflaterInputStream
import kotlin.math.*

/** Local west/south axes. Origin 13.55 + 2761/111200 N, 44 + 1603/108200 E. */
internal object TaizSector {
    const val END = 2400f
    const val DATUM = 1240f
    private val dem by lazy {
        val raw = InflaterInputStream(Base64.getDecoder().decode(TaizData.relief).inputStream()).use { it.readBytes() }
        require(raw.size == 125 * 105 * 2)
        IntArray(raw.size / 2) { (raw[2*it].toInt() shl 8) + (raw[2*it+1].toInt() and 255) }
    }

    fun ground(x: Float, z: Float): Float {
        val u = ((1603f-x)*3600f/108200f - 15f).coerceIn(0f,124f)
        val v = (105f-(2761f-z)*3600f/111200f).coerceIn(0f,104f)
        val i = u.toInt().coerceAtMost(123)
        val j = v.toInt().coerceAtMost(103)
        val a = j*125+i
        val p = dem[a]+(dem[a+1]-dem[a])*(u-i)
        val q = dem[a+125]+(dem[a+126]-dem[a+125])*(u-i)
        return p+(q-p)*(v-j)-DATUM
    }

    fun apply(x: FloatArray, y: FloatArray, z: FloatArray, curve: FloatArray) {
        val end = TaizData.westCm.lastIndex
        val delta = TaizData.altitudeCm[end]*.01f-DATUM-y[end]
        for (i in 0..end) {
            x[i] = TaizData.westCm[i]*.01f
            z[i] = TaizData.southCm[i]*.01f
            y[i] = TaizData.altitudeCm[i]*.01f-DATUM
            if (i >= 2) {
                val da = atan2(x[i]-x[i-1], z[i]-z[i-1])-atan2(x[i-1]-x[i-2], z[i-1]-z[i-2])
                curve[i-1] = atan2(sin(da),cos(da))/5f
            }
        }
        // Continue on the old fictional route, easing the bearing and altitude
        // without scaling the mapped sector or changing later mission distances.
        val bearing = atan2(x[end]-x[end-1], z[end]-z[end-1])
        val slope = (y[end]-y[end-1])/5f
        val span = 400f
        val join = end + 80
        val exitY = y[join]+delta
        val exitSlope = (y[join+1]-y[join-1])/10f
        var a = bearing
        var prevX = 0f
        var prevZ = 0f
        for (i in end+1..x.lastIndex) {
            val originalX = x[i]
            val originalZ = z[i]
            val d = (i-end)*5f
            val t = (d/span).coerceAtMost(1f)
            val k = t*t*(3f-2f*t)
            val direction = if (i == end+1) bearing else atan2(originalX-prevX,originalZ-prevZ)
            val next = bearing + (direction-bearing)*k
            curve[i-1] = (next-a)/5f
            a = next
            x[i] = x[i-1]+5f*sin(a)
            z[i] = z[i-1]+5f*cos(a)
            prevX = originalX
            prevZ = originalZ
            if (i <= join) {
                y[i] = y[end] + (exitY-y[end])*k + t*(1f-t)*span*((1f-t)*slope-t*exitSlope)
            } else {
                val blend = ((i-join)*5f/8000f).coerceAtMost(1f)
                y[i] += delta*(1f-blend*blend*(3f-2f*blend))
            }
        }
    }
}
