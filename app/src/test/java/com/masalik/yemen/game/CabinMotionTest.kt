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
    @Test fun manualLeverCrossesNeutralAndAllEightForwardPositionsAreDistinct() {
        val t = VehicleTelemetry(transmissionMode="manual",gear="2")
        val positions = (1..8).map { CabinMotion.gearTarget(t.copy(gear=it.toString())) }
        assertEquals(8, positions.distinct().size)
        assertEquals(positions[6], CabinMotion.gearTarget(t.copy(gear="L7")))
        assertEquals(positions[2], CabinMotion.gearTarget(t.copy(gear="D3")))
        val m = CabinMotion()
        val dt = 1f / 60f
        m.advance(t, dt)
        var crossed = false
        repeat(50) {
            val previousX = m.gearX
            m.advance(t.copy(gear="3"),dt)
            if (previousX != m.gearX) {
                assertEquals(0f, m.gearZ, 0f)
                crossed = true
            }
        }
        assertTrue(crossed)
        assertEquals(positions[2].first, m.gearX, 0f)
        assertEquals(positions[2].second, m.gearZ, 0f)
    }

    @Test fun automaticDriverOperatesThePhysicalManualGearAndClutch() {
        val car=VehiclePhysicsEngine()
        car.transmissionMode="manual"
        car.manualGearIndex=0
        val command=ControlInputs(throttle=.25f,automated=true,automatedGear=AutomaticShifterState.D)
        val engaged=car.step(1f/60f,command,null)
        assertEquals("1",engaged.gear)
        assertEquals("manual",engaged.transmissionMode)
        assertEquals(1f,engaged.clutch,0f)
        var settled=engaged
        repeat(30) { settled=car.step(1f/60f,command,null) }
        assertEquals(0f,settled.clutch,.001f)
        assertEquals(car.manualGearIndex.toString(),settled.gear)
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
    @Test fun handsMoveContinuouslyThroughEachRegripInBothDirections() {
        val m=CabinMotion()
        for(side in listOf(-1,1)) {
            val cabin=CabinLayout.COMMERCIAL
            var previous=m.wheelGrip(cabin,cabin.driverX,side,-540f)
            for(deg in -539..540) {
                val hand=m.wheelGrip(cabin,cabin.driverX,side,deg.toFloat())
                assertTrue("side=$side angle=$deg",length(previous,hand)<.022f)
                previous=hand
            }
        }
    }

    @Test fun seatedJointPreservesBothBoneLengthsAsTheControlMoves() {
        val hip=com.masalik.yemen.renderer.CabinPoint(0f,.77f,0f)
        val bend=com.masalik.yemen.renderer.CabinPoint(.1f,1f,.45f)
        for(i in 0..10) {
            val ankle=com.masalik.yemen.renderer.CabinPoint(.1f,.39f-i*.005f,.52f+i*.01f)
            val knee=CabinMotion.joint(hip,ankle,bend,.445f,.43f)
            assertEquals(.445f,length(hip,knee),.0001f)
            assertEquals(.43f,length(knee,ankle),.0001f)
        }
    }

    private fun length(a:com.masalik.yemen.renderer.CabinPoint,b:com.masalik.yemen.renderer.CabinPoint):Float {
        val x=a.x-b.x; val y=a.y-b.y; val z=a.z-b.z
        return kotlin.math.sqrt(x*x+y*y+z*z)
    }
}
