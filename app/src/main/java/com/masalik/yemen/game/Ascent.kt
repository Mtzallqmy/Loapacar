package com.masalik.yemen.game

import java.io.DataInputStream
import java.util.Base64
import java.util.zip.InflaterInputStream
import kotlin.math.*

/** A separate, directly selectable stage. No change to legacy save coordinates. */
internal object Ascent {
    const val CITY_END = 22000f
    const val START = 23000f
    const val END = START + 10500f
    fun lower(d: Float) = if (d >= START) START else 0f
    fun upper(d: Float) = if (d >= START) END else CITY_END
    fun local(d: Float) = d - lower(d)
    private fun unpack(data: String, n: Int): IntArray =
        DataInputStream(InflaterInputStream(Base64.getDecoder().decode(data).inputStream())).use { stream ->
            IntArray(n) { stream.readInt() }.also { require(stream.read() == -1) }
        }

    private val dem by lazy { unpack(AscentData.terrain,150*220) }
    fun ground(x: Float, z: Float): Float {
        val u = ((1603f-x)*3600f/108200f).coerceIn(0f,149f)
        val v = (130f-(2761f-z)*3600f/111200f).coerceIn(0f,219f)
        val i = min(148,u.toInt())
        val j = min(218,v.toInt())
        val a = j*150+i
        val p = dem[a]+(dem[a+1]-dem[a])*(u-i)
        val q = dem[a+150]+(dem[a+151]-dem[a+150])*(u-i)
        return p+(q-p)*(v-j)-TaizSector.DATUM
    }

    fun install(x:FloatArray,y:FloatArray,z:FloatArray,curve:FloatArray) {
        val first=(START/5).toInt()
        val last=(CITY_END/5).toInt()
        val data=unpack(AscentData.route,3*(x.size-first))
        for (i in first..x.lastIndex) {
            val j=3*(i-first)
            x[i]=data[j]*.01f
            z[i]=data[j+1]*.01f
            y[i]=data[j+2]*.01f-TaizSector.DATUM
            curve[i]=0f
            if (i>=first+2) {
                val turn=atan2(x[i]-x[i-1],z[i]-z[i-1])-atan2(x[i-1]-x[i-2],z[i-1]-z[i-2])
                curve[i-1]=atan2(sin(turn),cos(turn))/5f
            }
        }
        // Reserved (non-drivable) indices allow the existing contiguous lookup table
        // to support two disconnected maps. Keep both end tangents independent.
        val startSlope = y[first+1]-y[first]
        val endSlope = y[last]-y[last-1]
        for (i in last+1 until first) {
            val t=(i-last).toFloat()/(first-last)
            val u=1f-t
            val k=t*t*(3-2*t)
            x[i]=x[last]+(x[first]-x[last])*k
            z[i]=z[last]+(z[first]-z[last])*k
            y[i]=y[last]+(y[first]-y[last])*k+t*u*(first-last)*(u*endSlope-t*startSlope)
            curve[i]=0f
        }
    }
}
