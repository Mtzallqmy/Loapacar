package com.masalik.yemen.renderer

import com.masalik.yemen.game.Ascent
import com.masalik.yemen.game.RoadSplineNetwork
import kotlin.math.*

/** Fixed terrain grid. Cut a bed around every switchback, including adjacent decks. */
internal object AscentLandscape {
    private const val W=119
    private const val H=184
    private const val STEP=30f
    private fun x(i:Int)=i*STEP-2320f
    private fun z(j:Int)=j*STEP-650f
    private val bed by lazy {
        val map=FloatArray(W*H){Float.POSITIVE_INFINITY}
        for (s in RoadSplineNetwork.getAllSamples()) {
            if(s.distanceM<Ascent.START) continue
            val i0=((s.x-x(0))/STEP).roundToInt()
            val j0=((s.z-z(0))/STEP).roundToInt()
            for(j in j0-2..j0+2) for(i in i0-2..i0+2) {
                if(j !in 0 until H || i !in 0 until W) continue
                val gap=hypot(x(i)-s.x,z(j)-s.z)
                val k=i+j*W
                map[k]=min(map[k],s.y-6.9f+max(0f,gap-36f)*.86f)
            }
        }
        map
    }
    private val elevation by lazy {
        FloatArray(W*H){ min(bed[it],Ascent.ground(x(it%W),z(it/W))) }
    }

    // Match the two rendered triangles rather than the uncut bilinear DEM.
    fun heightAt(east: Float, north: Float): Float {
        val u=((east-x(0))/STEP).coerceIn(0f,W-1f)
        val v=((north-z(0))/STEP).coerceIn(0f,H-1f)
        val i=min(W-2,u.toInt())
        val j=min(H-2,v.toInt())
        val f=u-i
        val g=v-j
        val k=i+j*W
        return if(f+g<=1f) elevation[k]*(1-f-g)+elevation[k+1]*f+elevation[k+W]*g
        else elevation[k+W+1]*(f+g-1)+elevation[k+1]*(1-g)+elevation[k+W]*(1-f)
    }

    private val lots=mutableMapOf<Pair<Float,Float>,Boolean>()
    fun clearOfRoad(x: Float,z: Float):Boolean = lots.getOrPut(x to z) {
        RoadSplineNetwork.getAllSamples().none {
            it.distanceM>=Ascent.START && (it.x-x)*(it.x-x)+(it.z-z)*(it.z-z)<16f*16f
        }
    }
    fun terrain():FloatArray {
        val mesh=FloatArray((W-1)*(H-1)*48)
        var k=0
        fun v(i:Int,j:Int) {
            val q=i+j*W
            mesh[k++]=x(i); mesh[k++]=elevation[q]; mesh[k++]=z(j)
            mesh[k++]=elevation[q-if(i>0)1 else 0]-elevation[q+if(i<W-1)1 else 0]
            mesh[k++]=2*STEP
            mesh[k++]=elevation[q-if(j>0)W else 0]-elevation[q+if(j<H-1)W else 0]
            mesh[k++]=x(i)*.055f; mesh[k++]=z(j)*.055f
        }
        for (j in 0 until H-1) for(i in 0 until W-1) {
            v(i,j);v(i,j+1);v(i+1,j)
            v(i+1,j);v(i,j+1);v(i+1,j+1)
        }
        return mesh
    }

    // Distant, illustrative masonry houses. Keep the road cut and mapped castle free.
    fun houses():FloatArray {
        val mesh=FloatArray(1900*30*8)
        var k=0
        val random=kotlin.random.Random(3917)
        for (j in 1 until H-1) for(i in 1 until W-1) {
            if (bed[j*W+i].isFinite() || random.nextFloat() > (if(j<74) .205f else .036f)) continue
            val a=x(i);val b=z(j)
            if (hypot(a-198f,b-882f)<205f || k+240>mesh.size) continue
            val ground=Ascent.ground(a,b)
            val w=random.nextInt(4,9).toFloat()
            val l=random.nextInt(4,8).toFloat()
            val top=ground+random.nextInt(2,6)*3.2f
            fun face(x0:Float,z0:Float,x1:Float,z1:Float) {
                fun v(x:Float,z:Float,y:Float,u:Float) {
                    mesh[k++]=x;mesh[k++]=y;mesh[k++]=z
                    mesh[k++]=z1-z0;mesh[k++]=0f;mesh[k++]=x0-x1
                    mesh[k++]=u;mesh[k++]=(top-y)*.15f
                }
                val bottom=ground-11f
                v(x0,z0,bottom,0f);v(x0,z0,top,0f);v(x1,z1,top,1f)
                v(x1,z1,top,1f);v(x1,z1,bottom,1f);v(x0,z0,bottom,0f)
            }
            face(a-w,b-l,a+w,b-l);face(a+w,b-l,a+w,b+l)
            face(a+w,b+l,a-w,b+l);face(a-w,b+l,a-w,b-l)
            fun roof(x:Float,z:Float) {
                mesh[k++]=x;mesh[k++]=top;mesh[k++]=z
                mesh[k++]=0f;mesh[k++]=1f;mesh[k++]=0f
                mesh[k++]=.01f;mesh[k++]=.01f
            }
            roof(a-w,b-l);roof(a-w,b+l);roof(a+w,b+l)
            roof(a-w,b-l);roof(a+w,b+l);roof(a+w,b-l)
        }
        return mesh.copyOf(k)
    }
}
