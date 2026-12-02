package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class LivingYemenTest {
    @Test fun approachingTrafficCannotPassThroughAStoppedPlayer() {
        val world=LivingWorldSimulation().apply { trafficVehicles = emptyList(); pedestrians = emptyList() }
        val car=TrafficVehicleAgent(99,1390f,15f,15f,1,2.65f,type=TrafficVehicleType.TRUCK,colorR=.5f,colorG=.5f,colorB=.5f)
        world.trafficVehicles = listOf(car)
        repeat(450) {
            world.update(1f/60f,1420f,2.65f,0f,0f,WeatherPreset.CLEAR,10f,5.24f,1.87f,0f)
            assertTrue(car.distanceM<=1420f-(5.24f+6.35f)*.5f+.01f)
            assertFalse(world.trafficOccupies(1420f,2.65f,5.24f*.5f,1.87f*.5f))
        }
        assertEquals(0f,TrafficFlow.clearAdvance(1f,3f,5f),0f)
        assertEquals(.2f,TrafficFlow.clearAdvance(1f,5.2f,5f),.0001f)
    }
    @Test fun independentControllerAndTouchAxesReleaseWithoutSticking() {
        val hud=HudCustomizationSettings(acceleratorSensitivity=1.2f,brakeSensitivity=.8f)
        val touch=ControlInputs(throttle=.5f,steer=-.3f)
        val mixed=DriverInputMixer.mix(touch,ControllerAxes(.6f,0f,.7f),true,hud)
        assertEquals(.6f,mixed.steer,.0001f)
        assertEquals(.6f,mixed.throttle,.0001f)
        assertEquals(.56f,mixed.brake,.0001f)
        assertTrue(mixed.handbrake)
        val released=DriverInputMixer.mix(touch,ControllerAxes(),false,hud)
        assertEquals(-.3f,released.steer,.0001f)
        assertEquals(0f,released.brake,.0001f)
        assertFalse(released.handbrake)
        assertEquals(ControllerAxes(),ControllerAxes.sanitize(Float.NaN,Float.POSITIVE_INFINITY,Float.NaN))
    }
    @Test fun starterIsGrantedWithoutChangingExistingGarage() {
        val owned=listOf(VehicleId.BARQ,VehicleId.SHAHIQ)
        val upgraded=VehicleFleetCatalog.grantStarterVehicles(owned)
        assertTrue(upgraded.containsAll(owned))
        assertTrue(VehicleId.LC79_2024 in upgraded)
        assertEquals(upgraded,VehicleFleetCatalog.grantStarterVehicles(upgraded))
        assertEquals(0,VehicleFleetCatalog.specOf(VehicleId.LC79_2024).unlockPriceCoins)
    }

    @Test fun newStarterAndExpandedFleetHaveUniqueCalibration() {
        assertEquals(18,LivingFleet.specs.size)
        assertEquals(18,LivingFleet.specs.map { listOf(it.bodyLengthM,it.bodyWidthM,it.bodyHeightM,it.wheelbaseM) }.toSet().size)
        assertEquals(18,LivingFleet.specs.map { Powertrain.forVehicle(it.id) }.toSet().size)
    }

    @Test fun trafficPlacementHasNoEndpointPileups() {
        for(center in listOf(28f,RoadSplineNetwork.TOTAL_ROAD_LENGTH_M-23f)) {
            val occupied=mutableListOf<Float>()
            repeat(10) {
                val d=TrafficFlow.spawnStation(center,if(center<100f) -1 else 1,occupied)
                assertNotNull(d)
                assertTrue(abs(d!!-center)>=235f)
                assertTrue(occupied.none { abs(it-d)<15f })
                occupied.add(d)
            }
        }
        val sim=LivingWorldSimulation()
        for(lane in listOf(-1,1)) {
            val ds=sim.trafficVehicles.filter { it.direction==lane }.map { it.distanceM }.sorted()
            assertTrue(ds.zipWithNext().all { (a,b) -> b-a>=15f })
        }
        sim.configureTraffic(TrafficDensity.LIGHT,180f)
        assertEquals(TrafficDensity.LIGHT.vehicleCount,sim.trafficVehicles.size)
        sim.configureTraffic(TrafficDensity.BUSY,180f)
        assertEquals(TrafficDensity.BUSY.vehicleCount,sim.trafficVehicles.size)
    }

    @Test fun commercialLifeFollowsDayAndNightAndStandsStayOutsideBuildings() {
        assertTrue(CityLife.stands.isNotEmpty())
        assertTrue(CityLife.stands.map { it.goods }.toSet().size>=3)
        assertTrue(CityLife.attendance(18f)>CityLife.attendance(2f))
        for(stand in CityLife.stands) {
            assertFalse(TerrainDriving.blockedStructure(stand.station,stand.lane,.65f))
            assertTrue(TerrainDriving.blocked(stand.station,stand.lane,.65f))
            assertTrue(stand.open(10f))
            assertFalse(stand.open(23f))
        }
        val stand=CityLife.stands.first()
        val sim=LivingWorldSimulation().apply { trafficVehicles = emptyList() }
        sim.update(.1f,stand.station,2.65f,0f,0f,WeatherPreset.CLEAR,10f)
        assertTrue(sim.pedestrians.any { it.market==stand && it.visible && it.activity==CitizenActivity.SELLING })
        sim.update(.1f,stand.station,2.65f,0f,1f,WeatherPreset.CLEAR,23f)
        assertTrue(sim.pedestrians.filter { it.market==stand }.none { it.visible })
    }

    @Test fun parkingBaysAreOnTheNetworkAndHaveNavigableEntrances() {
        assertTrue(CityLife.parkingBays.size>=5)
        for(bay in CityLife.parkingBays) {
            assertTrue(TerrainDriving.isOnRoad(bay.position.d,bay.position.l))
            assertFalse(TerrainDriving.blocked(bay.position.d,bay.position.l,1f))
            assertTrue(StreetNavigation.route(MapPoint(bay.position.d-30f,2.65f),bay.position).isNotEmpty())
        }
    }

    @Test fun crossingCompletesAndDoesNotImmediatelyRepeatDuringTheSameSignalCycle() {
        val sim=LivingWorldSimulation().apply { trafficVehicles = emptyList() }
        val signal=sim.trafficSignals.first()
        val ped=sim.pedestrians.first { it.intersectionId==signal.def.id }
        var last=ped.walkDir
        val completed=mutableSetOf<Int>()
        repeat(400) {
            sim.update(.2f,signal.def.distanceM-60f,2.65f,0f,0f,WeatherPreset.CLEAR,10f)
            if(last!=ped.walkDir) {
                assertTrue(completed.add(ped.crossingCycle))
                last=ped.walkDir
            }
        }
        assertTrue(completed.isNotEmpty())
    }

    @Test fun newCoastalDestinationsAreConnectedToTheExistingWorld() {
        assertTrue(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M>27000f)
        for(id in listOf("city_turba","city_seiyun","city_lahj","city_ras_ara","city_mukalla")) {
            val hub=RoadSplineNetwork.YEMEN_CITY_HUBS.first { it.id==id }
            assertTrue(RoadSplineNetwork.sampleAt(hub.distanceM).isUrbanStreet)
            val goal=MapPoint(hub.distanceM,2.65f)
            val route=StreetNavigation.route(MapPoint(180f,2.65f),goal)
            assertTrue(route.isNotEmpty())
            assertEquals(goal,route.last())
        }
    }
}
