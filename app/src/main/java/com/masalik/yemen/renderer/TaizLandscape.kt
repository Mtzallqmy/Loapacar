package com.masalik.yemen.renderer

import com.masalik.yemen.game.TaizData
import com.masalik.yemen.game.TaizSector
import kotlin.math.*

/** Static triangles shared by all cameras. X west, Z south. */
internal object TaizLandscape {
    private class Mesh(capacity: Int) {
        val buffer = FloatArray(capacity * 8)
        var count = 0
        fun vertex(x:Float,y:Float,z:Float,nx:Float,ny:Float,nz:Float,u:Float,v:Float) {
            buffer[count++]=x; buffer[count++]=y; buffer[count++]=z
            buffer[count++]=nx; buffer[count++]=ny; buffer[count++]=nz
            buffer[count++]=u; buffer[count++]=v
        }
    }

    fun terrain(): FloatArray {
        val cols = 76
        val rows = 66
        val heights = FloatArray(cols*rows)
        fun x(i:Int) = 1100f-i*42f
        fun z(j:Int) = -390f+j*42f
        for (j in 0 until rows) for (i in 0 until cols) {
            val a = x(i)
            val b = z(j)
            var minSq = Float.MAX_VALUE
            var road = 0f
            for (k in TaizData.westCm.indices step 3) {
                val dx = a-TaizData.westCm[k]*.01f
                val dz = b-TaizData.southCm[k]*.01f
                if (dx*dx+dz*dz < minSq) {
                    minSq = dx*dx+dz*dz
                    road = TaizData.altitudeCm[k]*.01f-TaizSector.DATUM
                }
            }
            val y = TaizSector.ground(a,b)
            val blend = ((sqrt(minSq)-42f)/42f).coerceIn(0f,1f)
            heights[j*cols+i] = minOf(road-9f,y-4f)*(1f-blend)+y*blend
        }
        val mesh = Mesh((cols-1)*(rows-1)*6)
        fun v(i:Int,j:Int) {
            val ix = j*cols+i
            val dx = heights[ix+if(i>0) -1 else 0]-heights[ix+if(i<cols-1) 1 else 0]
            val dz = heights[ix+if(j>0) -cols else 0]-heights[ix+if(j<rows-1) cols else 0]
            mesh.vertex(x(i),heights[ix],z(j),-dx,84f,dz,x(i)*.036f,z(j)*.036f)
        }
        for(j in 0 until rows-1) for(i in 0 until cols-1) {
            v(i,j); v(i+1,j); v(i,j+1)
            v(i+1,j); v(i+1,j+1); v(i,j+1)
        }
        return mesh.buffer
    }

    fun buildings(): FloatArray {
        val mesh = Mesh(TaizData.buildings.sumOf { it.xz.size/2-1 }*9)
        for (b in TaizData.buildings) {
            val count = b.xz.size/2-1
            val fort = b.id == 545346278L
            fun x(i:Int) = b.xz[i*2].toFloat()
            fun z(i:Int) = b.xz[i*2+1].toFloat()
            val cx = (0 until count).sumOf { x(it).toDouble() }.toFloat()/count
            val cz = (0 until count).sumOf { z(it).toDouble() }.toFloat()/count
            val top = TaizSector.ground(cx,cz)+b.floors*3.25f
            for (i in 0 until count) {
                val dx=x(i+1)-x(i)
                val dz=z(i+1)-z(i)
                val length=hypot(dx,dz).coerceAtLeast(.01f)
                val side=if ((x(i)-cx)*dz-(z(i)-cz)*dx > 0f) 1f else -1f
                fun wall(k:Int, upper:Boolean) {
                    val ground=TaizSector.ground(x(k),z(k))
                    val y=if (fort) ground+13f else maxOf(top,ground+3f)
                    mesh.vertex(x(k),if(upper)y else ground-12f,z(k),side*dz/length,0f,-side*dx/length,
                        if(k==i)0f else length/10f,if(upper)0f else 2f)
                }
                wall(i,false);wall(i,true);wall(i+1,true)
                wall(i,false);wall(i+1,true);wall(i+1,false)
                if (!fort) {
                    mesh.vertex(cx,top,cz,0f,1f,0f,.5f,.5f)
                    for (k in i..i+1) mesh.vertex(x(k),maxOf(top,TaizSector.ground(x(k),z(k))+3f),z(k),0f,1f,0f,x(k)*.1f,z(k)*.1f)
                }
            }
        }
        return mesh.buffer.copyOf(mesh.count)
    }
}
