package com.masalik.yemen.renderer

import com.masalik.yemen.game.VehicleTelemetry
import com.masalik.yemen.game.VehicleId
import com.masalik.yemen.game.AutomaticShifterState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

internal data class CabinPoint(val x:Float,val y:Float,val z:Float) {
    fun mix(other:CabinPoint,t:Float)=CabinPoint(x+(other.x-x)*t,y+(other.y-y)*t,z+(other.z-z)*t)
}

/** Frame-smoothed, telemetry-driven physical control positions. No Android or GL dependencies. */
internal class CabinMotion {
    var gas=0f
        private set
    var brake=0f
        private set
    var clutch=0f
        private set
    var parking=0f
        private set
    var gearX=0f
        private set
    var gearZ=0f
        private set
    var gearReach=0f
        private set
    var parkingReach=0f
        private set
    private var lastGear=""
    private var lastParking=false
    private var lastVehicle:VehicleId?=null

    private fun finitePressure(value:Float)=if(value.isFinite()) value.coerceIn(0f,1f) else 0f
    fun advance(t:VehicleTelemetry,rawDt:Float) {
        val dt=if(rawDt.isFinite()) rawDt.coerceIn(0f,.10f) else 0f
        val k=(dt*15f).coerceAtMost(1f)
        val key=if(t.transmissionMode=="manual") "M"+t.gear else "A"+t.autoShifter.name
        val (gx,gz)=gearTarget(t)
        if(lastVehicle!=t.vehicleId) {
            lastVehicle=t.vehicleId
            lastGear=key; lastParking=t.handbrake
            gas=finitePressure(t.throttle);brake=finitePressure(t.brake);clutch=finitePressure(t.clutch)
            parking=if(t.handbrake) 1f else 0f;gearX=gx;gearZ=gz
            gearReach=0f;parkingReach=0f
            return
        }
        gas+=(finitePressure(t.throttle)-gas)*k
        brake+=(finitePressure(t.brake)-brake)*k
        clutch+=(finitePressure(t.clutch)-clutch)*k
        parking+=((if(t.handbrake) 1f else 0f)-parking)*k
        gearReach=(gearReach-dt*1.65f).coerceAtLeast(0f)
        parkingReach=(parkingReach-dt*1.65f).coerceAtLeast(0f)
        if(key!=lastGear) { lastGear=key; gearReach=1f }
        if(t.handbrake!=lastParking) {lastParking=t.handbrake;parkingReach=1f}
        // Move through the neutral cross-gate before entering another gear column.
        val travel=dt*.95f
        fun toward(value:Float,target:Float)=target.coerceIn(value-travel,value+travel)
        if(t.transmissionMode=="manual" && gearX!=gx) {
            gearZ=toward(gearZ,0f)
            if(gearZ==0f) gearX=toward(gearX,gx)
        } else {
            gearX=toward(gearX,gx)
            gearZ=toward(gearZ,gz)
        }
    }
    fun pedal(layout:CabinLayout,driverX:Float,offset:Float,pressure:Float)=
        CabinPoint(driverX+offset,layout.floorY+.185f-.055f*pressure,layout.dashDepth-.18f+.118f*pressure)

    fun gearKnob(layout:CabinLayout)=CabinPoint(gearX,layout.consoleY+.29f,layout.gearZ+gearZ)
    fun parkingGrip(layout:CabinLayout,driverSign:Int):CabinPoint {
        val angle=.10f+parking*.86f
        return CabinPoint(-driverSign*.055f,layout.consoleY+.035f+sin(angle)*.29f,layout.handbrakeZ+cos(angle)*.29f)
    }
    fun wheelGrip(layout:CabinLayout,driverX:Float,side:Int,wheelAngleDeg:Float):CabinPoint {
        // The hands alternate sliding back along the rim. Each hand holds its
        // point on the rotating wheel throughout the other hand's return stroke.
        val degrees=if(wheelAngleDeg.isFinite()) -wheelAngleDeg.coerceIn(-1080f,1080f)*side else 0f
        val cycle=floor((degrees-30f)/180f)
        val progress=((degrees-30f-cycle*180f)/55f).coerceIn(0f,1f)
        val slide=progress*progress*(3f-2f*progress)
        val phase=(degrees-(cycle+slide)*180f)*side*PI.toFloat()/180f
        val angle=phase+if(side<0) 2.48f else .66f
        val radius=layout.wheelSize*.439f
        val lx=radius*cos(angle);val ly=radius*sin(angle)
        return CabinPoint(driverX+lx,layout.wheelY+ly*.961f,layout.wheelZ+ly*.276f)
    }

    companion object {
        /** Place an elbow or knee in its bend plane using fixed bone lengths. */
        fun joint(root:CabinPoint,end:CabinPoint,bend:CabinPoint,upper:Float,lower:Float):CabinPoint {
            val dx=end.x-root.x; val dy=end.y-root.y; val dz=end.z-root.z
            val distance=sqrt(dx*dx+dy*dy+dz*dz)
            if(distance<.0001f) return root
            val ux=dx/distance; val uy=dy/distance; val uz=dz/distance
            val dot=bend.x*ux+bend.y*uy+bend.z*uz
            val bx=bend.x-dot*ux; val by=bend.y-dot*uy; val bz=bend.z-dot*uz
            val bendLength=sqrt(bx*bx+by*by+bz*bz)
            if(distance>=upper+lower || bendLength<.0001f) return root.mix(end,upper/(upper+lower))
            val along=((upper*upper-lower*lower+distance*distance)/(2f*distance)).coerceIn(-upper,upper)
            val outward=sqrt((upper*upper-along*along).coerceAtLeast(0f))/bendLength
            return CabinPoint(root.x+ux*along+bx*outward,root.y+uy*along+by*outward,root.z+uz*along+bz*outward)
        }

        fun gearTarget(t:VehicleTelemetry):Pair<Float,Float> {
            if(t.transmissionMode!="manual") return 0f to when(t.autoShifter) {
                AutomaticShifterState.P -> .102f
                AutomaticShifterState.R -> .038f
                AutomaticShifterState.N -> -.026f
                AutomaticShifterState.D -> -.098f
            }
            // Older recorded drives labeled automated manual gears D1 or L1.
            val n=t.gear.removePrefix("D").removePrefix("L").toIntOrNull()
            if(t.gear=="R") return .10f to -.10f
            if(n==null || n<1) return 0f to 0f
            val col=((n-1)/2).coerceIn(0,3)
            return (-.075f+col*.05f) to (if(n%2==1) .085f else -.085f)
        }
    }
}
