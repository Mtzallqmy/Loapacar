package com.masalik.yemen.game

import com.masalik.yemen.renderer.CabinLayout
import com.masalik.yemen.renderer.CabinMotion
import com.masalik.yemen.renderer.CabinGeometry
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class CabinMotionTest {
    @Test fun everyLayoutHasSeatsFloorAndFiniteMirrorSideGeometry() {
        for(layout in CabinLayout.entries) {
            assertTrue(layout.floorY<layout.seatBaseY)
            assertTrue(layout.seatBaseY<layout.seatY)
            for(side in listOf(-1,1)) {
                val geometry=CabinGeometry.bake(layout,side)
                assertTrue(geometry.values.all { it.size%24==0 && it.all { value -> value.isFinite() } })
                assertTrue(geometry.getValue(CabinGeometry.Material.CLOTH).size>5000)
            }
        }
    }
    @Test fun pedalsAndParkingLeverRespondToTelemetryWithoutUnboundedMotion() {
        val m=CabinMotion()
        val idle=VehicleTelemetry()
        val cabin=CabinLayout.SEDAN
        m.advance(idle,1f/60f)
        val rest=m.pedal(cabin,-cabin.driverX,.125f,m.gas)
        val parkingRest=m.parkingGrip(cabin,-1)
        repeat(60) { m.advance(idle.copy(throttle=1f,brake=.8f,clutch=.6f,handbrake=true),1f/60f) }
        val pressed=m.pedal(cabin,-cabin.driverX,.125f,m.gas)
        assertTrue(pressed.z>rest.z+.09f)
        assertTrue(pressed.y<rest.y)
        assertTrue(m.brake>.79f && m.clutch>.59f)
        assertTrue(m.parkingGrip(cabin,-1).y>parkingRest.y+.15f)
        repeat(60) { m.advance(idle,1f/60f) }
        assertTrue(m.gas<.01f && m.brake<.01f && m.parking<.01f)
    }
    @Test fun manualPatternAndAutomaticSelectorStayDistinct() {
        val t=VehicleTelemetry(transmissionMode="manual",gear="1")
        val first=CabinMotion.gearTarget(t)
        val second=CabinMotion.gearTarget(t.copy(gear="2"))
        val third=CabinMotion.gearTarget(t.copy(gear="3"))
        assertEquals(first.first,second.first,0f)
        assertTrue(first.second>second.second)
        assertTrue(third.first>first.first)
        val auto=VehicleTelemetry(autoShifter=AutomaticShifterState.D)
        assertNotEquals(CabinMotion.gearTarget(auto),CabinMotion.gearTarget(auto.copy(autoShifter=AutomaticShifterState.P)))
        val m=CabinMotion();m.advance(t,.016f);m.advance(t.copy(gear="2"),.016f)
        assertTrue(m.gearReach>.9f)
        repeat(120) { m.advance(t.copy(gear="2"),.016f) }
        assertEquals(0f,m.gearReach,0f)
    }
    @Test fun regrippingRemainsOnWheelAtFullLockAndForRightHandDrive() {
        val m=CabinMotion()
        for(cabin in CabinLayout.entries) for(side in listOf(-1,1)) for(angle in listOf(-450f,-360f,0f,360f,450f)) {
            val driverX=cabin.driverX*side
            val hand=m.wheelGrip(cabin,driverX,side,angle)
            assertTrue(abs(hand.x-driverX)<=cabin.wheelSize*.45f)
            assertTrue(abs(hand.y-cabin.wheelY)<=cabin.wheelSize*.45f)
            assertTrue(hand.z.isFinite())
        }
        assertTrue(CameraMode.CABIN_PASSENGER.isCabinView)
        assertTrue(CameraMode.CABIN_PEDALS.isCabinView)
        assertFalse(CameraMode.HOOD.isCabinView)
    }
}
