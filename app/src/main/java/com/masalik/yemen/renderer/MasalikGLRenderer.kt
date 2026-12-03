package com.masalik.yemen.renderer

import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.masalik.yemen.game.SabirRoad
import com.masalik.yemen.game.RegionalRoads
import com.masalik.yemen.game.YemenJourneys
import com.masalik.yemen.game.QuayHumps
import com.masalik.yemen.game.AtmosphereSnapshot
import com.masalik.yemen.game.BullbarStyle
import com.masalik.yemen.game.CameraMode
import com.masalik.yemen.game.DriverSeatSide
import com.masalik.yemen.game.HeadlightBeamMode
import com.masalik.yemen.game.LivingWorldSimulation
import com.masalik.yemen.game.PaintFinishType
import com.masalik.yemen.game.PedestrianAgent
import com.masalik.yemen.game.GoatAgent
import com.masalik.yemen.game.PedestrianStyle
import com.masalik.yemen.game.CityLife
import com.masalik.yemen.game.CitizenActivity
import com.masalik.yemen.game.MarketGoods
import com.masalik.yemen.game.LivingFleet
import com.masalik.yemen.game.StreetFront
import com.masalik.yemen.game.CityArchitectureCatalog
import com.masalik.yemen.game.PickupAccessoryType
import com.masalik.yemen.game.RegionId
import com.masalik.yemen.game.ReplayCameraAngle
import com.masalik.yemen.game.RoadSample
import com.masalik.yemen.game.RoadSplineNetwork
import com.masalik.yemen.game.SteeringWheelStyle
import com.masalik.yemen.game.SurfaceType
import com.masalik.yemen.game.TrafficSignalPhase
import com.masalik.yemen.game.TrafficVehicleType
import com.masalik.yemen.game.VehicleCustomization
import com.masalik.yemen.game.VehicleFleetCatalog
import com.masalik.yemen.game.VehicleId
import com.masalik.yemen.game.VehicleTelemetry
import com.masalik.yemen.game.WeatherPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MasalikGLRenderer(
    private val assets: android.content.res.AssetManager,
    private val onFirstFrame: () -> Unit = {},
    private val renderScale: () -> Float = { 1f },
    private val onFramePresented:(RenderFrameSnapshot)->Unit={},
    private val onStepFrame: (dtSec: Float) -> RenderFrameSnapshot
) : GLSurfaceView.Renderer {

    private val canopies = mutableMapOf<Coachwork.Profile, Map<Coachwork.Material, GpuMesh>>()
    private val trafficCanopies=mutableMapOf<Coachwork.Profile,Map<Coachwork.Material,GpuMesh>>()
    private val bodies = mutableMapOf<Pair<VehicleId, Boolean>, GpuMesh>()

    private fun fleetShell(id:VehicleId,lowDetail:Boolean):GpuMesh = bodies.getOrPut(id to lowDetail) {
        val lod=if(lowDetail) "low" else "high"
        val bytes=assets.open("fleet/${id.name.lowercase(java.util.Locale.ROOT)}_${lod}.mesh").use { it.readBytes() }
        val floats=FloatArray(bytes.size/4)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
        GpuMesh(floats)
    }
    private var firstFrameReported = false
    private var frameQuality = com.masalik.yemen.game.GraphicsQuality.HIGH
    /** Ground-plane offset (metres) of a car's shadow centre, away from the sun. Updated each scene pass. */
    private var sunShadowShiftX = 0f
    private var sunShadowShiftZ = 0f

    data class RenderFrameSnapshot(
        val graphicsQuality: com.masalik.yemen.game.GraphicsQuality = com.masalik.yemen.game.GraphicsQuality.HIGH,
        val targetFps: Int = 60,
        val telemetry: VehicleTelemetry,
        val customization: VehicleCustomization,
        val previewVehicleId: VehicleId,
        val previewCustomization: VehicleCustomization,
        val isLobbyOrGarage: Boolean,
        val showroomOrbitRad: Float,
        val cameraMode: CameraMode,
        val photoFovDeg: Float,
        val worldTimeHours: Float,
        val weather: WeatherPreset,
        val livingWorld: LivingWorldSimulation,
        val finishDistanceM: Float?,
        val objectiveLane: Float = 2.85f,
        val isStop: Boolean = false,
        val controls: com.masalik.yemen.game.HudCustomizationSettings = com.masalik.yemen.game.HudCustomizationSettings(),
        val blinkerOn: Boolean,
        val wheelStyle: SteeringWheelStyle = SteeringWheelStyle.EUROPEAN_LUXURY,
        val seatSide: DriverSeatSide = DriverSeatSide.LEFT_HAND,
        val rearMirrorEnabled: Boolean = true,
        val isReplayMode: Boolean = false,
        val replayCameraAngle: ReplayCameraAngle = ReplayCameraAngle.DRONE_ORBIT,
        val orbitYawRad: Float = 0.42f,
        val orbitPitchRad: Float = 0.24f,
        val showroomZoom: Float = 1f,
        val garageInterior: Boolean = false,
        val objectiveKind: com.masalik.yemen.game.ObjectiveKind? = null,
        val passengersWaiting: Int = 0,
        val passengersSeated: Int = 0,
        /** 0 = standing outside the driver door, 1 = seated. Only below 1 during the session-start intro. */
        val boardingProgress: Float = 1f
    )

    private lateinit var urbanBatch: UrbanInstanceBatch
    private val streetLighting = StreetLighting()
    private var collectUrban = false
    private lateinit var cabinDisplays: CabinDisplays
    private val cabinMotion = CabinMotion()
    private lateinit var mirrorGlass: GpuMesh
    private var lastCabinMirrorSeconds = -1f
    private var lastCabinMirrorDistance = -1000f
    private val cabinShells = mutableMapOf<Pair<CabinLayout, Int>, Map<CabinGeometry.Material, GpuMesh>>()
    private val windshields = mutableMapOf<CabinLayout, GpuMesh>()
    private val instrumentPanels = mutableMapOf<CabinLayout, GpuMesh>()
    private lateinit var shaders: ShaderLibrary
    private lateinit var textures: ProceduralTextures
    private lateinit var roundedMesh: GpuMesh
    private lateinit var humanMesh: GpuMesh
    private lateinit var driverDetailMesh: GpuMesh
    private lateinit var driverHeadMesh: GpuMesh
    private lateinit var driverShirtMesh: GpuMesh
    private lateinit var palmMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var hillTreeMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var marketMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var sabirMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var fortMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var gateMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var coffeeMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var boatMeshes: Map<JourneyScenery.Finish, GpuMesh>
    private lateinit var humpMesh: GpuMesh
    private lateinit var cubeMesh: GpuMesh
    private lateinit var slopedBodyMesh: GpuMesh
    private lateinit var utilityCabinMesh: GpuMesh
    private lateinit var cabinMesh: GpuMesh
    private lateinit var wheelMesh: GpuMesh
    private lateinit var quadMesh: GpuMesh
    private lateinit var coneMesh: GpuMesh
    private lateinit var steerRingRound: GpuMesh
    private lateinit var steerRingFlat: GpuMesh

    private data class RoadFinish(val surface: SurfaceType, val boulevard: Boolean, val crossing: Boolean = false)
    private val roadMeshes = mutableMapOf<RoadFinish, DynamicMesh>()
    private lateinit var shoulderMesh: DynamicMesh
    private lateinit var sidewalkDynamicMesh: DynamicMesh
    private lateinit var terrainDynamicMesh: DynamicMesh
    private var skyVboId: Int = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var aspectRatio = 16f / 9f
    private var screenWidth = 1920
    private var screenHeight = 1080
    private var lastFrameNs = System.nanoTime()
    private var lastStreamCenterDistM = -9999f
    private var weatherAnimTime = 0f

    private val fxEngine = ParticleAndMirrorEngine()
    private val sceneTarget = SceneRenderTarget()

    private lateinit var frameProbe: FrameProbe
    private var currentCamX = 0f
    private var currentCamY = 4f
    private var currentCamZ = -8f
    private var smoothCamX = 0f
    private var smoothCamY = 4f
    private var smoothCamZ = -8f
    private var camInitialized = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        sceneTarget.contextCreated()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        frameProbe = FrameProbe()
        shaders = ShaderLibrary()
        urbanBatch = UrbanInstanceBatch()
        cabinDisplays = CabinDisplays()
        lastCabinMirrorSeconds = -1f
        mirrorGlass = GpuMesh(CabinGeometry.panel(.299f, .095f, mirror = true))
        cabinShells.clear()
        windshields.clear()
        instrumentPanels.clear()
        bodies.clear()
        canopies.clear()
        trafficCanopies.clear()
        palmMeshes = JourneyScenery.roadsideTree(true).mapValues { GpuMesh(it.value) }
        hillTreeMeshes = JourneyScenery.roadsideTree(false).mapValues { GpuMesh(it.value) }
        marketMeshes = JourneyScenery.taizMarket().mapValues { GpuMesh(it.value) }
        sabirMeshes = JourneyScenery.sabirLookout().mapValues { GpuMesh(it.value) }
        fortMeshes = JourneyScenery.taizHillFort().mapValues { GpuMesh(it.value) }
        gateMeshes = JourneyScenery.gate(RoadSplineNetwork.sampleAt(YemenJourneys.GATE_M).widthM).mapValues { GpuMesh(it.value) }
        coffeeMeshes = JourneyScenery.coffeeTerrace().mapValues { GpuMesh(it.value) }
        boatMeshes = JourneyScenery.dhow().mapValues { GpuMesh(it.value) }
        humpMesh = GpuMesh(JourneyScenery.quayHump(RoadSplineNetwork.sampleAt(QuayHumps.centers.first()).widthM))
        textures = ProceduralTextures(assets)
        roundedMesh = GpuMesh(VisualMeshData.roundedBox())
        humanMesh = GpuMesh(VisualMeshData.ellipsoid())
        driverDetailMesh = GpuMesh(VisualMeshData.ellipsoid(slices=24,rings=16))
        driverHeadMesh = loadDriverMesh("driver/head.mesh")
        driverShirtMesh = loadDriverMesh("driver/shirt.mesh")
        cubeMesh = MeshPrimitives.createUnitCube()
        slopedBodyMesh = MeshPrimitives.createSlopedBody()
        cabinMesh = MeshPrimitives.createTrapezoidCabin()
        utilityCabinMesh = MeshPrimitives.createTrapezoidCabin(upright = true)
        wheelMesh = MeshPrimitives.createWheelCylinder(24)
        quadMesh = MeshPrimitives.createUnitQuadXZ()
        coneMesh = MeshPrimitives.createConePyramid(8)
        steerRingRound = MeshPrimitives.createSteeringRing(24, flatBottom = false)
        steerRingFlat = MeshPrimitives.createSteeringRing(24, flatBottom = true)

        roadMeshes.clear()
        shoulderMesh = DynamicMesh()
        sidewalkDynamicMesh = DynamicMesh()
        terrainDynamicMesh = DynamicMesh()

        val skyQuad = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f, 1f)
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        skyVboId = ids[0]
        val buf = ByteBuffer.allocateDirect(skyQuad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(skyQuad)
        buf.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, skyQuad.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        fxEngine.initGlResources()
        lastFrameNs = System.nanoTime()
        lastStreamCenterDistM = -9999f
        camInitialized = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        screenWidth = width.coerceAtLeast(1)
        screenHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, screenWidth, screenHeight)
        aspectRatio = screenWidth.toFloat() / screenHeight.toFloat()
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val frameSeconds = (now - lastFrameNs) / 1_000_000_000f
        val dt = frameSeconds.coerceIn(0f, 0.12f)
        lastFrameNs = now
        weatherAnimTime += dt

        val snap = onStepFrame(frameSeconds)
        frameQuality = snap.graphicsQuality
        val atmo = LivingWorldSimulation.sampleAtmosphere(snap.worldTimeHours, snap.weather)
        val t = snap.telemetry
        cabinMotion.advance(t,dt)

        val centerDist = t.distanceAlongRoadM
        frameProbe.begin()
        streamCorridor(centerDist)

        // Update 3D Drift Smoke, Desert Dust, Rain Spray, Exhaust Backfire Flames & Asphalt Skidmarks
        val playerSpec = VehicleFleetCatalog.specOf(t.vehicleId)
        if (snap.graphicsQuality != com.masalik.yemen.game.GraphicsQuality.LOW) fxEngine.stepParticlesAndSkids(dt, t, playerSpec, snap.weather, !snap.isLobbyOrGarage)

        // Pass A: Live Rear-View Mirror Render-to-Texture FBO Pass (Backwards-facing 3D camera!)
        val showLiveMirror = snap.graphicsQuality != com.masalik.yemen.game.GraphicsQuality.LOW && !snap.isLobbyOrGarage && !snap.isReplayMode && snap.rearMirrorEnabled &&
            (snap.cameraMode == CameraMode.COCKPIT || snap.cameraMode == CameraMode.CABIN_PASSENGER || snap.cameraMode == CameraMode.HOOD || snap.cameraMode == CameraMode.CHASE_NEAR)
        val mirrorPeriod = when (snap.graphicsQuality) {
            com.masalik.yemen.game.GraphicsQuality.MEDIUM -> .16f
            com.masalik.yemen.game.GraphicsQuality.HIGH -> .10f
            else -> .067f
        }
        val refreshMirror = lastCabinMirrorSeconds < 0f || weatherAnimTime-lastCabinMirrorSeconds >= mirrorPeriod ||
            abs(centerDist-lastCabinMirrorDistance)>20f
        if (showLiveMirror && refreshMirror && fxEngine.beginRearMirrorPass()) {
            lastCabinMirrorSeconds = weatherAnimTime
            lastCabinMirrorDistance = centerDist
            GLES30.glClearColor(atmo.skyR, atmo.skyG, atmo.skyB, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            val fwdX = sin(t.headingRad); val fwdZ = cos(t.headingRad)
            val mEyeX = t.posX - fwdX * 0.45f
            val mEyeY = t.posY + 1.55f
            val mEyeZ = t.posZ - fwdZ * 0.45f
            Matrix.perspectiveM(projMatrix, 0, 56f, fxEngine.mirrorWidth.toFloat() / fxEngine.mirrorHeight.toFloat(), 0.2f, 260f)
            Matrix.setLookAtM(viewMatrix, 0, mEyeX, mEyeY, mEyeZ, mEyeX - fwdX * 32f, mEyeY - 0.8f, mEyeZ - fwdZ * 32f, 0f, 1f, 0f)
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
            currentCamX = mEyeX; currentCamY = mEyeY; currentCamZ = mEyeZ

            renderWorldScenePass(snap, atmo, centerDist, isMirrorPass = true)
            fxEngine.endRearMirrorPass(screenWidth, screenHeight)
        }

        // Pass B: render at adaptive internal resolution, then fill the entire display.
        val scaled=sceneTarget.begin(screenWidth,screenHeight,renderScale())
        GLES30.glClearColor(atmo.skyR, atmo.skyG, atmo.skyB, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)


        val speedFovBoost = (t.speedKmh / 140f).coerceIn(0f, 1f) * 13f
        val fov = when {
            snap.garageInterior -> 78f
            snap.isLobbyOrGarage -> 44f
            snap.isReplayMode && snap.replayCameraAngle == ReplayCameraAngle.DRONE_ORBIT -> 52f
            snap.isReplayMode && snap.replayCameraAngle == ReplayCameraAngle.TRACKSIDE -> 46f
            snap.cameraMode == CameraMode.FREE_PHOTO -> snap.photoFovDeg
            snap.cameraMode == CameraMode.CINEMATIC_ORBIT -> 54f + speedFovBoost * 0.55f
            snap.cameraMode == CameraMode.HOOD -> 64f + speedFovBoost * 0.65f
            snap.cameraMode == CameraMode.CABIN_PASSENGER -> 79f
            snap.cameraMode == CameraMode.CABIN_PEDALS -> 82f
            snap.cameraMode == CameraMode.COCKPIT || (snap.isReplayMode && snap.replayCameraAngle == ReplayCameraAngle.COCKPIT) -> snap.controls.cockpitFov + speedFovBoost * .45f * snap.controls.cameraMotion
            else -> 58f + speedFovBoost
        }
        Matrix.perspectiveM(projMatrix, 0, fov, aspectRatio, if(snap.cameraMode.isCabinView || snap.garageInterior) .075f else .16f, 440f)
        updateCameraMatrix(snap, dt)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        renderWorldScenePass(snap, atmo, centerDist, isMirrorPass = false)
        if (!snap.isLobbyOrGarage && !snap.garageInterior) drawVignette(vignetteStrength(t.speedKmh, atmo.nightFactor, snap.graphicsQuality != com.masalik.yemen.game.GraphicsQuality.LOW))

        // Composite Live Chrome-Framed Rear-View Mirror HUD directly on top of the 3D scene
        if (showLiveMirror && !snap.cameraMode.isCabinView) {
            fxEngine.drawMirrorOverlay(shaders, skyVboId, isCockpit = false)
        }
        sceneTarget.end(screenWidth,screenHeight,scaled)
        frameProbe.end()
        onFramePresented(snap)
        if (!firstFrameReported) { firstFrameReported = true; onFirstFrame() }
    }

    private fun renderWorldScenePass(
        snap: RenderFrameSnapshot,
        atmo: AtmosphereSnapshot,
        centerDist: Float,
        isMirrorPass: Boolean
    ) {
        val t = snap.telemetry
        drawSkyBackdrop(atmo, t.regionId)
        GLES30.glUseProgram(shaders.worldProgram)
        GLES30.glUniform3f(shaders.uSunDir, atmo.sunDirX, atmo.sunDirY, atmo.sunDirZ)
        sunShadowShift(atmo.sunDirX, atmo.sunDirY, atmo.sunDirZ).let { sunShadowShiftX = it.first; sunShadowShiftZ = it.second }
        GLES30.glUniform3f(shaders.uSunColor, atmo.sunR, atmo.sunG, atmo.sunB)
        GLES30.glUniform1f(shaders.uSunIntensity, atmo.sunIntensity)
        GLES30.glUniform1f(shaders.uAmbientIntensity, atmo.ambientIntensity)
        GLES30.glUniform3f(shaders.uFogColor, atmo.horizonR, atmo.horizonG, atmo.horizonB)
        GLES30.glUniform1f(shaders.uFogDensity, atmo.fogDensity)
        GLES30.glUniform3f(shaders.uCameraPos, currentCamX, currentCamY, currentCamZ)
        GLES30.glUniform1f(shaders.uNightFactor, atmo.nightFactor)
        GLES30.glUniform1f(shaders.uWaterTime, -1f)

        val fwdX = sin(t.headingRad)
        val fwdZ = cos(t.headingRad)
        val beamPower = when {
            t.headlightBeamMode == HeadlightBeamMode.HIGH_BEAM -> 1.85f
            t.headlightBeamMode == HeadlightBeamMode.LOW_BEAM -> 1.10f
            atmo.nightFactor > 0.35f || t.inTunnel -> 1.05f
            else -> 0f
        }
        val activeHeadlightStrength = if (snap.isLobbyOrGarage || isMirrorPass) 0f else beamPower * (0.35f + 0.65f * atmo.nightFactor + if (t.inTunnel) 0.7f else 0f)
        GLES30.glUniform3f(shaders.uHeadlightPos, t.posX + fwdX * 2.1f, t.posY + 0.92f, t.posZ + fwdZ * 2.1f)
        GLES30.glUniform3f(shaders.uHeadlightDir, fwdX, -0.075f, fwdZ)
        GLES30.glUniform1f(shaders.uHeadlightStrength, activeHeadlightStrength.coerceAtMost(2.2f))
        streetLighting.sample(centerDist, currentCamX, currentCamZ, atmo.nightFactor)
        GLES30.glUniform1i(shaders.uStreetLampCount, streetLighting.count)
        if (streetLighting.count > 0) GLES30.glUniform4fv(shaders.uStreetLamps, streetLighting.count, streetLighting.positions, 0)

        val roadWetness = .04f + .82f * t.roadWetness
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(shaders.uTexture, 0)

        drawCorridorGeometry(t.regionId, roadWetness)

        // Persistent 3D Asphalt Skidmarks directly over road surface
        if (!isMirrorPass) {
            fxEngine.renderSkidmarks { sx, sy, sz, hRad, w, l, alpha ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, sx, sy, sz)
                Matrix.rotateM(modelMatrix, 0, hRad * 180f / PI.toFloat(), 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, w, 1f, l)
                drawMeshWithCurrentMatrix(quadMesh, 0.06f, 0.06f, 0.07f, textures.whiteTex, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0.95f, alpha = alpha)
            }
        }

        collectUrban = true
        drawYemeniCityEnvironment(centerDist, snap, atmo)
        collectUrban = false
        urbanBatch.flush(cubeMesh, shaders, vpMatrix, textures.whiteTex)
        if (!snap.isLobbyOrGarage) drawMarketStalls(centerDist, atmo, snap.worldTimeHours)
        if (!snap.isLobbyOrGarage) drawCommercialParking(centerDist)
        if (snap.livingWorld.deliveryActive && abs(centerDist-199f)<220f) {
            val bay=com.masalik.yemen.game.MarketDelivery
            for (side in listOf(-1,1)) {
                val s=RoadSplineNetwork.sampleAt(bay.distance+side*6f)
                for (stripe in -4..4) {
                    val lane=bay.lane+stripe*.84f
                    drawOrientedBox(s.x+s.rightX*lane,s.y+.86f,s.z+s.rightZ*lane,s.headingRad,
                        .84f,.37f,.16f,if(stripe%2==0) .85f else .94f,if(stripe%2==0) .32f else .88f,.57f)
                    if (stripe%3==0) drawOrientedBox(s.x+s.rightX*lane,s.y+.49f,s.z+s.rightZ*lane,s.headingRad,
                        .14f,.85f,.23f,.29f,.22f,.14f)
                }
            }
        }
        drawTaizLandmarks(centerDist)
        drawRoundaboutsAndCrossStreets(centerDist, atmo)
        drawSpeedRadars(centerDist, atmo)
        if (!snap.isLobbyOrGarage) {
            drawParkedCars(centerDist, snap.livingWorld)
            if (!isMirrorPass) {
                drawYemeniPedestrians(centerDist, snap.livingWorld)
                drawYemeniGoats(centerDist, snap.livingWorld)
                drawMinibusStopFurniture(centerDist, snap.livingWorld)
            }
            if (!isMirrorPass) drawBoardingGroup(snap)
            drawAiTrafficAndRival(centerDist, snap, atmo)
        }

        if (!isMirrorPass) {
            val drawVehicleId = if (snap.isLobbyOrGarage) snap.previewVehicleId else t.vehicleId
            val drawCustom = if (snap.isLobbyOrGarage) snap.previewCustomization else snap.customization
            val showCockpit = snap.garageInterior || !snap.isLobbyOrGarage &&
                ((!snap.isReplayMode && snap.cameraMode.isCabinView) ||
                    (snap.isReplayMode && snap.replayCameraAngle == ReplayCameraAngle.COCKPIT))
            if (showCockpit) {
                val cabinTelemetry=if(snap.garageInterior) t.copy(vehicleId=drawVehicleId,speedKmh=0f,throttle=0f,brake=0f) else t
                drawCockpitInterior(cabinTelemetry, drawCustom, snap.wheelStyle, snap.seatSide, atmo,
                    snap.weather, snap.blinkerOn, !snap.isLobbyOrGarage && !snap.isReplayMode && snap.rearMirrorEnabled &&
                        snap.cameraMode != CameraMode.CABIN_PEDALS &&
                        frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW,
                    if(snap.garageInterior) CameraMode.CABIN_PASSENGER else if(snap.isReplayMode) CameraMode.COCKPIT else snap.cameraMode,
                    if (snap.isLobbyOrGarage || snap.isReplayMode) 1f else snap.boardingProgress)
                // Getting in: the scanned Yemeni driver stands beside the door and steps toward the seat.
                if (!snap.isLobbyOrGarage && !snap.isReplayMode && snap.cameraMode == CameraMode.COCKPIT &&
                    snap.boardingProgress < .55f && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                    val cab = CabinLayout.of(t.vehicleId)
                    val dSign = if (snap.seatSide == DriverSeatSide.LEFT_HAND) -1f else 1f
                    val rx = cos(t.headingRad); val rz = -sin(t.headingRad)
                    val step = 1f - snap.boardingProgress / .55f
                    val lat = dSign * (cab.driverX + .42f + step * (cab.width * .35f + .30f))
                    drawProp("vendor_trellis",
                        t.posX + rx * lat + sin(t.headingRad) * (cab.seatZ + .10f),
                        t.posY,
                        t.posZ + rz * lat + cos(t.headingRad) * (cab.seatZ + .10f),
                        t.headingRad - dSign * PI.toFloat() * .5f, 1.72f)
                }
            } else {
                drawDetailedPlayerVehicle(t, drawVehicleId, drawCustom, snap.blinkerOn, atmo)
                // Getting in: the scanned Yemeni driver beside the door, visible from outside cameras too.
                if (!snap.isLobbyOrGarage && !snap.isReplayMode && snap.boardingProgress < .8f &&
                    frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                    val cab = CabinLayout.of(t.vehicleId)
                    val dSign = if (snap.seatSide == DriverSeatSide.LEFT_HAND) -1f else 1f
                    val rx = cos(t.headingRad); val rz = -sin(t.headingRad)
                    val step = (1f - snap.boardingProgress / .55f).coerceAtLeast(0f)
                    val lat = dSign * (cab.driverX + .42f + step * (cab.width * .35f + .30f))
                    drawProp("vendor_trellis",
                        t.posX + rx * lat + sin(t.headingRad) * (cab.seatZ + .10f),
                        t.posY,
                        t.posZ + rz * lat + cos(t.headingRad) * (cab.seatZ + .10f),
                        t.headingRad - dSign * PI.toFloat() * .5f, 1.72f)
                }
            }

            // 3D Drift Smoke, Desert Dust, Rain Spray & Exhaust Backfire Flames
            fxEngine.renderParticles { px, py, pz, sz, r, g, b, alpha, emR, emG, emB ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, px, py, pz)
                Matrix.scaleM(modelMatrix, 0, sz, sz, sz)
                drawMeshWithCurrentMatrix(cubeMesh, r, g, b, textures.whiteTex, 0f, 1f, 1f, emR, emG, emB, 0f, 0.9f, alpha = alpha)
            }

            if (snap.weather in listOf(WeatherPreset.LIGHT_RAIN, WeatherPreset.HEAVY_RAIN, WeatherPreset.SANDSTORM)) {
                drawWeatherParticles(snap.weather)
            }
        }
    }

    private fun drawSkyBackdrop(atmo: AtmosphereSnapshot, region: RegionId) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(shaders.skyProgram)
        GLES30.glUniform3f(shaders.uSkyTopColor, atmo.skyR, atmo.skyG, atmo.skyB)
        GLES30.glUniform3f(shaders.uSkyHorizonColor, atmo.horizonR, atmo.horizonG, atmo.horizonB)
        GLES30.glUniform3f(shaders.uSkySunDir, atmo.sunDirX, atmo.sunDirY, atmo.sunDirZ)
        GLES30.glUniform1f(shaders.uSkyNightFactor, atmo.nightFactor)
        GLES30.glUniform1f(shaders.uSkyTime, weatherAnimTime)
        GLES30.glUniformMatrix4fv(shaders.uSkyView, 1, false, viewMatrix, 0)
        GLES30.glUniform2f(shaders.uSkyLens, 1f / projMatrix[0], 1f / projMatrix[5])
        val relief = when (region) {
            RegionId.COASTAL_ROAD, RegionId.TIHAMA_PLAINS -> .035f
            RegionId.MASALIK_DESERT, RegionId.SHIBAM_HADRAMOUT -> .085f
            RegionId.NAQIL_SAHAB -> .32f
            else -> .20f
        }
        GLES30.glUniform1f(shaders.uSkyRelief, relief)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVboId)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
    }

    private fun drawVignette(strength: Float) {
        if (strength <= .005f) return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(shaders.vignetteProgram)
        GLES30.glUniform1f(shaders.uVignetteStrength, strength)
        GLES30.glUniform1f(shaders.uVignetteAspect, aspectRatio)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVboId)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun updateCameraMatrix(snap: RenderFrameSnapshot, dt: Float) {
        val t = snap.telemetry
        val fwdX = sin(t.headingRad)
        val fwdZ = cos(t.headingRad)
        val rightX = cos(t.headingRad)
        val rightZ = -sin(t.headingRad)
        val steerApexLook = t.steeringInputNorm * 2.1f

        var eyeX: Float
        var eyeY: Float
        var eyeZ: Float
        var targetX: Float
        var targetY: Float
        var targetZ: Float
        var upX = 0f
        var upY = 1f
        var upZ = 0f

        if (snap.garageInterior) {
            val cabin=CabinLayout.of(snap.previewVehicleId)
            val side=if(snap.seatSide==DriverSeatSide.LEFT_HAND) -1f else 1f
            val x=-side*cabin.driverX*.88f; val z=cabin.seatZ-.055f
            eyeX=t.posX+rightX*x+fwdX*z; eyeZ=t.posZ+rightZ*x+fwdZ*z; eyeY=t.posY+cabin.seatY+.035f
            targetX=t.posX+rightX*(side*cabin.driverX*.76f)+fwdX*(cabin.seatZ+.33f)
            targetZ=t.posZ+rightZ*(side*cabin.driverX*.76f)+fwdZ*(cabin.seatZ+.33f)
            targetY=t.posY+cabin.seatY-.25f; camInitialized=false
        } else if (snap.isLobbyOrGarage) {
            val radius = 9.5f*snap.showroomZoom
            val angle = t.headingRad + snap.showroomOrbitRad
            eyeX = t.posX + sin(angle) * radius
            eyeY = t.posY + 3.05f
            eyeZ = t.posZ + cos(angle) * radius
            targetX = t.posX + cos(angle) * 2.0f
            targetY = t.posY + 1.0f
            targetZ = t.posZ - sin(angle) * 2.0f
            camInitialized = false
        } else if (snap.isReplayMode) {
            when (snap.replayCameraAngle) {
                ReplayCameraAngle.DRONE_ORBIT -> {
                    val ang = t.headingRad + weatherAnimTime * 0.55f + snap.showroomOrbitRad
                    val dist = 9.2f + sin(weatherAnimTime * 0.7f) * 1.8f
                    eyeX = t.posX + sin(ang) * dist
                    eyeY = t.posY + 4.4f + cos(weatherAnimTime * 0.6f) * 1.1f
                    eyeZ = t.posZ + cos(ang) * dist
                    targetX = t.posX + fwdX * 1.8f
                    targetY = t.posY + 1.1f
                    targetZ = t.posZ + fwdZ * 1.8f
                }
                ReplayCameraAngle.LOW_CHASE -> {
                    eyeX = t.posX - fwdX * 5.6f + rightX * 1.15f
                    eyeY = t.posY + 1.15f
                    eyeZ = t.posZ - fwdZ * 5.6f + rightZ * 1.15f
                    targetX = t.posX + fwdX * 12f
                    targetY = t.posY + 0.95f
                    targetZ = t.posZ + fwdZ * 12f
                }
                ReplayCameraAngle.TRACKSIDE -> {
                    // Anchored roadside television broadcast camera panning smoothly with the car!
                    val anchorDist = ((t.distanceAlongRoadM / 38f).toInt() * 38f + 16f)
                    val s = RoadSplineNetwork.sampleAt(anchorDist)
                    eyeX = s.x + s.rightX * (s.widthM * 0.5f + 4.5f)
                    eyeY = s.y + 2.6f
                    eyeZ = s.z + s.rightZ * (s.widthM * 0.5f + 4.5f)
                    targetX = t.posX
                    targetY = t.posY + 1.05f
                    targetZ = t.posZ
                }
                ReplayCameraAngle.COCKPIT -> {
                    val cabin = CabinLayout.of(t.vehicleId)
                    val driver = if (snap.seatSide == DriverSeatSide.LEFT_HAND) -1f else 1f
                    eyeX = t.posX + fwdX * cabin.seatZ + rightX * (driver * cabin.driverX)
                    eyeY = t.posY + cabin.seatY
                    eyeZ = t.posZ + fwdZ * cabin.seatZ + rightZ * (driver * cabin.driverX)
                    targetX = eyeX + fwdX * 26f
                    targetY = eyeY - 2.55f
                    targetZ = eyeZ + fwdZ * 26f
                }
            }
            camInitialized = false
        } else {
            when (snap.cameraMode) {
                CameraMode.CHASE_NEAR -> {
                    val speedBack = (t.speedKmh / 160f).coerceIn(0f, 1f) * 0.9f
                    val desiredX = t.posX - fwdX * (6.9f + speedBack) - rightX * (t.driftSlipAngleDeg * 0.035f)
                    val desiredY = t.posY + 2.65f
                    val desiredZ = t.posZ - fwdZ * (6.9f + speedBack) - rightZ * (t.driftSlipAngleDeg * 0.035f)
                    if (!camInitialized) {
                        smoothCamX = desiredX; smoothCamY = desiredY; smoothCamZ = desiredZ; camInitialized = true
                    } else {
                        val k = (dt * 11f).coerceAtMost(1f)
                        smoothCamX += (desiredX - smoothCamX) * k
                        smoothCamY += (desiredY - smoothCamY) * k
                        smoothCamZ += (desiredZ - smoothCamZ) * k
                    }
                    eyeX = smoothCamX; eyeY = smoothCamY; eyeZ = smoothCamZ
                    targetX = t.posX + fwdX * 16f + rightX * steerApexLook
                    targetY = t.posY + 1.25f
                    targetZ = t.posZ + fwdZ * 16f + rightZ * steerApexLook
                    // Subtle dynamic cornering camera horizon tilt
                    val bankTilt = (t.rollDeg * 0.0045f).coerceIn(-0.045f, 0.045f)
                    upX = rightX * bankTilt; upZ = rightZ * bankTilt
                }
                CameraMode.REVERSE -> {
                    val spec = VehicleFleetCatalog.specOf(t.vehicleId)
                    val mount = spec.bodyLengthM * .5f + .08f
                    eyeX = t.posX - fwdX * mount
                    eyeZ = t.posZ - fwdZ * mount
                    eyeY = t.posY + spec.bodyHeightM * .65f
                    targetX = eyeX - fwdX * 8f
                    targetZ = eyeZ - fwdZ * 8f
                    targetY = eyeY - 1.65f
                    camInitialized = false
                }
                CameraMode.CHASE_FAR -> {
                    eyeX = t.posX - fwdX * 10.6f
                    eyeY = t.posY + 4.1f
                    eyeZ = t.posZ - fwdZ * 10.6f
                    targetX = t.posX + fwdX * 20f + rightX * steerApexLook
                    targetY = t.posY + 1.35f
                    targetZ = t.posZ + fwdZ * 20f + rightZ * steerApexLook
                    camInitialized = false
                }
                CameraMode.COCKPIT -> {
                    val cabin = CabinLayout.of(t.vehicleId)
                    val driver = if (snap.seatSide == DriverSeatSide.LEFT_HAND) -1f else 1f
                    val gLongShift = (-t.throttle * .055f + t.brake * .065f) * snap.controls.cameraMotion
                    val fore = cabin.seatZ + snap.controls.seatDepthM + gLongShift
                    eyeX = t.posX + fwdX * fore + rightX * (driver * cabin.driverX)
                    eyeY = t.posY + cabin.seatY + snap.controls.seatHeightM +
                        t.suspensionBounceM * .72f * snap.controls.cameraMotion
                    eyeZ = t.posZ + fwdZ * fore + rightZ * (driver * cabin.driverX)
                    val bp = snap.boardingProgress
                    if (bp < 1f) {
                        // Getting in: start beside the driver door, lower and further out, then ease onto the seat.
                        val e = bp * bp * (3f - 2f * bp)
                        val out = (1f - e) * (cabin.width * .75f + .35f) * driver
                        eyeX += rightX * out
                        eyeZ += rightZ * out
                        eyeY -= (1f - e) * .28f
                    }
                    targetX = eyeX + fwdX * 28f + rightX * steerApexLook
                    targetY = eyeY - 2.70f + t.pitchDeg * .084f
                    targetZ = eyeZ + fwdZ * 28f + rightZ * steerApexLook
                    val cockpitRoll = (t.rollDeg * 0.0085f * snap.controls.cameraMotion).coerceIn(-0.075f, 0.075f)
                    upX = rightX * cockpitRoll; upZ = rightZ * cockpitRoll
                    camInitialized = false
                }
                CameraMode.CABIN_PASSENGER -> {
                    val cabin=CabinLayout.of(t.vehicleId)
                    val side=if(snap.seatSide==DriverSeatSide.LEFT_HAND) -1f else 1f
                    val x=-side*cabin.driverX*.88f
                    val z=cabin.seatZ-.055f
                    val base=t.posY+t.suspensionBounceM*.65f
                    eyeX=t.posX+rightX*x+fwdX*z
                    eyeY=base+cabin.seatY+.035f
                    eyeZ=t.posZ+rightZ*x+fwdZ*z
                    val targetSide=side*cabin.driverX*.76f
                    targetX=t.posX+rightX*targetSide+fwdX*(cabin.seatZ+.33f)
                    targetY=base+cabin.seatY-.25f
                    targetZ=t.posZ+rightZ*targetSide+fwdZ*(cabin.seatZ+.33f)
                    camInitialized=false
                }
                CameraMode.CABIN_PEDALS -> {
                    val cabin=CabinLayout.of(t.vehicleId)
                    val side=if(snap.seatSide==DriverSeatSide.LEFT_HAND) -1f else 1f
                    // Look in from beside the driver's outer knee, below the wheel.
                    val x = side * cabin.width * .448f
                    val z = cabin.dashDepth - .57f
                    val base=t.posY+t.suspensionBounceM*.65f
                    eyeX=t.posX+rightX*x+fwdX*z
                    eyeY=base+cabin.floorY+.56f
                    eyeZ=t.posZ+rightZ*x+fwdZ*z
                    targetX=t.posX+rightX*(side*cabin.driverX)+fwdX*(cabin.dashDepth-.17f)
                    targetY=base+cabin.floorY+.21f
                    targetZ=t.posZ+rightZ*(side*cabin.driverX)+fwdZ*(cabin.dashDepth-.17f)
                    camInitialized=false
                }
                CameraMode.HOOD -> {
                    // Sculpted Hood-Mounted Sports Camera showing the metallic hood & dynamic pitch/roll!
                    eyeX = t.posX + fwdX * 0.62f
                    eyeY = t.posY + 1.42f + t.suspensionBounceM * 0.85f
                    eyeZ = t.posZ + fwdZ * 0.62f
                    targetX = eyeX + fwdX * 26f + rightX * (steerApexLook * 1.1f)
                    targetY = eyeY - 0.62f + t.pitchDeg * 0.035f
                    targetZ = eyeZ + fwdZ * 26f + rightZ * (steerApexLook * 1.1f)
                    val hoodRoll = (t.rollDeg * 0.006f).coerceIn(-0.055f, 0.055f)
                    upX = rightX * hoodRoll; upZ = rightZ * hoodRoll
                    camInitialized = false
                }
                CameraMode.BUMPER, CameraMode.WHEEL, CameraMode.SIDE -> {
                    val spec=VehicleFleetCatalog.specOf(t.vehicleId)
                    when(snap.cameraMode) {
                        CameraMode.BUMPER -> {
                            val z=spec.bodyLengthM*.5f+.20f
                            eyeX=t.posX+fwdX*z; eyeZ=t.posZ+fwdZ*z; eyeY=t.posY+.57f
                            targetX=eyeX+fwdX*22f; targetZ=eyeZ+fwdZ*22f; targetY=eyeY+.15f
                        }
                        CameraMode.WHEEL -> {
                            val side=spec.bodyWidthM*.5f+.47f; val fore=spec.wheelbaseM*.5f-.48f
                            eyeX=t.posX+rightX*side+fwdX*fore; eyeZ=t.posZ+rightZ*side+fwdZ*fore
                            eyeY=t.posY+spec.wheelRadiusM*.97f
                            targetX=eyeX+fwdX*10f-rightX*2.2f; targetZ=eyeZ+fwdZ*10f-rightZ*2.2f; targetY=eyeY-.11f
                        }
                        else -> {
                            eyeX=t.posX+rightX*(spec.bodyWidthM*.5f+5f); eyeZ=t.posZ+rightZ*(spec.bodyWidthM*.5f+5f)
                            eyeY=t.posY+2.1f
                            targetX=t.posX+fwdX*.9f; targetZ=t.posZ+fwdZ*.9f; targetY=t.posY+spec.bodyHeightM*.55f
                        }
                    }
                    camInitialized=false
                }
                CameraMode.CINEMATIC_ORBIT -> {
                    // Smooth 360° Touch-Draggable & Auto-Sweeping Cinematic Third-Person Orbit View!
                    val speedPull = (t.speedKmh / 160f).coerceIn(0f, 1f) * 1.45f
                    val radius = 7.25f + speedPull
                    val pitch = snap.orbitPitchRad.coerceIn(0.10f, 0.72f)
                    val horizR = radius * cos(pitch)
                    // Offset by PI so orbitYawRad = 0 sits cleanly behind the car
                    val worldAng = t.headingRad + PI.toFloat() + snap.orbitYawRad
                    val desiredX = t.posX + sin(worldAng) * horizR
                    val desiredY = t.posY + 1.18f + radius * sin(pitch)
                    val desiredZ = t.posZ + cos(worldAng) * horizR
                    if (!camInitialized) {
                        smoothCamX = desiredX; smoothCamY = desiredY; smoothCamZ = desiredZ; camInitialized = true
                    } else {
                        val k = (dt * 9.5f).coerceAtMost(1f)
                        smoothCamX += (desiredX - smoothCamX) * k
                        smoothCamY += (desiredY - smoothCamY) * k
                        smoothCamZ += (desiredZ - smoothCamZ) * k
                    }
                    eyeX = smoothCamX; eyeY = smoothCamY; eyeZ = smoothCamZ
                    targetX = t.posX + fwdX * 1.6f
                    targetY = t.posY + 1.10f
                    targetZ = t.posZ + fwdZ * 1.6f
                    val orbitTilt = (t.rollDeg * 0.0035f).coerceIn(-0.035f, 0.035f)
                    upX = rightX * orbitTilt; upZ = rightZ * orbitTilt
                }
                CameraMode.CINEMATIC_FRONT -> {
                    eyeX = t.posX + fwdX * 7.8f + rightX * 2.2f
                    eyeY = t.posY + 2.0f
                    eyeZ = t.posZ + fwdZ * 7.8f + rightZ * 2.2f
                    targetX = t.posX
                    targetY = t.posY + 1.05f
                    targetZ = t.posZ
                    camInitialized = false
                }
                CameraMode.FREE_PHOTO -> {
                    val r = 8.0f
                    val pitch = snap.orbitPitchRad.coerceIn(0.08f, 0.75f)
                    val horizR = r * cos(pitch)
                    val ang = t.headingRad + snap.showroomOrbitRad
                    eyeX = t.posX + sin(ang) * horizR
                    eyeY = t.posY + 1.15f + r * sin(pitch)
                    eyeZ = t.posZ + cos(ang) * horizR
                    targetX = t.posX
                    targetY = t.posY + 1.12f
                    targetZ = t.posZ
                    camInitialized = false
                }
            }
        }

        if (snap.cameraMode in listOf(CameraMode.FREE_PHOTO,CameraMode.CHASE_NEAR,CameraMode.CHASE_FAR,
                CameraMode.CINEMATIC_ORBIT,CameraMode.CINEMATIC_FRONT,CameraMode.SIDE) && !snap.isReplayMode && !snap.isLobbyOrGarage) {
            val anchor=RoadSplineNetwork.sampleAt(t.distanceAlongRoadM)
            // Trace the camera boom across the same public space used for driving.
            val spec=VehicleFleetCatalog.specOf(t.vehicleId)
            val focusX=t.posX;val focusY=t.posY+spec.bodyHeightM*.72f;val focusZ=t.posZ
            val deltaX=eyeX-focusX; val deltaY=eyeY-focusY; val deltaZ=eyeZ-focusZ
            for (i in 1..20) {
                val fraction=i/20f
                val xx=focusX+deltaX*fraction; val zz=focusZ+deltaZ*fraction;val yy=focusY+deltaY*fraction
                val d=t.distanceAlongRoadM+(xx-t.posX)*sin(anchor.headingRad)+(zz-t.posZ)*cos(anchor.headingRad)
                val section=RoadSplineNetwork.sampleAt(d)
                val lane=(xx-section.x)*section.rightX+(zz-section.z)*section.rightZ
                val solid=com.masalik.yemen.game.TerrainDriving.blocked(d,lane,.15f) || snap.livingWorld.cameraObstructed(xx,yy,zz,t.distanceAlongRoadM)
                val floor=RoadSplineNetwork.terrainHeightAt(xx,zz,section,lane)
                if (solid || yy<floor+.3f) {
                    val limit=(i-1)/20f
                    val boom=kotlin.math.hypot(deltaX,deltaZ)*limit
                    if(boom<spec.bodyLengthM*.56f+1f) {
                        // Above-roof fallback when a bus, queue or wall is too close.
                        eyeX=focusX-fwdX*.65f;eyeZ=focusZ-fwdZ*.65f;eyeY=t.posY+spec.bodyHeightM+3.2f
                        targetX=focusX+fwdX*1.2f;targetZ=focusZ+fwdZ*1.2f;targetY=focusY
                    } else {
                        eyeX=focusX+deltaX*limit;eyeZ=focusZ+deltaZ*limit;eyeY=maxOf(focusY+deltaY*limit,floor+.4f)
                    }
                    break
                }
            }
        }
        currentCamX = eyeX
        currentCamY = eyeY
        currentCamZ = eyeZ
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, upX, upY, upZ)
    }

    private data class Corridor(val center: Float, val roads: Map<RoadFinish, FloatArray>, val shoulders: FloatArray, val sidewalks: FloatArray, val terrain: FloatArray)
    private val EMPTY_VERTICES = floatArrayOf()
    private var pendingCorridor: java.util.concurrent.CompletableFuture<Corridor>? = null
    private fun streamCorridor(center: Float) {
        fun upload(c: Corridor) {
            for ((finish, mesh) in roadMeshes) if (finish !in c.roads) mesh.upload(EMPTY_VERTICES)
            for ((finish, vertices) in c.roads) roadMeshes.getOrPut(finish) { DynamicMesh() }.upload(vertices)
            shoulderMesh.upload(c.shoulders)
            sidewalkDynamicMesh.upload(c.sidewalks)
            terrainDynamicMesh.upload(c.terrain)
            lastStreamCenterDistM = c.center
        }
        if (abs(center - lastStreamCenterDistM) > 165f) {
            pendingCorridor = null
            upload(buildCorridor(center))
            return
        }
        val pending = pendingCorridor
        if (pending != null && pending.isDone) {
            val result = pending.join()
            pendingCorridor = null
            if (abs(result.center - center) < 100f) upload(result)
        }
        if (pendingCorridor == null && abs(center - lastStreamCenterDistM) > 50f)
            pendingCorridor = java.util.concurrent.CompletableFuture.supplyAsync { buildCorridor(center) }
    }

    private fun buildCorridor(centerDistM: Float): Corridor {
        val startM = kotlin.math.floor((centerDistM - 340f).coerceAtLeast(0f) / 5f) * 5f
        val endM = (centerDistM + 340f).coerceAtMost(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M)
        val step = 5f
        val samples = mutableListOf<RoadSample>()
        var d = startM
        while (d <= endM) {
            samples.add(RoadSplineNetwork.sampleAt(d))
            d += step
        }
        check(samples.size >= 2)

        val roads = mutableMapOf<RoadFinish, MutableList<Float>>()
        val shoulderVerts = ArrayList<Float>()
        val sidewalkVerts = ArrayList<Float>(samples.size * 96)
        val terrainVerts = ArrayList<Float>(samples.size * 192)

        fun pushTri(
            dst: MutableList<Float>,
            ax: Float, ay: Float, az: Float, au: Float, av: Float,
            bx: Float, by: Float, bz: Float, bu: Float, bv: Float,
            cx: Float, cy: Float, cz: Float, cu: Float, cv: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            dst.add(ax); dst.add(ay); dst.add(az); dst.add(nx); dst.add(ny); dst.add(nz); dst.add(au); dst.add(av)
            dst.add(bx); dst.add(by); dst.add(bz); dst.add(nx); dst.add(ny); dst.add(nz); dst.add(bu); dst.add(bv)
            dst.add(cx); dst.add(cy); dst.add(cz); dst.add(nx); dst.add(ny); dst.add(nz); dst.add(cu); dst.add(cv)
        }

        for (i in 0 until samples.lastIndex) {
            val s0 = samples[i]
            val s1 = samples[i + 1]
            val finish = RoadFinish(s0.surface, s0.isModernBoulevard && s0.surface == SurfaceType.ASPHALT)
            val roadVerts = roads.getOrPut(finish) { ArrayList() }
            val shoulder = if (s0.isUrbanStreet) sidewalkVerts else shoulderVerts
            val hw0 = s0.widthM * 0.5f
            val hw1 = s1.widthM * 0.5f
            val v0 = s0.distanceM * 0.08f
            val v1 = s1.distanceM * 0.08f

            val l0x = s0.x - s0.rightX * hw0; val l0z = s0.z - s0.rightZ * hw0
            val r0x = s0.x + s0.rightX * hw0; val r0z = s0.z + s0.rightZ * hw0
            val l1x = s1.x - s1.rightX * hw1; val l1z = s1.z - s1.rightZ * hw1
            val r1x = s1.x + s1.rightX * hw1; val r1z = s1.z + s1.rightZ * hw1

            pushTri(roadVerts, l0x, s0.y + 0.03f, l0z, 0f, v0, r0x, s0.y + 0.03f, r0z, 1f, v0, r1x, s1.y + 0.03f, r1z, 1f, v1, 0f, 1f, 0f)
            pushTri(roadVerts, l0x, s0.y + 0.03f, l0z, 0f, v0, r1x, s1.y + 0.03f, r1z, 1f, v1, l1x, s1.y + 0.03f, l1z, 0f, v1, 0f, 1f, 0f)

            if (s0.distanceM >= SabirRoad.start && s1.distanceM <= SabirRoad.end) {
                val ribbon = roads.getOrPut(RoadFinish(SurfaceType.ASPHALT,false)) { ArrayList() }
                val off0=SabirRoad.offset(s0.distanceM)
                val off1=SabirRoad.offset(s1.distanceM)
                val left0=off0-SabirRoad.halfWidth; val right0=off0+SabirRoad.halfWidth
                val left1=off1-SabirRoad.halfWidth; val right1=off1+SabirRoad.halfWidth
                val ax=s0.x+s0.rightX*left0; val az=s0.z+s0.rightZ*left0
                val bx=s0.x+s0.rightX*right0; val bz=s0.z+s0.rightZ*right0
                val cx=s1.x+s1.rightX*right1; val cz=s1.z+s1.rightZ*right1
                val ex=s1.x+s1.rightX*left1; val ez=s1.z+s1.rightZ*left1
                pushTri(ribbon,ax,s0.y+.085f,az,0f,v0,bx,s0.y+.085f,bz,1f,v0,cx,s1.y+.085f,cz,1f,v1,0f,1f,0f)
                pushTri(ribbon,ax,s0.y+.085f,az,0f,v0,cx,s1.y+.085f,cz,1f,v1,ex,s1.y+.085f,ez,0f,v1,0f,1f,0f)
            }

            // Rural roads use the same geometry, material and terrain model as
            // the navigation graph and physics. Both junctions blend into the main road.
            val regional = RegionalRoads.at((s0.distanceM+s1.distanceM)*.5f)
            if (regional != null && regional.contains(s0.distanceM) && regional.contains(s1.distanceM)) {
                val ribbon = roads.getOrPut(RoadFinish(regional.surface,false)) { ArrayList() }
                val off0 = regional.center(s0.distanceM)
                val off1 = regional.center(s1.distanceM)
                val left0=off0-regional.halfWidth; val right0=off0+regional.halfWidth
                val left1=off1-regional.halfWidth; val right1=off1+regional.halfWidth
                val ax=s0.x+s0.rightX*left0; val az=s0.z+s0.rightZ*left0
                val bx=s0.x+s0.rightX*right0; val bz=s0.z+s0.rightZ*right0
                val cx=s1.x+s1.rightX*right1; val cz=s1.z+s1.rightZ*right1
                val ex=s1.x+s1.rightX*left1; val ez=s1.z+s1.rightZ*left1
                pushTri(ribbon,ax,s0.y+.075f,az,0f,v0,bx,s0.y+.075f,bz,1f,v0,cx,s1.y+.075f,cz,1f,v1,0f,1f,0f)
                pushTri(ribbon,ax,s0.y+.075f,az,0f,v0,cx,s1.y+.075f,cz,1f,v1,ex,s1.y+.075f,ez,0f,v1,0f,1f,0f)
            }

            val swLift0 = if (s0.isUrbanStreet) 0.19f else 0.02f
            val swLift1 = if (s1.isUrbanStreet) 0.19f else 0.02f
            val swW = 3.6f
            for (side in intArrayOf(-1, 1)) {
                if (side < 0 && SabirRoad.overlaps(s0.distanceM, -hw0, swW)) continue
                if (RegionalRoads.overlaps(s0.distanceM, side*hw0, swW)) continue
                val in0 = side * hw0
                val out0 = side * (hw0 + swW)
                val in1 = side * hw1
                val out1 = side * (hw1 + swW)
                val p0x = s0.x + s0.rightX * in0; val p0z = s0.z + s0.rightZ * in0
                val p1x = s0.x + s0.rightX * out0; val p1z = s0.z + s0.rightZ * out0
                val p2x = s1.x + s1.rightX * out1; val p2z = s1.z + s1.rightZ * out1
                val p3x = s1.x + s1.rightX * in1; val p3z = s1.z + s1.rightZ * in1
                pushTri(shoulder, p0x, s0.y + swLift0, p0z, 0f, v0, p1x, s0.y + swLift0, p1z, 1f, v0, p2x, s1.y + swLift1, p2z, 1f, v1, 0f, 1f, 0f)
                pushTri(shoulder, p0x, s0.y + swLift0, p0z, 0f, v0, p2x, s1.y + swLift1, p2z, 1f, v1, p3x, s1.y + swLift1, p3z, 0f, v1, 0f, 1f, 0f)
            }

            // Densify only the terrain beside a regional road so a coarse hillside
            // triangle cannot rise through the asphalt or gravel ribbon.
            val branchBands = regional?.let { road ->
                val c0 = abs(road.center(s0.distanceM)); val c1 = abs(road.center(s1.distanceM))
                val lo = minOf(c0,c1)-road.halfWidth-2f
                val hi = maxOf(c0,c1)+road.halfWidth+2f
                val count = kotlin.math.ceil((hi-lo)/2f).toInt().coerceAtLeast(1)
                (0..count).map { lo+(hi-lo)*it/count }.filter { it>hw0+swW }
            }.orEmpty()
            val offsets = (listOf(hw0 + swW, hw0 + 9f, hw0 + 18f, hw0 + 30f, hw0 + 46f, hw0 + 65f, hw0 + 88f, 120f, com.masalik.yemen.game.TerrainDriving.RENDERED_HALF_WIDTH_M) +
                listOf(-SabirRoad.offset(s0.distanceM)+SabirRoad.halfWidth+2f).filter { s0.distanceM in SabirRoad.start..SabirRoad.end && it > hw0+swW } + branchBands).distinct().sorted()
            for (side in intArrayOf(-1, 1)) {
                for (band in 0 until offsets.lastIndex) {
                    val latA = side * offsets[band]
                    val latB = side * offsets[band + 1]
                    val ax0 = s0.x + s0.rightX * latA; val az0 = s0.z + s0.rightZ * latA
                    val bx0 = s0.x + s0.rightX * latB; val bz0 = s0.z + s0.rightZ * latB
                    val ax1 = s1.x + s1.rightX * latA; val az1 = s1.z + s1.rightZ * latA
                    val bx1 = s1.x + s1.rightX * latB; val bz1 = s1.z + s1.rightZ * latB

                    val ay0 = RoadSplineNetwork.terrainHeightAt(ax0, az0, s0, latA)
                    val by0 = RoadSplineNetwork.terrainHeightAt(bx0, bz0, s0, latB)
                    val ay1 = RoadSplineNetwork.terrainHeightAt(ax1, az1, s1, latA)
                    val by1 = RoadSplineNetwork.terrainHeightAt(bx1, bz1, s1, latB)

                    fun terrainTri(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
                                   cx: Float, cy: Float, cz: Float) {
                        val ux=bx-ax; val uy=by-ay; val uz=bz-az
                        val vx=cx-ax; val vy=cy-ay; val vz=cz-az
                        val nx=uy*vz-uz*vy; val ny=uz*vx-ux*vz; val nz=ux*vy-uy*vx
                        val sign=if (ny<0f) -1f else 1f
                        pushTri(terrainVerts,ax,ay,az,ax*.13f,az*.13f,bx,by,bz,bx*.13f,bz*.13f,
                            cx,cy,cz,cx*.13f,cz*.13f,nx*sign,ny*sign,nz*sign)
                    }
                    terrainTri(ax0,ay0,az0,bx0,by0,bz0,bx1,by1,bz1)
                    terrainTri(ax0,ay0,az0,bx1,by1,bz1,ax1,ay1,az1)
                }
            }
        }

        fun streetPatch(d0: Float, d1: Float, left: Float, right: Float, cross: Boolean, height: Float) {
            val a=RoadSplineNetwork.sampleAt(d0); val b=RoadSplineNetwork.sampleAt(d1)
            val verts=roads.getOrPut(RoadFinish(SurfaceType.ASPHALT,false,cross)) { ArrayList() }
            val ax=a.x+a.rightX*left; val az=a.z+a.rightZ*left
            val bx=a.x+a.rightX*right; val bz=a.z+a.rightZ*right
            val cx=b.x+b.rightX*right; val cz=b.z+b.rightZ*right
            val ex=b.x+b.rightX*left; val ez=b.z+b.rightZ*left
            val v0=if(cross) 0f else d0*.08f; val v1=if(cross) 1f else d1*.08f
            pushTri(verts,ax,a.y+height,az,0f,v0,bx,a.y+height,bz,1f,v0,cx,b.y+height,cz,1f,v1,0f,1f,0f)
            pushTri(verts,ax,a.y+height,az,0f,v0,cx,b.y+height,cz,1f,v1,ex,b.y+height,ez,0f,v1,0f,1f,0f)
        }
        val grid=com.masalik.yemen.game.CityStreetNetwork
        for (district in grid.districts) {
            if (district.junctionsM.last()<startM || district.junctionsM.first()>endM) continue
            for (j in district.junctionsM) {
                streetPatch(j-grid.SIDE_HALF_WIDTH_M,j+grid.SIDE_HALF_WIDTH_M,-38.8f,38.8f,false,.215f)
                val width=RoadSplineNetwork.sampleAt(j).widthM*.5f
                for (delta in listOf(-7f,7f))
                    streetPatch(j+delta-1.1f,j+delta+1.1f,-width,width,true,.255f)
            }
            var d=district.junctionsM.first()
            while(d<district.junctionsM.last()) {
                val end=minOf(d+8f,district.junctionsM.last())
                for (lane in listOf(-34f,34f)) streetPatch(d,end,lane-grid.SIDE_HALF_WIDTH_M,lane+grid.SIDE_HALF_WIDTH_M,false,.232f)
                d=end
            }
        }
        return Corridor(centerDistM, roads.mapValues { it.value.toFloatArray() }, shoulderVerts.toFloatArray(), sidewalkVerts.toFloatArray(), terrainVerts.toFloatArray())
    }

    private fun drawCorridorGeometry(regionId: RegionId, wetness: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(shaders.uModelMatrix, 1, false, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(shaders.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES30.glUniform3f(shaders.uEmissive, 0f, 0f, 0f)

        GLES30.glUniform1f(shaders.uUseTexture, 1f)
        GLES30.glUniform1f(shaders.uMetallic, .025f)
        GLES30.glUniform4f(shaders.uBaseColor, .98f, .97f, .95f, 1f)
        for ((finish, mesh) in roadMeshes) {
            if (mesh.vertexCount == 0) continue
            val paved = finish.surface == SurfaceType.ASPHALT
            val tex = when {
                finish.crossing -> textures.crosswalkTex
                finish.boulevard -> textures.modernBoulevardTex
                paved -> textures.roadAsphaltTex
                else -> textures.naturalRoads.getValue(finish.surface)
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
            GLES30.glUniform2f(shaders.uUvScale, 1f, if (paved) 1f else 1.6f)
            GLES30.glUniform1f(shaders.uRoughness, when (finish.surface) {
                SurfaceType.ASPHALT -> .52f
                SurfaceType.MUD -> .48f
                else -> .91f
            })
            GLES30.glUniform1f(shaders.uWetness, if (finish.surface == SurfaceType.MUD) maxOf(.48f, wetness) else wetness)
            GLES30.glUniform1f(shaders.uPuddleStrength, if (paved) ((wetness-.28f)*1.8f).coerceIn(0f,1f) else 0f)
            mesh.draw()
        }
        GLES30.glUniform1f(shaders.uPuddleStrength, 0f)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.naturalRoads.getValue(SurfaceType.GRAVEL))
        GLES30.glUniform2f(shaders.uUvScale, 1f, 2.5f)
        GLES30.glUniform1f(shaders.uRoughness, .9f)
        GLES30.glUniform1f(shaders.uWetness, wetness*.4f)
        shoulderMesh.draw()

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.sidewalkStoneTex)
        GLES30.glUniform1f(shaders.uUseTexture, 1f)
        GLES30.glUniform2f(shaders.uUvScale, 1f, 1.5f)
        GLES30.glUniform1f(shaders.uMetallic, 0.04f)
        GLES30.glUniform1f(shaders.uRoughness, 0.78f)
        GLES30.glUniform1f(shaders.uWetness, wetness * 0.5f)
        GLES30.glUniform4f(shaders.uBaseColor, 0.94f, 0.92f, 0.88f, 1f)
        sidewalkDynamicMesh.draw()

        val (tr, tg, tb) = when (regionId) {
            RegionId.TAIZ_HIGHLANDS -> Triple(0.46f, 0.42f, 0.28f)
            RegionId.IBB_GREEN_PEAKS, RegionId.WADI_RAYHAN -> Triple(0.24f, 0.47f, 0.23f)
            RegionId.NAQIL_SAHAB, RegionId.SANAA_HIGHLANDS -> Triple(0.50f, 0.42f, 0.34f)
            RegionId.MASALIK_DESERT -> Triple(0.84f, 0.68f, 0.41f)
            RegionId.SHIBAM_HADRAMOUT -> Triple(0.76f, 0.60f, 0.38f)
            RegionId.TIHAMA_PLAINS -> Triple(0.72f, 0.62f, 0.38f)
            RegionId.COASTAL_ROAD -> Triple(0.76f, 0.68f, 0.46f)
        }
        val terrainSurface = when (regionId) {
            RegionId.MASALIK_DESERT, RegionId.TIHAMA_PLAINS, RegionId.COASTAL_ROAD -> SurfaceType.SAND
            RegionId.NAQIL_SAHAB -> SurfaceType.ROCK
            else -> SurfaceType.DIRT
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.naturalRoads.getValue(terrainSurface))
        GLES30.glUniform2f(shaders.uUvScale, 1f, 1f)
        GLES30.glUniform1f(shaders.uUseTexture, .52f)
        GLES30.glUniform1f(shaders.uMetallic, 0f)
        GLES30.glUniform1f(shaders.uRoughness, 0.94f)
        GLES30.glUniform1f(shaders.uWetness, 0f)
        GLES30.glUniform4f(shaders.uBaseColor, tr, tg, tb, 1f)
        terrainDynamicMesh.draw()
    }

    private fun drawYemeniCityEnvironment(
        centerDistM: Float,
        snap: RenderFrameSnapshot,
        atmo: AtmosphereSnapshot
    ) {
        val behind = when (snap.graphicsQuality) {
            com.masalik.yemen.game.GraphicsQuality.LOW -> 55f
            com.masalik.yemen.game.GraphicsQuality.CINEMATIC -> 160f
            else -> 110f
        }
        val ahead = when (snap.graphicsQuality) {
            com.masalik.yemen.game.GraphicsQuality.LOW -> 145f
            com.masalik.yemen.game.GraphicsQuality.CINEMATIC -> 340f
            com.masalik.yemen.game.GraphicsQuality.ULTRA -> 300f
            else -> 250f
        }
        val minD = ((centerDistM - behind) / 22f).toInt().coerceAtLeast(1) * 22
        val maxD = ((centerDistM + ahead) / 22f).toInt() * 22
        val nightGlow = atmo.nightFactor

        var dInt = minD
        while (dInt <= maxD) {
            val d = dInt.toFloat()
            if (d >= RoadSplineNetwork.TOTAL_ROAD_LENGTH_M - 20f) break
            val sample = RoadSplineNetwork.sampleAt(d)
            if (snap.isLobbyOrGarage && abs(d - centerDistM) < 45f) { dInt += 22; continue }
            val hash = ((dInt * 2654435761L) ushr 16).toInt() and 0x7FFFFFFF

            if (sample.hasTunnel) {
                drawOrientedBox(sample.x, sample.y + 6.8f, sample.z, sample.headingRad, sample.widthM + 3.5f, 1.8f, 22.5f, 0.30f, 0.28f, 0.26f)
                for (side in intArrayOf(-1, 1)) {
                    val lat = side * (sample.widthM * 0.5f + 1.2f)
                    drawOrientedBox(sample.x + sample.rightX * lat, sample.y + 3.4f, sample.z + sample.rightZ * lat, sample.headingRad, 1.8f, 6.8f, 22.5f, 0.34f, 0.31f, 0.28f)
                }
                // Warm overhead tunnel LED ceiling strip
                drawOrientedBox(sample.x, sample.y + 5.85f, sample.z, sample.headingRad, 0.9f, 0.12f, 5.5f, 1f, 0.92f, 0.72f, emR = 1.2f, emG = 0.95f, emB = 0.55f)
            } else if (sample.isUrbanStreet && !com.masalik.yemen.game.CityStreetNetwork.isJunction(d, 15f)) {
                val isModern = sample.isModernBoulevard
                for (side in intArrayOf(-1, 1)) {
                    val building = com.masalik.yemen.game.TerrainDriving.cityBuilding(dInt,side) ?: continue
                    val bHash = building.hash
                    val profile = com.masalik.yemen.game.CityArchitectureCatalog.profile(sample.regionId)
                    val buildingW = building.width
                    val buildingD = building.depth
                    val floors = profile.minFloors + (bHash % profile.floorVariants)
                    val buildingH = floors * 3.5f
                    val lat = building.lane
                    val bx = sample.x + sample.rightX * lat
                    val bz = sample.z + sample.rightZ * lat
                    val by = sample.y + buildingH * 0.5f

                    val isCoastal = sample.regionId == RegionId.COASTAL_ROAD || sample.regionId == RegionId.TIHAMA_PLAINS
                    val isMosqueLandmark = (dInt % 264 == 0) && (side == -1)
                    val use=if(isMosqueLandmark) StreetFront.HOME else CityArchitectureCatalog.streetFront(sample.regionId,bHash,isModern)
                    val elevation = textures.quarterFacades[sample.regionId]
                    val authored = elevation != null && !isMosqueLandmark && bHash % 8 != 0
                    val facadeTex = when {
                        authored -> elevation!!
                        isMosqueLandmark -> textures.heritageMosqueTex
                        sample.regionId == RegionId.COASTAL_ROAD -> textures.adenHeritageTex
                        sample.regionId == RegionId.TIHAMA_PLAINS -> if (bHash % 2 == 0) textures.tihamaCoralTex else textures.zabidBrickTex
                        isModern && (bHash % 7 == 0) -> textures.modernTowerTex
                        sample.regionId == RegionId.SANAA_HIGHLANDS -> textures.sanaaFacadeTex
                        sample.regionId == RegionId.SHIBAM_HADRAMOUT -> textures.shibamMudTex
                        else -> if (bHash % 3 == 0) textures.sanaaFacadeTex else textures.taizStoneTex
                    }
                    val isGlassTower = facadeTex == textures.modernTowerTex || facadeTex == textures.adenCoastalTowerTex
                    val winGlow = nightGlow * (if (isGlassTower) .045f else if (isMosqueLandmark) .04f else .008f)
                    val tintR = if (isGlassTower) 0.98f else if (bHash % 4 == 0) 0.99f else 0.94f
                    val tintG = if (isGlassTower) 0.98f else if (bHash % 4 == 1) 0.95f else 0.92f
                    val tintB = if (isGlassTower) 1.00f else if (bHash % 4 == 2) 0.90f else 0.88f

                    drawOrientedBox(
                        bx, by, bz, sample.headingRad,
                        buildingW, buildingH, buildingD,
                        tintR, tintG, tintB,
                        texId = facadeTex,
                        uvScaleX = 1f, uvScaleY = if (authored) 1f else when (sample.regionId) {
                            RegionId.SHIBAM_HADRAMOUT -> floors * 0.25f
                            else -> floors * 0.5f
                        },
                        emR = winGlow * 0.95f, emG = winGlow * 0.80f, emB = winGlow * (if (isGlassTower) 0.62f else 0.34f),
                        metallic = if (isGlassTower) 0.62f else 0.06f,
                        roughness = if (isGlassTower) 0.16f else 0.74f
                    )
                    if (!isMosqueLandmark) {
                        drawResidentialWindows(sample, bx, bz, buildingW, buildingD, floors,
                            bHash, side, nightGlow, abs(d-centerDistM)<100f)
                    }

                    if (!authored && abs(d - centerDistM) < 82f && snap.graphicsQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                        val frontLat = side * (sample.widthM * 0.5f + 3.65f)
                        val faceX = sample.x + sample.rightX * frontLat
                        val faceZ = sample.z + sample.rightZ * frontLat
                        for (floor in 1..floors) {
                            drawOrientedBox(faceX, sample.y + floor * 3.5f - 0.12f, faceZ, sample.headingRad,
                                0.35f, 0.17f, buildingD * 0.96f, 0.73f, 0.70f, 0.64f, roughness = 0.90f)
                        }
                        // Recessed dark entrance and a stone step ground each building at human scale.
                        drawOrientedBox(faceX, sample.y + 1.12f, faceZ, sample.headingRad,
                            0.23f, 2.24f, 1.25f, 0.15f, 0.12f, 0.10f, roughness = 0.9f)
                        drawOrientedBox(faceX - sample.rightX * side * 0.25f, sample.y + 0.12f,
                            faceZ - sample.rightZ * side * 0.25f, sample.headingRad,
                            0.75f, 0.24f, 1.6f, 0.50f, 0.48f, 0.44f, roughness = 0.95f)
                    }

                    if (!authored && abs(d - centerDistM) < 95f && snap.graphicsQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                        val streetLat = side * (sample.widthM * 0.5f + 3.60f)
                        val faceX = sample.x + sample.rightX * streetLat
                        val faceZ = sample.z + sample.rightZ * streetLat
                        if (profile.gypsumTrim) {
                            drawOrientedBox(faceX, sample.y + 1.38f, faceZ, sample.headingRad,
                                .29f, 2.76f, buildingD*.985f, .68f, .63f, .56f,
                                texId = textures.taizStoneTex, uvScaleY = .65f)
                            for (window in -1..1) {
                                val along = window * buildingD * .25f
                                val wx = faceX + sin(sample.headingRad) * along
                                val wz = faceZ + cos(sample.headingRad) * along
                                drawOrientedBox(wx, sample.y + .69f, wz, sample.headingRad,
                                    .44f, 1.37f, .95f, .27f, .19f, .12f)
                            }
                            // White gypsum floor bands and paired qamariya-scale window surrounds.
                            for (floor in 1 until floors) for (window in -1..1) {
                                val along = window * buildingD * 0.27f
                                val wx = faceX + sin(sample.headingRad) * along
                                val wz = faceZ + cos(sample.headingRad) * along
                                drawOrientedMesh(humanMesh, wx, sample.y + floor * 3.5f + 1.4f, wz,
                                    sample.headingRad, 0f, 0f, 0.28f, 1.45f, 1.3f, 0.91f, 0.89f, 0.82f)
                                drawOrientedMesh(humanMesh, wx - sample.rightX * side * 0.15f,
                                    sample.y + floor * 3.5f + 1.4f, wz - sample.rightZ * side * 0.15f,
                                    sample.headingRad, 0f, 0f, 0.20f, 1.12f, 0.96f, 0.12f, 0.22f, 0.26f)
                            }
                        }
                        if (profile.woodenScreens) {
                            for (floor in 1 until floors) {
                                drawOrientedBox(faceX, sample.y + floor * 3.5f + 1.1f, faceZ,
                                    sample.headingRad, 0.80f, 1.75f, buildingD * 0.65f, 0.30f, 0.23f, 0.17f)
                                for (slat in -3..3) {
                                    val along = slat * buildingD * 0.085f
                                    drawOrientedBox(faceX - sample.rightX * side * 0.42f + sin(sample.headingRad) * along,
                                        sample.y + floor * 3.5f + 1.1f,
                                        faceZ - sample.rightZ * side * 0.42f + cos(sample.headingRad) * along,
                                        sample.headingRad, 0.08f, 1.62f, 0.12f, 0.59f, 0.46f, 0.30f)
                                }
                            }
                        }
                        if (profile.courtyardWalls) {
                            drawOrientedBox(faceX, sample.y + 1.0f, faceZ, sample.headingRad,
                                0.65f, 2.0f, buildingD * 0.95f, 0.72f, 0.56f, 0.39f,
                                texId = textures.zabidBrickTex)
                        }
                    }

                    if (isMosqueLandmark) {
                        // Iconic Yemeni Mosque White Dome + Tall Illuminated Minaret with Golden Finial!
                        val domeBaseY = sample.y + buildingH
                        drawOrientedBox(bx, domeBaseY + 1.2f, bz, sample.headingRad, buildingW * 0.68f, 2.4f, buildingD * 0.68f, 0.96f, 0.95f, 0.91f, emR = nightGlow * 0.22f, emG = nightGlow * 0.20f, emB = nightGlow * 0.14f)
                        drawCone(bx, domeBaseY + 3.8f, bz, buildingW * 0.58f, 3.6f, 0.97f, 0.96f, 0.92f)
                        // Slender Yemeni Minaret Tower on corner
                        val minX = bx + sample.rightX * (side * -buildingW * 0.35f) + sin(sample.headingRad) * (buildingD * 0.35f)
                        val minZ = bz + sample.rightZ * (side * -buildingW * 0.35f) + cos(sample.headingRad) * (buildingD * 0.35f)
                        drawOrientedBox(minX, sample.y + buildingH + 5.5f, minZ, sample.headingRad, 2.1f, 11.5f, 2.1f, 0.95f, 0.93f, 0.88f, texId = textures.heritageMosqueTex, uvScaleX = 0.5f, uvScaleY = 2.0f, emR = nightGlow * 0.30f, emG = nightGlow * 0.26f, emB = nightGlow * 0.15f)
                        drawOrientedBox(minX, sample.y + buildingH + 10.6f, minZ, sample.headingRad, 2.75f, 0.55f, 2.75f, 0.12f, 0.62f, 0.44f, emR = nightGlow * 0.14f, emG = nightGlow * 0.65f, emB = nightGlow * 0.42f)
                        drawCone(minX, sample.y + buildingH + 13.0f, minZ, 1.9f, 3.6f, 0.98f, 0.97f, 0.93f)
                    } else {
                        // Rooftop architectural crown / modern stepped penthouse & LED cornice OR Sana'a parapet
                        drawOrientedBox(
                            bx, sample.y + buildingH + 0.55f, bz, sample.headingRad,
                            buildingW + 0.5f, 0.95f, buildingD + 0.5f,
                            if (isGlassTower) 0.16f else 0.95f,
                            if (isGlassTower) 0.21f else 0.93f,
                            if (isGlassTower) 0.28f else 0.88f,
                            emR = if (isGlassTower) nightGlow * 0.50f else 0f,
                            emG = if (isGlassTower) nightGlow * 0.36f else 0f,
                            emB = if (isGlassTower) nightGlow * (if (isCoastal) 0.48f else 0.12f) else 0f
                        )
                        // Stepped upper architectural tower crown for skyline variety
                        if (isGlassTower && bHash % 2 == 0) {
                            drawOrientedBox(
                                bx, sample.y + buildingH + 2.4f, bz, sample.headingRad,
                                buildingW * 0.62f, 3.2f, buildingD * 0.62f,
                                0.94f, 0.96f, 1.0f,
                                texId = facadeTex, uvScaleX = 0.8f, uvScaleY = 0.5f,
                                emR = winGlow * 0.9f, emG = winGlow * 0.8f, emB = winGlow * 0.65f,
                                metallic = 0.68f, roughness = 0.14f
                            )
                        } else if (!isGlassTower && bHash % 2 == 1) {
                            // Authentic Carved Wooden Yemeni Mashrabiya Balcony projecting toward street
                            val balLat = side * (sample.widthM * 0.5f + 4.05f)
                            drawOrientedBox(
                                sample.x + sample.rightX * balLat, sample.y + buildingH * 0.58f, sample.z + sample.rightZ * balLat,
                                sample.headingRad, 1.15f, 2.2f, buildingD * 0.42f,
                                0.42f, 0.25f, 0.14f, metallic = 0.08f, roughness = 0.72f
                            )
                        }
                    }

                    // Ground-level Modern Mall/Café Storefront OR Authentic Striped Souk Awning + Colorful Neon Sign Accent
                    if (!authored && bHash % 2 == 0 && !isMosqueLandmark) {
                        val shopLat = side * (sample.widthM * 0.5f + 3.65f)
                        drawOrientedBox(
                            sample.x + sample.rightX * shopLat, sample.y + 1.95f, sample.z + sample.rightZ * shopLat,
                            sample.headingRad, 1.4f, 3.5f, buildingD * 0.86f,
                            1f, 1f, 1f,
                            texId = if (isModern) textures.modernMallTex else textures.soukShopTex,
                            uvScaleX = 1f, uvScaleY = 1f,
                            emR = nightGlow * 0.48f, emG = nightGlow * 0.38f, emB = nightGlow * 0.18f,
                            metallic = if (isModern) 0.38f else 0.05f,
                            roughness = if (isModern) 0.22f else 0.72f
                        )
                        if (isModern) {
                            val (nr, ng, nb) = when (bHash % 4) {
                                0 -> Triple(0.98f, 0.68f, 0.12f)
                                1 -> Triple(0.08f, 0.82f, 0.68f)
                                2 -> Triple(0.22f, 0.64f, 0.98f)
                                else -> Triple(0.94f, 0.26f, 0.32f)
                            }
                            drawOrientedBox(
                                sample.x + sample.rightX * (shopLat - side * 0.72f), sample.y + 3.65f, sample.z + sample.rightZ * (shopLat - side * 0.72f),
                                sample.headingRad, 0.14f, 0.42f, buildingD * 0.76f,
                                nr, ng, nb, emR = nr * (0.35f + nightGlow * 0.85f), emG = ng * (0.35f + nightGlow * 0.85f), emB = nb * (0.35f + nightGlow * 0.85f)
                            )
                        }
                    }

                    if (authored && bHash % 3 != 0 && dInt % 44 == 0) {
                        val blockLane = side * (48f + bHash % 6)
                        if (!SabirRoad.overlaps(d, blockLane, 10f) && !RegionalRoads.overlaps(d,blockLane,10f) && !(isCoastal && side > 0)) {
                            val xx = sample.x+sample.rightX*blockLane
                            val zz = sample.z+sample.rightZ*blockLane
                            val hh = buildingH*(.94f+(bHash%5)*.105f)
                            val ground = RoadSplineNetwork.terrainHeightAt(xx,zz,sample,blockLane)
                            drawOrientedBox(xx,ground+hh*.5f,zz,sample.headingRad+.06f*(bHash%3-1),
                                buildingW*1.28f,hh,buildingD*1.3f,.81f,.80f,.75f,texId=facadeTex)
                        }
                    }
                    if (use!=StreetFront.HOME && abs(d-centerDistM)<115f) {
                        val shop = lat-side*(buildingW*.5f+.12f)
                        val open=use.open(snap.worldTimeHours)
                        val useTex=textures.storefrontSigns.getValue(use)
                        val faceX=sample.x+sample.rightX*shop;val faceZ=sample.z+sample.rightZ*shop
                        drawOrientedBox(faceX,sample.y+1.48f,faceZ,sample.headingRad,.18f,2.56f,buildingD*.74f,
                            if(open) .64f else .42f,if(open) .66f else .43f,if(open) .62f else .41f,
                            texId=if(open) textures.soukShopTex else textures.shutterShopTex,
                            emR=if(open)nightGlow*.21f else 0f,emG=if(open)nightGlow*.14f else 0f,emB=if(open)nightGlow*.08f else 0f)
                        drawOrientedBox(sample.x+sample.rightX*shop,sample.y+3.22f,
                            sample.z+sample.rightZ*shop,sample.headingRad,.28f,.68f,3.65f,
                            .98f,.98f,.91f,texId=useTex,
                            emR=if(open)nightGlow*.15f else 0f,emG=if(open)nightGlow*.14f else 0f,emB=if(open)nightGlow*.09f else 0f)
                        if (open) {
                            // Fabric awning over an open shop, one colour per shop type, with a front valance.
                            val awn = awningColors[use.ordinal % awningColors.size]
                            val ax = sample.x + sample.rightX * (shop - side * .62f)
                            val az = sample.z + sample.rightZ * (shop - side * .62f)
                            drawOrientedBox(ax, sample.y + 2.62f, az, sample.headingRad, 1.25f, .07f, buildingD * .74f, 1f, 1f, 1f, texId = awningClothTex(use.ordinal), roughness = .95f)
                            val fx = sample.x + sample.rightX * (shop - side * 1.22f)
                            val fz = sample.z + sample.rightZ * (shop - side * 1.22f)
                            drawOrientedBox(fx, sample.y + 2.5f, fz, sample.headingRad, .05f, .22f, buildingD * .74f, .92f, .92f, .92f, texId = awningClothTex(use.ordinal), roughness = .95f)
                        }
                    }

                    // Multi-Frond Ornamental Boulevard Palm Trees + Stone Planter Box lining Modern Yemeni Sidewalks
                    if (isModern && dInt % 44 == 22) {
                        val palmLat = side * (sample.widthM * 0.5f + 2.25f)
                        val px = sample.x + sample.rightX * palmLat
                        val pz = sample.z + sample.rightZ * palmLat
                        val tree = if (isCoastal) palmMeshes else hillTreeMeshes
                        val scale = .58f+(bHash%4)*.055f
                        for ((mat,mesh) in tree) drawOrientedMesh(mesh,px,sample.y+.15f,pz,
                            sample.headingRad+bHash%9,0f,0f,scale,scale,scale,mat.r,mat.g,mat.b,roughness=.94f)

                    }
                }

                // Overhead Modern Green Highway Directional Gantry every 330m in modern boulevards
                if (isModern && dInt % 330 == 110) {
                    val hw = sample.widthM * 0.5f + 1.1f
                    for (side in intArrayOf(-1, 1)) {
                        drawOrientedBox(
                            sample.x + sample.rightX * (side * hw), sample.y + 3.6f, sample.z + sample.rightZ * (side * hw),
                            sample.headingRad, 0.34f, 7.2f, 0.34f, 0.62f, 0.66f, 0.70f, metallic = 0.6f, roughness = 0.3f
                        )
                    }
                    drawOrientedBox(
                        sample.x, sample.y + 6.5f, sample.z, sample.headingRad,
                        sample.widthM + 2.6f, 1.35f, 0.32f,
                        0.06f, 0.44f, 0.26f,
                        emR = 0.04f, emG = 0.24f + nightGlow * 0.22f, emB = 0.14f + nightGlow * 0.12f
                    )
                }
            } else {
                // Mountain / Wadi / Desert Scenery + Reflective Curve Chevron Warning Signs on sharp bends!
                val side = if (hash % 2 == 0) 1 else -1
                val lat = side * (sample.widthM * 0.5f + 5.5f + (hash % 7))
                val tx = sample.x + sample.rightX * lat
                val tz = sample.z + sample.rightZ * lat
                val ty = RoadSplineNetwork.terrainHeightAt(tx, tz, sample, lat)

                val tree = when (sample.regionId) {
                    RegionId.MASALIK_DESERT, RegionId.SHIBAM_HADRAMOUT,
                    RegionId.TIHAMA_PLAINS, RegionId.COASTAL_ROAD -> palmMeshes
                    else -> hillTreeMeshes
                }
                val scale = .76f + (hash%13)*.043f
                if (!SabirRoad.overlaps(d,lat,2f) && !RegionalRoads.overlaps(d,lat,2f)) for ((m, mesh) in tree) drawOrientedMesh(mesh,tx,ty,tz,sample.headingRad+hash%11,
                    0f,0f,scale,scale,scale,m.r,m.g,m.b,roughness=.93f)

                // Reflective Curve Chevron Signs (>>>) on outside of sharp mountain switchbacks!
                if (abs(sample.curvatureRadPerM) > 0.0046f) {
                    val outerSide = if (sample.curvatureRadPerM > 0f) -1 else 1
                    val cLat = outerSide * (sample.widthM * 0.5f + 1.05f)
                    val cx = sample.x + sample.rightX * cLat
                    val cz = sample.z + sample.rightZ * cLat
                    drawOrientedBox(cx, sample.y + 0.8f, cz, sample.headingRad, 0.10f, 1.6f, 0.10f, 0.55f, 0.58f, 0.62f)
                    drawOrientedBox(
                        cx, sample.y + 1.65f, cz, sample.headingRad,
                        0.95f, 0.85f, 0.10f, 1f, 0.94f, 0.80f,
                        texId = textures.curveChevronTex,
                        emR = 0.28f + nightGlow * 0.42f, emG = 0.22f + nightGlow * 0.32f, emB = 0.02f
                    )
                }

                // Steel guardrail posts with amber night reflectors
                for (gSide in intArrayOf(-1, 1)) {
                    val gLat = gSide * (sample.widthM * 0.5f + 0.60f)
                    if (SabirRoad.overlaps(d,gLat,1.5f) || RegionalRoads.overlaps(d,gLat,1.5f)) continue
                    drawOrientedBox(
                        sample.x + sample.rightX * gLat, sample.y + 0.46f, sample.z + sample.rightZ * gLat,
                        sample.headingRad, 0.24f, 0.86f, 1.4f, 0.86f, 0.84f, 0.80f,
                        emR = nightGlow * 0.25f, emG = nightGlow * 0.15f
                    )
                }
            }

            if (sample.regionId == RegionId.COASTAL_ROAD) {
                val seaLat = sample.widthM * 0.5f + 46f
                GLES30.glUniform1f(shaders.uWaterTime, weatherAnimTime)
                drawOrientedBox(
                    sample.x + sample.rightX * seaLat, sample.y - 2.6f, sample.z + sample.rightZ * seaLat,
                    sample.headingRad, 80f, 0.4f, 24f,
                    0.035f, 0.30f, 0.40f, metallic = 0.42f, roughness = 0.19f
                )
                GLES30.glUniform1f(shaders.uWaterTime, -1f)
            }
            for (side in intArrayOf(-1,1)) {
                if (StreetLighting.hasFixture(sample,dInt,side)) drawStreetFixture(sample,side,nightGlow)
            }
            dInt += 22
        }

        drawTaizBoulevard(centerDistM, snap.graphicsQuality, nightGlow)
        drawJourneyScenery(centerDistM)

        // Service Stations (Fuel Canopies, Workshops & Car Washes)
        for (poi in RoadSplineNetwork.WORLD_POIS) {
            if (abs(poi.distanceM - centerDistM) > 220f) continue
            if (poi.type !in listOf("fuel", "workshop", "car_wash")) continue
            val s = RoadSplineNetwork.sampleAt(poi.distanceM)
            val px = s.x + s.rightX * poi.lateralOffsetM
            val pz = s.z + s.rightZ * poi.lateralOffsetM
            val (ar, ag, ab) = when (poi.type) {
                "fuel" -> Triple(0.95f, 0.60f, 0.10f)
                "workshop" -> Triple(0.18f, 0.56f, 0.88f)
                else -> Triple(0.10f, 0.72f, 0.52f)
            }
            drawOrientedBox(px, s.y + 4.6f, pz, s.headingRad, 6.2f, 0.7f, 9.5f, ar, ag, ab, emR = ar * 0.45f, emG = ag * 0.45f, emB = ab * 0.45f)
            drawOrientedBox(px, s.y + 2.2f, pz + 3.2f, s.headingRad, 0.5f, 4.4f, 0.5f, 0.85f, 0.85f, 0.88f)
            drawOrientedBox(px, s.y + 2.2f, pz - 3.2f, s.headingRad, 0.5f, 4.4f, 0.5f, 0.85f, 0.85f, 0.88f)
        }

        // Live Traffic Signal Gantries & Zebra Crosswalks
        for (sig in snap.livingWorld.trafficSignals) {
            if (abs(sig.def.distanceM - centerDistM) > 200f) continue
            val s = RoadSplineNetwork.sampleAt(sig.def.distanceM)

            val cwSample = RoadSplineNetwork.sampleAt(sig.def.distanceM + 2.5f)
            drawOrientedQuad(cwSample.x, cwSample.y + 0.06f, cwSample.z, cwSample.headingRad, cwSample.widthM - 0.6f, 3.8f, textures.crosswalkTex)

            val poleLat = s.widthM * 0.5f + 0.9f
            val px = s.x + s.rightX * poleLat
            val pz = s.z + s.rightZ * poleLat
            drawOrientedBox(px, s.y + 3.2f, pz, s.headingRad, 0.22f, 6.4f, 0.22f, 0.22f, 0.24f, 0.28f, metallic = 0.5f, roughness = 0.35f)
            drawOrientedBox(px - s.rightX * 2.4f, s.y + 6.1f, pz - s.rightZ * 2.4f, s.headingRad, 4.9f, 0.22f, 0.22f, 0.22f, 0.24f, 0.28f, metallic = 0.5f, roughness = 0.35f)

            val bx = px - s.rightX * 3.6f
            val bz = pz - s.rightZ * 3.6f
            drawOrientedBox(bx, s.y + 5.7f, bz, s.headingRad, 0.65f, 1.75f, 0.55f, 0.10f, 0.11f, 0.14f)

            val redOn = sig.phase == TrafficSignalPhase.RED
            val yelOn = sig.phase == TrafficSignalPhase.YELLOW
            val grnOn = sig.phase == TrafficSignalPhase.GREEN
            drawOrientedBox(bx, s.y + 6.22f, bz, s.headingRad, 0.42f, 0.38f, 0.62f, if (redOn) 1f else 0.22f, 0.06f, 0.06f, emR = if (redOn) 1.8f else 0f)
            drawOrientedBox(bx, s.y + 5.72f, bz, s.headingRad, 0.42f, 0.38f, 0.62f, if (yelOn) 1f else 0.22f, if (yelOn) 0.85f else 0.18f, 0.05f, emR = if (yelOn) 1.5f else 0f, emG = if (yelOn) 1.15f else 0f)
            drawOrientedBox(bx, s.y + 5.22f, bz, s.headingRad, 0.42f, 0.38f, 0.62f, 0.06f, if (grnOn) 1f else 0.20f, 0.20f, emG = if (grnOn) 1.8f else 0f)
        }

        // Mission Finish Archway Banner
        val finishM = snap.finishDistanceM
        if (finishM != null && abs(finishM - centerDistM) < 230f) {
            val s = RoadSplineNetwork.sampleAt(finishM)
            if (snap.isStop) {
                val x = s.x + s.rightX * snap.objectiveLane
                val z = s.z + s.rightZ * snap.objectiveLane
                for (side in intArrayOf(-1, 1)) {
                    drawOrientedBox(x + s.rightX * side * 2.4f, s.y + .10f, z + s.rightZ * side * 2.4f,
                        s.headingRad, .16f, .07f, 12f, .95f, .74f, .15f)
                    drawOrientedBox(x + sin(s.headingRad) * side * 6f, s.y + .10f, z + cos(s.headingRad) * side * 6f,
                        s.headingRad, 4.8f, .07f, .16f, .95f, .74f, .15f)
                }
                return
            }
            for (side in intArrayOf(-1, 1)) {
                val lat = side * (s.widthM * 0.5f + 0.8f)
                drawOrientedBox(s.x + s.rightX * lat, s.y + 3.5f, s.z + s.rightZ * lat, s.headingRad, 0.5f, 7f, 0.5f, 0.96f, 0.62f, 0.06f, emR = 0.55f, emG = 0.32f)
            }
            drawOrientedBox(s.x, s.y + 6.6f, s.z, s.headingRad, s.widthM + 2.2f, 1.1f, 0.7f, 0.96f, 0.62f, 0.06f, emR = 0.65f, emG = 0.40f)
        }
    }

    /** Iconic Yemeni Roundabouts (جولة القصر، العدين، المصباحي، كالتكس) with Central Monuments & Branching 4-Way Cross-Streets! */
    private fun drawStreetFixture(s: RoadSample, side: Int, night: Float) {
        val pole = StreetLighting.poleLane(s,side)
        fun box(lane: Float, y: Float, w: Float, h: Float, d: Float,
                r: Float, g: Float, b: Float, er: Float=0f, eg: Float=0f, eb: Float=0f) {
            drawOrientedBox(s.x+s.rightX*lane,s.y+y,s.z+s.rightZ*lane,s.headingRad,
                w,h,d,r,g,b,emR=er,emG=eg,emB=eb)
        }
        box(pole,3.6f,.16f,7.2f,.16f,.30f,.32f,.34f)
        box(pole,.27f,.30f,.54f,.30f,.32f,.32f,.31f)
        box(pole-side*.85f,7.15f,1.78f,.12f,.16f,.32f,.35f,.39f)
        val lamp = pole-side*StreetLighting.ARM_REACH
        box(lamp,7.09f,.68f,.20f,.48f,.22f,.25f,.28f)
        val glow = StreetLighting.dusk(night)*2.5f
        val cool = s.isModernBoulevard
        box(lamp,StreetLighting.LAMP_HEIGHT,.56f,.075f,.39f,
            .76f,.77f,.69f,glow*(if(cool) .80f else 1f),glow*(if(cool) .93f else .73f),
            glow*(if(cool) 1f else .35f))
    }

    private fun drawResidentialWindows(s: RoadSample, x: Float, z: Float, width: Float,
                                       depth: Float, floors: Int, hash: Int, side: Int,
                                       night: Float, close: Boolean) {
        val glow = StreetLighting.dusk(night)
        if (!close && glow < .05f) return
        val fx = sin(s.headingRad)
        val fz = cos(s.headingRad)
        val paneWidth = (depth*.115f).coerceIn(.9f,1.35f)
        val streetFace = -side * (width*.5f+.04f)
        for (floor in 0 until floors) for (room in 0..2) {
            if (floor==0 && room==1) continue
            val lit = StreetLighting.occupied(hash,floor,room)
            if (!close && !lit) continue
            val along = (room-1)*depth*.27f
            val px = x+s.rightX*streetFace+fx*along
            val pz = z+s.rightZ*streetFace+fz*along
            val y = s.y+floor*3.5f+2.05f
            val color = StreetLighting.windowColor(hash,floor,room)
            val light = if(lit) glow*(if(color==0) .84f else 1.12f) else 0f
            val warm = color!=2
            if(close) drawOrientedBox(px,y,pz,s.headingRad,.11f,1.38f,paneWidth+.16f,
                .28f,.23f,.19f,roughness=.87f)
            val glassX=px-s.rightX*side*.071f
            val glassZ=pz-s.rightZ*side*.071f
            drawOrientedBox(glassX,y,glassZ,s.headingRad,.046f,1.14f,paneWidth,
                .12f,.15f,.17f,emR=light*(if(warm) 1f else .72f),
                emG=light*(if(warm) .72f else .88f),emB=light*(if(warm) .38f else 1f),
                metallic=.26f,roughness=.42f)
            if(close) {
                // Dark mullions are in front of the illuminated rooms.
                drawOrientedBox(glassX-s.rightX*side*.034f,y,glassZ-s.rightZ*side*.034f,
                    s.headingRad,.025f,1.18f,.053f,.19f,.16f,.13f)
            }
        }
    }


    /** Taiz main street slice: zebra crossings, kerb bollards, kerb trees and the pocket park. Boxes only, so it batches. */
    private fun drawTaizBoulevard(centerDistM: Float, quality: com.masalik.yemen.game.GraphicsQuality, nightGlow: Float) {
        val tb = com.masalik.yemen.game.TaizBoulevard
        if (abs(tb.centerM - centerDistM) > 200f) return
        val low = quality == com.masalik.yemen.game.GraphicsQuality.LOW
        val lift = 0.19f
        // Zebra crossings on the carriageway.
        for (z in tb.zebras) {
            if (abs(z.d - centerDistM) > 170f) continue
            val s = RoadSplineNetwork.sampleAt(z.d)
            drawOrientedQuad(s.x, s.y + 0.06f, s.z, s.headingRad, s.widthM - 0.6f, 3.8f, textures.crosswalkTex)
        }
        for (p in tb.props) {
            if (abs(p.d - centerDistM) > 150f) continue
            val s = RoadSplineNetwork.sampleAt(p.d)
            val lane = tb.propLane(s.widthM, p.kind, p.side)
            val x = s.x + s.rightX * lane; val z = s.z + s.rightZ * lane
            when (p.kind) {
                com.masalik.yemen.game.TaizBoulevard.PropKind.BOLLARD -> {
                    drawOrientedBox(x, s.y + lift + 0.42f, z, s.headingRad, 0.17f, 0.84f, 0.17f, 0.20f, 0.21f, 0.24f, metallic = 0.4f, roughness = 0.45f)
                    drawOrientedBox(x, s.y + lift + 0.70f, z, s.headingRad, 0.18f, 0.10f, 0.18f, 0.96f, 0.80f, 0.10f, emR = nightGlow * 0.25f, emG = nightGlow * 0.20f)
                }
                com.masalik.yemen.game.TaizBoulevard.PropKind.KERB_TREE -> {
                    if (low) continue
                    drawOrientedBox(x, s.y + lift + 0.17f, z, s.headingRad, 1.1f, 0.34f, 1.1f, 0.62f, 0.60f, 0.55f, texId = textures.parkStoneTex, roughness = 0.9f)
                    for ((mat, mesh) in hillTreeMeshes) drawOrientedMesh(mesh, x, s.y + lift + 0.30f, z, s.headingRad + p.d, 0f, 0f, 0.46f, 0.46f, 0.46f, mat.r, mat.g, mat.b, roughness = .94f)
                }
            }
        }
        // Pocket park.
        val pk = tb.park
        if (abs(pk.centerM - centerDistM) > 150f) return
        val c = RoadSplineNetwork.sampleAt(pk.centerM)
        val h = c.headingRad
        val front = tb.parkFrontLane(c.widthM)
        fun px(dd: Float, depth: Float): Triple<Float, Float, Float> {
            val s = RoadSplineNetwork.sampleAt(pk.centerM + dd)
            val lane = pk.side * (front + depth)
            return Triple(s.x + s.rightX * lane, s.y, s.z + s.rightZ * lane)
        }
        val len = pk.halfLenM * 2f
        // Lawn slab, from below the terrain up to just above the sidewalk level.
        val (gx, gy, gz) = px(0f, pk.depthM * .5f)
        drawOrientedBox(gx, gy + lift * .5f - 0.1f, gz, h, pk.depthM, lift + 0.2f, len, 0.30f, 0.50f, 0.22f, roughness = 0.97f)
        // Stone path from the gate to the fountain.
        val (pxx, pyy, pzz) = px(0f, tb.FOUNTAIN_LANE_FROM_WALL * .5f)
        drawOrientedBox(pxx, pyy + lift + 0.105f, pzz, h, tb.FOUNTAIN_LANE_FROM_WALL, 0.02f, 2.4f, 0.80f, 0.74f, 0.62f, texId = textures.parkStoneTex, uvScaleX = 3f, uvScaleY = 1f)
        // Perimeter walls: road side (with the gate), the two ends, and the back.
        val gateHalf = pk.gateHalfM
        val half = pk.halfLenM
        for (sgn in intArrayOf(-1, 1)) {
            val segLen = half - gateHalf
            val (wx, wy, wz) = px(sgn * (gateHalf + segLen * .5f), tb.WALL_THICK * .5f)
            drawOrientedBox(wx, wy + lift + 0.45f, wz, h, tb.WALL_THICK, 0.9f, segLen, 0.80f, 0.76f, 0.68f, texId = textures.parkStoneTex, uvScaleX = 1f, uvScaleY = 2f)
            val (ex, ey, ez) = px(sgn * half, pk.depthM * .5f)
            drawOrientedBox(ex, ey + lift + 0.45f, ez, h, pk.depthM, 0.9f, tb.WALL_THICK, 0.80f, 0.76f, 0.68f, texId = textures.parkStoneTex)
            val (pr, py2, pz2) = px(sgn * gateHalf, tb.WALL_THICK * .5f)
            drawOrientedBox(pr, py2 + lift + 0.8f, pz2, h, 0.5f, 1.6f, 0.5f, 0.85f, 0.82f, 0.74f, texId = textures.parkStoneTex)
        }
        val (bwx, bwy, bwz) = px(0f, pk.depthM)
        drawOrientedBox(bwx, bwy + lift + 0.45f, bwz, h, tb.WALL_THICK, 0.9f, len, 0.80f, 0.76f, 0.68f, texId = textures.parkStoneTex, uvScaleY = 6f)
        // Fountain: stone basin, water, pedestal and bowl.
        val (fx, fy, fz) = px(0f, tb.FOUNTAIN_LANE_FROM_WALL)
        drawOrientedBox(fx, fy + lift + 0.28f, fz, h, 4.4f, 0.56f, 4.4f, 0.78f, 0.74f, 0.66f, texId = textures.parkStoneTex)
        GLES30.glUniform1f(shaders.uWaterTime, weatherAnimTime)
        drawOrientedBox(fx, fy + lift + 0.52f, fz, h, 3.9f, 0.08f, 3.9f, 0.10f, 0.42f, 0.58f, emR = 0.02f + nightGlow * 0.10f, emG = 0.05f + nightGlow * 0.18f, emB = 0.08f + nightGlow * 0.28f, metallic = 0.4f, roughness = 0.12f)
        GLES30.glUniform1f(shaders.uWaterTime, -1f)
        drawOrientedBox(fx, fy + lift + 1.0f, fz, h, 0.5f, 1.2f, 0.5f, 0.80f, 0.76f, 0.68f, texId = textures.parkStoneTex)
        drawOrientedBox(fx, fy + lift + 1.68f, fz, h, 1.5f, 0.22f, 1.5f, 0.80f, 0.76f, 0.68f, texId = textures.parkStoneTex)
        // Benches either side of the path, backs to the outside.
        for ((o, depth) in tb.parkBenches) {
            val (bx, by, bz) = px(o, depth)
            // Scanned CC0 bench (Poly Haven painted_wooden_bench); the back faces away from the path.
            drawProp("painted_wooden_bench", bx, by + lift, bz, if (o < 0f) h else h + PI.toFloat(), 1.45f)
        }
        // Pedestrian lamps (scanned CC0 street_lamp_01) along the path edge.
        if (!low) for (o in floatArrayOf(-pk.halfLenM * .5f, 0f, pk.halfLenM * .5f)) {
            val (lx, ly, lz) = px(o, 1.2f)
            drawProp("street_lamp_01", lx, ly + lift, lz, h, 1f)
        }
        // Trees.
        val trees = if (low) tb.parkTrees.take(2) else tb.parkTrees
        for ((o, depth) in trees) {
            val (tx, ty, tz) = px(o, depth)
            for ((mat, mesh) in hillTreeMeshes) drawOrientedMesh(mesh, tx, ty + lift + 0.1f, tz, h + o, 0f, 0f, 0.8f, 0.8f, 0.8f, mat.r, mat.g, mat.b, roughness = .94f)
        }
    }

    private fun drawMarketStalls(centerDistM: Float, atmo: AtmosphereSnapshot, hour: Float) {
        for (stand in CityLife.stands) {
                val d = stand.station
                if (abs(d-centerDistM)>130f) continue
                val s = RoadSplineNetwork.sampleAt(d)
                val lat = stand.lane
                val x = s.x + s.rightX * lat; val z = s.z + s.rightZ * lat
                val open = stand.open(hour)
                val (r,g,b) = when(stand.goods) {
                    MarketGoods.PRODUCE -> Triple(.28f,.48f,.27f)
                    MarketGoods.COFFEE_SPICES -> Triple(.62f,.29f,.13f)
                    MarketGoods.TEXTILES -> Triple(.29f,.39f,.60f)
                    MarketGoods.FISH -> Triple(.18f,.51f,.58f)
                    MarketGoods.GROCERIES -> Triple(.72f,.51f,.19f)
                }
                // Near open produce stands use the image-to-3D produce cart scan (own canopy and fruit).
                val useStallScan = stand.goods==MarketGoods.PRODUCE && open &&
                    frameQuality!=com.masalik.yemen.game.GraphicsQuality.LOW && abs(d-centerDistM)<60f
                if (useStallScan) {
                    drawProp("stall_trellis", x, s.y, z, s.headingRad, 2.4f)
                } else {
                drawOrientedBox(x, s.y + 0.67f, z, s.headingRad, 1.05f, 1.1f, 2.8f, 0.38f, 0.24f, 0.13f)
                for (end in intArrayOf(-1, 1)) for (side in intArrayOf(-1,1)) drawOrientedBox(
                    x + sin(s.headingRad)*end*1.4f+s.rightX*side*.62f,
                    s.y+1.35f,z+cos(s.headingRad)*end*1.4f+s.rightZ*side*.62f,
                    s.headingRad,.065f,2.7f,.065f,.25f,.23f,.19f)
                val canopyTex = if (stand.goods==MarketGoods.TEXTILES) textures.saduWeaveTex else awningClothTex(stand.seed)
                if (frameQuality!=com.masalik.yemen.game.GraphicsQuality.LOW)
                    drawOrientedBox(x,s.y+2.67f,z,s.headingRad,1.8f,.12f,3.3f,1f,1f,1f,texId=canopyTex,roughness=.9f)
                else drawOrientedBox(x,s.y+2.67f,z,s.headingRad,1.8f,.12f,3.3f,r,g,b)
                // Hanging front valance and a closed shutter at night.
                if (frameQuality!=com.masalik.yemen.game.GraphicsQuality.LOW)
                    drawOrientedBox(x+s.rightX*.83f,s.y+2.50f,z+s.rightZ*.83f,s.headingRad,.07f,.24f,3.3f,.92f,.92f,.92f,texId=canopyTex,roughness=.9f)
                else drawOrientedBox(x+s.rightX*.83f,s.y+2.50f,z+s.rightZ*.83f,s.headingRad,.07f,.24f,3.3f,r,g,b)
                if (!open) {
                    drawOrientedBox(x+s.rightX*.57f,s.y+1.85f,z+s.rightZ*.57f,s.headingRad,.08f,1.20f,2.8f,.38f,.39f,.37f,metallic=.28f)
                    continue
                }
                for (crate in -1..1) {
                    val along = crate * 0.82f
                    drawProp("wooden_crate_01", x + sin(s.headingRad) * along, s.y + 1.155f, z + cos(s.headingRad) * along, s.headingRad, 1.03f, 0.75f, 1.65f)
                    if (frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) for (fruit in -1..1) {
                        val (pr,pg,pb)=when(stand.goods) {
                            MarketGoods.PRODUCE -> if(crate==0) Triple(.76f,.20f,.11f) else Triple(.28f,.58f,.14f)
                            MarketGoods.COFFEE_SPICES -> if(crate==0) Triple(.68f,.37f,.12f) else Triple(.38f,.19f,.09f)
                            MarketGoods.TEXTILES -> Triple(.23f+crate*.06f,.29f+fruit*.08f,.47f)
                            MarketGoods.FISH -> Triple(.65f,.71f,.73f)
                            MarketGoods.GROCERIES -> Triple(.83f,.69f,.44f)
                        }
                        val width=if(stand.goods==MarketGoods.FISH) .13f else .25f
                        val depth=if(stand.goods==MarketGoods.TEXTILES || stand.goods==MarketGoods.FISH) .36f else .25f
                        drawOrientedMesh(humanMesh, x + s.rightX * fruit * 0.20f + sin(s.headingRad) * along,
                            s.y + 1.46f, z + s.rightZ * fruit * 0.20f + cos(s.headingRad) * along,
                            s.headingRad, 0f, 0f, width, if(stand.goods==MarketGoods.TEXTILES) .095f else .21f, depth,pr,pg,pb)
                    }
                }
                for (end in intArrayOf(-1, 1)) drawProp("wicker_basket_01", x + sin(s.headingRad) * end * 1.2f, s.y + 1.155f, z + cos(s.headingRad) * end * 1.2f, s.headingRad + end * .6f, 1.6f)
                }
                // Stall keeper: image-to-3D vendor scan (about 1.72 m tall), standing behind the counter facing the road.
                if (frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                    val keeperLift = if (s.isUrbanStreet) .18f else 0f
                    drawProp("vendor_trellis", x - s.rightX * 1.15f, s.y + keeperLift, z - s.rightZ * 1.15f,
                        s.headingRad + PI.toFloat() * .5f, 1.72f)
                }
                // A seated resident (image-to-3D scan, cross-legged) resting at the customer side of some open stands.
                if (open && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW &&
                    abs(d-centerDistM)<70f) {
                    val seatLift = if (s.isUrbanStreet) .18f else 0f
                    drawProp("resident_seated_trellis", x + s.rightX * 1.9f + sin(s.headingRad) * .8f, s.y + seatLift,
                        z + s.rightZ * 1.9f + cos(s.headingRad) * .8f, s.headingRad - PI.toFloat() * .5f, 1.0f)
                }
                if (atmo.nightFactor > 0.25f) drawOrientedBox(x, s.y + 2.48f, z, s.headingRad,
                    0.12f, 0.18f, 0.14f, 1f, 0.78f, 0.41f, emR = 0.9f, emG = 0.55f, emB = 0.18f)
        }
    }

    private fun drawCommercialParking(center:Float) {
        for(bay in CityLife.parkingBays) {
            val d=bay.position.d; val l=bay.position.l
            if(abs(d-center)>125f) continue
            val s=RoadSplineNetwork.sampleAt(d)
            for(edge in listOf(-1f,1f)) {
                val lane=l+edge*1.25f
                drawOrientedBox(s.x+s.rightX*lane,s.y+.045f,s.z+s.rightZ*lane,s.headingRad,.075f,.015f,6.2f,.86f,.86f,.75f)
                val end=s.headingRad
                drawOrientedBox(s.x+s.rightX*l+sin(end)*edge*3.1f,s.y+.045f,s.z+s.rightZ*l+cos(end)*edge*3.1f,end,
                    2.5f,.015f,.075f,.86f,.86f,.75f)
            }
        }
    }

    private fun drawJourneyScenery(center: Float) {
        fun model(meshes: Map<JourneyScenery.Finish, GpuMesh>, s: RoadSample, lane: Float,
                  y: Float, angle: Float = 0f, roll: Float = 0f, scale: Float = 1f) {
            for ((m, mesh) in meshes) drawOrientedMesh(mesh, s.x + s.rightX * lane, y,
                s.z + s.rightZ * lane, s.headingRad + angle, 0f, roll, scale, scale, scale,
                m.r, m.g, m.b, roughness = .86f)
        }
        if (abs(center - YemenJourneys.TAIZ_MARKET_M) < 215f) {
            val s = RoadSplineNetwork.sampleAt(YemenJourneys.TAIZ_MARKET_M)
            model(marketMeshes, s, 41.2f, s.y + .23f)
        }
        if (abs(center - YemenJourneys.SABIR_LOOKOUT_M) < 370f) {
            val s = RoadSplineNetwork.sampleAt(YemenJourneys.SABIR_LOOKOUT_M)
            model(sabirMeshes, s, s.widthM * .5f + 1.9f, s.y)
        }
        if (abs(center - 1620f) < 390f) {
            val s = RoadSplineNetwork.sampleAt(1620f)
            val lane = -74f
            val base = RoadSplineNetwork.terrainHeightAt(s.x+s.rightX*lane, s.z+s.rightZ*lane, s, lane)
            model(fortMeshes, s, lane, base, .24f)
        }
        if (abs(center - YemenJourneys.GATE_M) < 290f) {
            val s = RoadSplineNetwork.sampleAt(YemenJourneys.GATE_M)
            model(gateMeshes, s, 0f, s.y)
        }
        if (abs(center - YemenJourneys.FARM_M) < 245f) {
            for (i in -2..2) {
                val s = RoadSplineNetwork.sampleAt(YemenJourneys.FARM_M + i * 32f)
                val lane = -(s.widthM * .5f + 10f)
                val base = RoadSplineNetwork.terrainHeightAt(s.x+s.rightX*lane, s.z+s.rightZ*lane, s, lane)
                model(coffeeMeshes, s, lane, base)
            }
        }
        if (abs(center - YemenJourneys.HARBOUR_M) < 240f) {
            for (section in -3..3) {
                val edge = RoadSplineNetwork.sampleAt(YemenJourneys.HARBOUR_M + section*13f)
                val offset = edge.widthM*.5f+7f
                val x=edge.x+edge.rightX*offset
                val z=edge.z+edge.rightZ*offset
                drawOrientedBox(x,edge.y-.45f,z,edge.headingRad,.88f,1.8f,12.95f,
                    .61f,.55f,.45f,texId=textures.taizStoneTex,uvScaleX=1.7f)
                drawOrientedBox(x,edge.y+.54f,z,edge.headingRad,1f,.18f,13f,.77f,.71f,.60f)
            }
            for (i in -1..2) {
                val s = RoadSplineNetwork.sampleAt(YemenJourneys.HARBOUR_M + i * 24f)
                val phase = weatherAnimTime * .85f + i * 2.1f
                model(boatMeshes, s, 58f + 5f*i, s.y - 2.4f + .12f*sin(phase),
                    .28f*i, 2.8f*sin(phase), 1.05f + .09f*i)
            }
            for (d in QuayHumps.centers) {
                val s = RoadSplineNetwork.sampleAt(d)
                drawOrientedMesh(humpMesh,s.x,s.y+.036f,s.z,s.headingRad,
                    -kotlin.math.atan(s.gradePct/100f)*180f/PI.toFloat(),0f,1f,1f,1f,.80f,.59f,.24f)
            }
        }
    }

    private fun drawTaizLandmarks(center: Float) {
        fun box(d: Float, lane: Float, y: Float, w: Float, h: Float, l: Float, r: Float, g: Float, b: Float) {
            val s = RoadSplineNetwork.sampleAt(d)
            drawOrientedBox(s.x + s.rightX * lane, s.y + y, s.z + s.rightZ * lane, s.headingRad,
                w,h,l,r,g,b)
        }
        if (abs(center - 230f) < 240f) {
            val ramp = com.masalik.yemen.game.TaizDriveway
            for (i in 0..11) {
                val d = ramp.distance - ramp.length * .5f + (i+.5f) * ramp.length / 12f
                val h = ramp.height(d, ramp.lane)
                box(d,ramp.lane,.24f+h/2,ramp.width,h+.02f,ramp.length/12f,.66f,.63f,.54f)
            }
        }
    }

    private fun drawRoundaboutsAndCrossStreets(centerDistM: Float, atmo: AtmosphereSnapshot) {
        val nightGlow = atmo.nightFactor
        for (rb in RoadSplineNetwork.ROUNDABOUTS) {
            if (abs(rb.distanceM - centerDistM) > 220f) continue
            val s = RoadSplineNetwork.sampleAt(rb.distanceM)
            val crossHeading = s.headingRad + (PI.toFloat() * 0.5f)

            // Branching 4-Way Perpendicular Asphalt Cross-Street extending ±48m left & right!
            drawOrientedQuad(s.x, s.y + 0.045f, s.z, crossHeading, 11.4f, 96f, textures.modernBoulevardTex)
            // Flanking sidewalks along the branching cross-street
            for (side in intArrayOf(-1, 1)) {
                val off = side * 7.4f
                val fwdX = sin(s.headingRad); val fwdZ = cos(s.headingRad)
                drawOrientedBox(
                    s.x + fwdX * off, s.y + 0.14f, s.z + fwdZ * off,
                    crossHeading, 2.8f, 0.24f, 82f, 0.88f, 0.86f, 0.82f, texId = textures.sidewalkStoneTex, uvScaleX = 1f, uvScaleY = 12f
                )
            }
            // Crosswalks at the 4 mouths of the roundabout
            for (dir in intArrayOf(-1, 1)) {
                drawOrientedQuad(s.x + s.rightX * (dir * 13.5f), s.y + 0.065f, s.z + s.rightZ * (dir * 13.5f), crossHeading, 10.6f, 3.2f, textures.crosswalkTex)
            }

            // Central Landscaped Roundabout Stone Island & Glowing Fountain/Monument
            drawOrientedBox(s.x, s.y + 0.36f, s.z, s.headingRad, 6.2f, 0.62f, 6.2f, 0.82f, 0.78f, 0.72f, texId = textures.sidewalkStoneTex)
            drawOrientedBox(s.x, s.y + 0.68f, s.z, s.headingRad, 5.2f, 0.18f, 5.2f, 0.14f, 0.48f, 0.22f) // Green turf garden bed

            // Illuminated fountain/arch monument centerpiece
            val glow = 0.25f + nightGlow * 1.1f
            when (rb.monumentStyle) {
                0 -> { // Illuminated Yemeni Arch & Water Fountain
                    drawOrientedBox(s.x, s.y + 0.95f, s.z, s.headingRad, 3.2f, 0.45f, 3.2f, 0.12f, 0.62f, 0.88f, emR = 0.05f, emG = glow * 0.45f, emB = glow * 0.85f, metallic = 0.7f, roughness = 0.12f)
                    drawOrientedBox(s.x, s.y + 3.2f, s.z, s.headingRad, 0.85f, 4.4f, 0.85f, 0.92f, 0.84f, 0.68f, texId = textures.sanaaFacadeTex)
                    drawOrientedBox(s.x, s.y + 5.6f, s.z, s.headingRad, 1.45f, 0.55f, 1.45f, 0.96f, 0.72f, 0.18f, emR = glow, emG = glow * 0.72f, emB = glow * 0.15f)
                }
                1 -> { // Modern Palm Plaza & Illuminated Obelisk
                    drawCone(s.x, s.y + 3.6f, s.z, 2.2f, 5.8f, 0.86f, 0.88f, 0.92f)
                    drawOrientedBox(s.x, s.y + 6.5f, s.z, s.headingRad, 0.75f, 0.75f, 0.75f, 0.20f, 0.82f, 1.0f, emR = 0.1f, emG = glow * 0.85f, emB = glow * 1.15f)
                }
                else -> { // Sana'a Heritage Qamariya Clock Tower Monument
                    drawOrientedBox(s.x, s.y + 3.4f, s.z, s.headingRad, 2.4f, 5.8f, 2.4f, 0.92f, 0.82f, 0.66f, texId = textures.sanaaFacadeTex, emR = nightGlow * 0.35f, emG = nightGlow * 0.24f, emB = nightGlow * 0.08f)
                    drawOrientedBox(s.x, s.y + 6.5f, s.z, s.headingRad, 2.7f, 0.45f, 2.7f, 0.98f, 0.96f, 0.92f, emR = glow * 0.5f, emG = glow * 0.4f, emB = glow * 0.18f)
                }
            }
        }
    }

    /** 3D Roadside Speed Radar Cameras (رادار ساهر) with Overhead Speed-Limit Sign & Glowing Status Lens! */
    private fun drawSpeedRadars(centerDistM: Float, atmo: AtmosphereSnapshot) {
        val nightGlow = atmo.nightFactor
        for (rad in RoadSplineNetwork.SPEED_RADARS) {
            if (abs(rad.distanceM - centerDistM) > 190f) continue
            val s = RoadSplineNetwork.sampleAt(rad.distanceM)
            val poleLat = s.widthM * 0.5f + 1.15f
            val rx = s.x + s.rightX * poleLat
            val rz = s.z + s.rightZ * poleLat

            // Metallic radar pole + dual-lens Saher camera box
            drawOrientedBox(rx, s.y + 2.3f, rz, s.headingRad, 0.22f, 4.6f, 0.22f, 0.72f, 0.75f, 0.80f, metallic = 0.7f, roughness = 0.25f)
            drawOrientedBox(rx, s.y + 4.45f, rz, s.headingRad, 0.65f, 0.92f, 0.58f, 0.90f, 0.92f, 0.95f, metallic = 0.4f, roughness = 0.3f)
            // Radar flash lens + pulsing crimson/amber active sensor LED
            val pulse = if (((weatherAnimTime * 3.5f).toInt() % 2) == 0) 1.6f else 0.35f
            drawOrientedBox(rx - sin(s.headingRad) * 0.31f, s.y + 4.62f, rz - cos(s.headingRad) * 0.31f, s.headingRad, 0.32f, 0.26f, 0.06f, 0.12f, 0.14f, 0.18f, emR = pulse, emG = pulse * 0.15f)
            drawOrientedBox(rx - sin(s.headingRad) * 0.31f, s.y + 4.24f, rz - cos(s.headingRad) * 0.31f, s.headingRad, 0.36f, 0.20f, 0.06f, 1.0f, 0.96f, 0.88f, emR = 0.35f + nightGlow * 0.5f, emG = 0.35f + nightGlow * 0.5f, emB = 0.35f + nightGlow * 0.5f)
        }
    }

    private fun drawParkedCars(centerDistM: Float, livingWorld: LivingWorldSimulation) {
        for (car in livingWorld.parkedCars) {
            if (abs(car.distanceM - centerDistM) > (if (frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW) 65f else 150f)) continue
            // Parked pickups use the image-to-3D Hilux scan (real proportions, 5.26 m long); other types stay procedural.
            if (car.type == TrafficVehicleType.PICKUP && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("hilux_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 4.06f, 4.92f, 5.26f)
                continue
            }
            // The minibus scan faces -Z (TRELLIS output), so it is rotated half a turn.
            if (car.type == TrafficVehicleType.MINIBUS && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("minibus_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad + PI.toFloat(), 3.72f, 4.96f, 4.70f)
                continue
            }
            // Yellow city taxi scan (1.69 x 1.38 x 4.40 m once scaled).
            if (car.type == TrafficVehicleType.TAXI_YEMEN && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("taxi_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 3.48f, 3.29f, 4.40f)
                continue
            }
            // Weathered beige family-sedan scan (1.68 x 1.37 x 4.30 m once scaled).
            if (car.type == TrafficVehicleType.SEDAN && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("sedan_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 3.41f, 4.02f, 4.30f)
                continue
            }
            // Weathered cab-over box-truck scan (2.20 x 2.90 x 6.35 m once scaled), cab faces +Z.
            if (car.type == TrafficVehicleType.TRUCK && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("truck_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 4.89f, 5.48f, 6.35f)
                continue
            }
            // White police Land-Cruiser-style SUV scan with light bar (1.90 x 1.95 x 4.95 m once scaled), hood faces +Z.
            if (car.type == TrafficVehicleType.POLICE && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("suv_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 4.12f, 4.30f, 4.95f)
                continue
            }
            // White HiAce-style ambulance scan with red stripe and crosses (1.88 x 2.28 x 4.84 m once scaled), front faces +Z.
            if (car.type == TrafficVehicleType.AMBULANCE && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("ambulance_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 3.84f, 4.11f, 4.84f)
                continue
            }
            drawTrafficVehicleBody(
                car.worldX, car.worldY, car.worldZ, car.headingRad,
                car.type, car.colorR, car.colorG, car.colorB,
                braking = false, headlightsOn = false, wheelSpin = 0f
            )
        }
    }


    private var seatedPassengers = 0
    private val awningColors = listOf(Triple(.70f,.16f,.14f), Triple(.14f,.40f,.56f), Triple(.86f,.66f,.20f), Triple(.18f,.50f,.30f), Triple(.80f,.42f,.14f), Triple(.52f,.24f,.50f))
    /** AI cloth (Nano Banana Pro): striped awning canvas red/green/blue, credited in About. */
    private fun awningClothTex(i: Int): Int = when ((i % 3 + 3) % 3) {
        0 -> textures.awningRedTex
        1 -> textures.awningGreenTex
        else -> textures.awningBlueTex
    }
    /** A scanned CC0 prop: one GPU mesh and diffuse texture per material (see art/props/import_props.py). */
    private class PropModel(val parts: List<Pair<GpuMesh, Int>>)
    private val propModels = HashMap<String, PropModel>()
    private fun propModel(name: String): PropModel = propModels.getOrPut(name) {
        val count = assets.open("props/$name.txt").bufferedReader().readLines().count { it.isNotBlank() && !it.startsWith("height") }
        PropModel((0 until count).map { k ->
            val bytes = assets.open("props/${name}_$k.mesh").use { it.readBytes() }
            val data = FloatArray(bytes.size / 4)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(data)
            GpuMesh(data) to textures.uploadPhotoAsset("props/${name}_$k.jpg")
        })
    }
    /** Draws a scanned prop with its base centre at (x, y, z); sx/sy/sz scale it (1 = real size in metres). */
    private fun drawProp(name: String, x: Float, y: Float, z: Float, heading: Float, sx: Float = 1f, sy: Float = sx, sz: Float = sx) {
        for ((mesh, tex) in propModel(name).parts)
            drawOrientedMesh(mesh, x, y, z, heading, 0f, 0f, sx, sy, sz, 1f, 1f, 1f, texId = tex, roughness = .82f)
    }

    private var boardingKey = ""
    private var boardingAgents: List<PedestrianAgent> = emptyList()

    /** Passengers waiting at the kerb of the current BOARD stop; they vanish when the stop completes. */
    private fun drawBoardingGroup(snap: RenderFrameSnapshot) {
        seatedPassengers = snap.passengersSeated
        val d = snap.finishDistanceM
        if (snap.passengersWaiting <= 0 || d == null || snap.objectiveKind != com.masalik.yemen.game.ObjectiveKind.BOARD) { boardingKey = ""; return }
        val key = "$d/${snap.objectiveLane}/${snap.passengersWaiting}"
        if (key != boardingKey) {
            boardingKey = key
            val s = RoadSplineNetwork.sampleAt(d)
            val lane = snap.objectiveLane
            val side = if (lane >= 0f) 1 else -1
            val kerb = if (abs(lane) <= s.widthM * .5f) s.widthM * .5f + 1.5f else abs(lane) + 2.7f
            val styles = PedestrianStyle.entries
            boardingAgents = (0 until snap.passengersWaiting).map { i ->
                val along = d + (i - (snap.passengersWaiting - 1) * .5f) * 1.1f
                val ps = RoadSplineNetwork.sampleAt(along)
                val lat = side * (kerb + i * .35f)
                PedestrianAgent(
                    id = 900 + i, anchorDistanceM = along, distanceM = along, lateralOffsetM = lat,
                    isCrosswalkPedestrian = false, intersectionId = null, sideSign = side, walkDir = 1, walkSpeedMs = 0f,
                    style = styles[(i + d.toInt()) % styles.size], accentR = .85f - i * .2f, accentG = .3f + i * .2f, accentB = .25f + i * .15f,
                    isMoving = false, activity = CitizenActivity.WAITING
                ).also {
                    it.worldX = ps.x + ps.rightX * lat; it.worldZ = ps.z + ps.rightZ * lat
                    val lifted = abs(lat) > ps.widthM * .5f && ps.isUrbanStreet
                    it.worldY = ps.y + if (lifted) .18f else 0f
                    it.headingRad = ps.headingRad - side * PI.toFloat() * .5f
                }
            }
        }
        val c = snap.telemetry
        for (p in boardingAgents) {
            if ((p.worldX - c.posX) * (p.worldX - c.posX) + (p.worldZ - c.posZ) * (p.worldZ - c.posZ) > 140f * 140f) continue
            drawPedestrianCharacter(p)
        }
    }

    /** Seated passengers inside the player's car (front passenger and rear bench). Visible from cabin views and the mirror. */
    private fun drawCabinPassengers(t: VehicleTelemetry, cabin: CabinLayout, driverSign: Int, bodyY: Float) {
        val n = seatedPassengers
        if (n <= 0) return
        val fwdX = sin(t.headingRad); val fwdZ = cos(t.headingRad)
        val rightX = cos(t.headingRad); val rightZ = -sin(t.headingRad)
        val dx = cabin.driverX * driverSign
        val seats = listOf(-dx to cabin.seatZ - 1.0f, dx to cabin.seatZ - 1.0f, -dx to cabin.seatZ, 0f to cabin.seatZ - 1.0f)
        val shirts = listOf(Triple(.82f, .80f, .72f), Triple(.28f, .38f, .52f), Triple(.60f, .30f, .26f), Triple(.30f, .45f, .36f))
        for (i in 0 until minOf(n, seats.size)) {
            val (x, z) = seats[i]
            fun at(px: Float, py: Float, pz: Float) = Triple(t.posX + rightX * px + fwdX * pz, bodyY + py, t.posZ + rightZ * px + fwdZ * pz)
            val hip = at(x, cabin.seatBaseY + .105f, z + .045f)
            drawOrientedMesh(roundedMesh, hip.first, hip.second, hip.third, t.headingRad, 0f, 0f, .34f, .20f, .28f, .17f, .21f, .27f, roughness = .85f)
            val sh = shirts[i % shirts.size]
            val torso = at(x, cabin.seatY - .40f, z + .07f)
            drawOrientedMesh(roundedMesh, torso.first, torso.second, torso.third, t.headingRad, 0f, 0f, .40f, .50f, .24f, sh.first, sh.second, sh.third, roughness = .93f)
            val head = at(x, cabin.seatY - .02f, z + .07f)
            drawOrientedMesh(driverHeadMesh, head.first, head.second, head.third, t.headingRad, 0f, 0f, 1f, 1f, 1f, 1f - i * .05f, .96f - i * .05f, .92f - i * .05f,
                texId = textures.driverSkinTex, metallic = 0f, roughness = .84f)
        }
    }

    // Sign pole, small shelter and bench at every minibus stop, so players can
    // spot boarding points while driving past.
    private fun drawMinibusStopFurniture(centerDistM: Float, livingWorld: LivingWorldSimulation) {
        if (frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW) return
        for (stop in livingWorld.minibusStops) {
            if (abs(stop.station - centerDistM) > 150f) continue
            val smp = RoadSplineNetwork.sampleAt(stop.station)
            val halfRoad = smp.widthM * 0.5f
            val side = stop.side.toFloat()
            val lift = if (smp.isUrbanStreet) 0.18f else 0f
            val baseY = smp.y + lift
            val h = smp.headingRad
            val fx = sin(h); val fz = cos(h)
            val rx = smp.rightX; val rz = smp.rightZ
            // Sign pole ~4 m ahead of the shelter, close to the curb.
            val poleX = smp.x + rx * side * (halfRoad + 0.7f) + fx * 4.2f
            val poleZ = smp.z + rz * side * (halfRoad + 0.7f) + fz * 4.2f
            drawHumanPart(poleX, baseY + 1.25f, poleZ, h, 0.07f, 2.5f, 0.07f, 0.32f, 0.34f, 0.36f)
            drawHumanPart(poleX, baseY + 2.35f, poleZ, h, 0.62f, 0.45f, 0.05f, 0.10f, 0.28f, 0.55f)
            drawHumanPart(poleX, baseY + 2.35f, poleZ, h, 0.46f, 0.30f, 0.06f, 0.92f, 0.93f, 0.95f)
            // Shelter: two posts, a flat roof and a back panel, teal painted steel.
            val cx = smp.x + rx * side * (halfRoad + 1.7f)
            val cz = smp.z + rz * side * (halfRoad + 1.7f)
            for (o in floatArrayOf(-1.15f, 1.15f)) {
                drawHumanPart(cx + fx * o + rx * side * 0.45f, baseY + 1.15f, cz + fz * o + rz * side * 0.45f,
                    h, 0.08f, 2.3f, 0.08f, 0.16f, 0.45f, 0.42f)
            }
            drawHumanPart(cx + rx * side * 0.25f, baseY + 2.32f, cz + rz * side * 0.25f,
                h, 2.7f, 0.09f, 1.5f, 0.75f, 0.77f, 0.78f)
            drawHumanPart(cx + rx * side * 0.95f, baseY + 1.15f, cz + rz * side * 0.95f,
                h, 2.6f, 1.9f, 0.07f, 0.16f, 0.45f, 0.42f)
            // Bench plank inside the shelter.
            drawHumanPart(cx + rx * side * 0.55f, baseY + 0.46f, cz + rz * side * 0.55f,
                h, 2.1f, 0.07f, 0.42f, 0.55f, 0.38f, 0.22f)
            for (o in floatArrayOf(-0.85f, 0.85f)) {
                drawHumanPart(cx + fx * o + rx * side * 0.55f, baseY + 0.22f, cz + fz * o + rz * side * 0.55f,
                    h, 0.09f, 0.44f, 0.36f, 0.35f, 0.36f, 0.38f)
            }
        }
    }

    private fun drawYemeniGoats(centerDistM: Float, livingWorld: LivingWorldSimulation) {
        if (frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW) return
        var drawn = 0
        for (goat in livingWorld.goats) {
            if (abs(goat.distanceM - centerDistM) > 130f || drawn >= 24) continue
            drawGoat(goat)
            drawn++
        }
    }

    private fun drawGoat(goat: GoatAgent) {
        val (r, g, b) = when (goat.colorIdx) {
            0 -> Triple(0.90f, 0.88f, 0.83f) // white
            1 -> Triple(0.50f, 0.39f, 0.28f) // brown
            2 -> Triple(0.17f, 0.15f, 0.14f) // black
            else -> Triple(0.76f, 0.64f, 0.50f) // tan
        }
        val legR = r * 0.72f; val legG = g * 0.72f; val legB = b * 0.72f
        val fx = sin(goat.headingRad); val fz = cos(goat.headingRad)
        val rx = cos(goat.headingRad); val rz = -sin(goat.headingRad)
        val bob = sin(goat.phase * 1.9f) * 0.025f
        // Body: long box, back at ~0.66 m.
        drawHumanPart(goat.worldX, goat.worldY + 0.46f, goat.worldZ, goat.headingRad,
            0.34f, 0.40f, 0.74f, r, g, b)
        // Neck and head, poking forward and nibbling up and down.
        drawOrientedMesh(humanMesh, goat.worldX + fx * 0.42f, goat.worldY + 0.60f + bob, goat.worldZ + fz * 0.42f,
            goat.headingRad, -0.35f + bob * 2.4f, 0f, 0.15f, 0.20f, 0.26f, r * 0.94f, g * 0.94f, b * 0.94f,
            metallic = 0f, roughness = 0.92f)
        // Four thin legs.
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
            drawHumanPart(goat.worldX + rx * sx * 0.11f + fx * sz * 0.24f, goat.worldY + 0.21f,
                goat.worldZ + rz * sx * 0.11f + fz * sz * 0.24f, goat.headingRad,
                0.07f, 0.42f, 0.07f, legR, legG, legB)
        }
        // Short upright horns on the lighter goats, plus a stub tail.
        if (goat.colorIdx == 0 || goat.colorIdx == 3) {
            for (sx in intArrayOf(-1, 1)) {
                drawHumanPart(goat.worldX + rx * sx * 0.05f + fx * 0.36f, goat.worldY + 0.78f + bob,
                    goat.worldZ + rz * sx * 0.05f + fz * 0.36f, goat.headingRad,
                    0.03f, 0.14f, 0.03f, 0.35f, 0.30f, 0.25f)
            }
        }
        drawHumanPart(goat.worldX - fx * 0.40f, goat.worldY + 0.52f, goat.worldZ - fz * 0.40f,
            goat.headingRad, 0.06f, 0.12f, 0.10f, r, g, b)
    }

    private fun drawYemeniPedestrians(centerDistM: Float, livingWorld: LivingWorldSimulation) {
        var drawn = 0
        val budget = when (frameQuality) {
            com.masalik.yemen.game.GraphicsQuality.LOW -> 8
            com.masalik.yemen.game.GraphicsQuality.MEDIUM -> 18
            else -> 36
        }
        for (ped in livingWorld.pedestrians.sortedBy { abs(it.distanceM - centerDistM) }) {
            if (!ped.visible || abs(ped.distanceM - centerDistM) > 115f || drawn >= budget) continue
            // Stall keepers are drawn with their stand (image-to-3D vendor scan); pedestrians keep the procedural figure.
            drawPedestrianCharacter(ped)
            drawn++
        }
    }

    private fun drawPedestrianCharacter(ped: PedestrianAgent) {
        // Stationary male residents near the camera use the image-to-3D standing figure scan.
        val nearCam = (ped.worldX-currentCamX)*(ped.worldX-currentCamX)+(ped.worldZ-currentCamZ)*(ped.worldZ-currentCamZ)<55f*55f
        if (frameQuality!=com.masalik.yemen.game.GraphicsQuality.LOW && nearCam && !ped.isMoving &&
            ped.style!=PedestrianStyle.ABAYA_CLASSIC && ped.id%3==0) {
            drawProp("resident_standing_trellis", ped.worldX, ped.worldY, ped.worldZ, ped.headingRad, 1.73f)
            return
        }
        val swing = if (ped.isMoving) sin(ped.walkPhaseRad) * 0.22f else 0f
        val (robeR, robeG, robeB) = when (ped.style) {
            PedestrianStyle.THOBE_WHITE -> Triple(0.94f, 0.92f, 0.86f)
            PedestrianStyle.MAAWIS_COLORFUL -> Triple(0.90f, 0.88f, 0.82f)
            PedestrianStyle.SHAWL_ELDER -> Triple(0.86f, 0.80f, 0.68f)
            PedestrianStyle.ABAYA_CLASSIC -> Triple(0.11f, 0.12f, 0.15f)
        }
        val fwdX = sin(ped.headingRad); val fwdZ = cos(ped.headingRad)
        val rightX = cos(ped.headingRad); val rightZ = -sin(ped.headingRad)
        val (legR, legG, legB) = if (ped.style == PedestrianStyle.MAAWIS_COLORFUL) {
            Triple(ped.accentR, ped.accentG, ped.accentB)
        } else Triple(robeR * 0.9f, robeG * 0.9f, robeB * 0.9f)

        for (side in intArrayOf(-1, 1)) {
            val step = swing * side
            val hipX = ped.worldX + rightX * side * 0.11f
            val hipZ = ped.worldZ + rightZ * side * 0.11f
            val kneeX = hipX + fwdX * step * 0.65f
            val kneeZ = hipZ + fwdZ * step * 0.65f
            val footX = hipX + fwdX * step
            val footZ = hipZ + fwdZ * step
            val lift = if (ped.isMoving) maxOf(0f, cos(ped.walkPhaseRad + if (side > 0) PI.toFloat() else 0f)) * 0.09f else 0f
            drawLimbSegment(hipX, ped.worldY + 0.79f, hipZ, kneeX, ped.worldY + 0.43f + lift, kneeZ,
                0.17f, legR, legG, legB)
            drawLimbSegment(kneeX, ped.worldY + 0.43f + lift, kneeZ, footX, ped.worldY + 0.09f + lift, footZ,
                0.14f, legR, legG, legB)
            drawHumanPart(footX + fwdX * 0.06f, ped.worldY + 0.06f + lift, footZ + fwdZ * 0.06f,
                ped.headingRad, 0.17f, 0.10f, 0.28f, 0.13f, 0.11f, 0.10f)
        }
        if (ped.style == PedestrianStyle.MAAWIS_COLORFUL || ped.style == PedestrianStyle.ABAYA_CLASSIC || ped.style == PedestrianStyle.THOBE_WHITE) {
            val hemY = if (ped.style == PedestrianStyle.MAAWIS_COLORFUL) 0.61f else 0.48f
            drawHumanPart(ped.worldX, ped.worldY + hemY, ped.worldZ, ped.headingRad,
                0.47f, if (hemY > 0.5f) 0.48f else 0.80f, 0.31f, legR, legG, legB)
            if (ped.style == PedestrianStyle.MAAWIS_COLORFUL) for (stripe in 0..3) {
                drawHumanPart(ped.worldX, ped.worldY + 0.44f + stripe * 0.09f, ped.worldZ, ped.headingRad,
                    0.48f, 0.025f, 0.32f, ped.accentR * 0.6f, ped.accentG * 0.6f, ped.accentB * 0.6f)
            }
        }
        val nearDetail=frameQuality!=com.masalik.yemen.game.GraphicsQuality.LOW &&
            (ped.worldX-currentCamX)*(ped.worldX-currentCamX)+(ped.worldZ-currentCamZ)*(ped.worldZ-currentCamZ)<55f*55f
        if(nearDetail && ped.style in listOf(PedestrianStyle.MAAWIS_COLORFUL,PedestrianStyle.SHAWL_ELDER)) {
            drawOrientedMesh(driverShirtMesh,ped.worldX,ped.worldY+1.06f,ped.worldZ,ped.headingRad,0f,0f,
                .45f,.62f,.27f,robeR,robeG,robeB,metallic=0f,roughness=.94f)
        } else drawHumanPart(ped.worldX, ped.worldY + 1.02f, ped.worldZ, ped.headingRad, 0.48f, 0.76f, 0.29f, robeR, robeG, robeB)
        if (ped.style != PedestrianStyle.ABAYA_CLASSIC) {
            drawHumanPart(ped.worldX, ped.worldY + 0.82f, ped.worldZ, ped.headingRad, 0.46f, 0.11f, 0.28f, ped.accentR, ped.accentG, ped.accentB)
        }
        for(side in intArrayOf(-1,1)) {
            val working=ped.activity==CitizenActivity.SELLING || ped.activity==CitizenActivity.SHOPPING
            val reaching=if(working) .22f+sin(ped.activityPhaseRad+side)*.08f else swing*side*.7f
            val carrying=ped.activity==CitizenActivity.CARRYING && side>0
            val x=ped.worldX+rightX*side*.245f; val z=ped.worldZ+rightZ*side*.245f
            val elbowX=x+fwdX*reaching*.45f; val elbowZ=z+fwdZ*reaching*.45f
            val handX=x+fwdX*reaching; val handZ=z+fwdZ*reaching
            val handY=ped.worldY+if(working) 1.15f+sin(ped.activityPhaseRad)*.05f else .78f
            drawLimbSegment(x,ped.worldY+1.29f,z,elbowX,ped.worldY+1.02f,elbowZ,.13f,robeR*.95f,robeG*.95f,robeB*.95f)
            drawLimbSegment(elbowX,ped.worldY+1.02f,elbowZ,handX,handY,handZ,.105f,robeR*.94f,robeG*.94f,robeB*.94f)
            drawHumanPart(handX,handY,handZ,ped.headingRad,.105f,.13f,.105f,.76f,.56f,.42f)
            if(carrying) drawOrientedBox(handX,handY-.18f,handZ,ped.headingRad,.22f,.30f,.24f,.66f,.48f,.28f,roughness=.95f)
        }
        val complexion=(ped.id%5)*.044f
        if(nearDetail) drawOrientedMesh(driverHeadMesh,ped.worldX,ped.worldY+1.43f,ped.worldZ,
            ped.headingRad+sin(ped.activityPhaseRad*.63f)*.13f,0f,0f,.24f,.29f,.24f,
            .94f-complexion,.90f-complexion,.86f-complexion,texId=textures.driverSkinTex,metallic=0f,roughness=.78f)
        else drawHumanPart(ped.worldX, ped.worldY + 1.43f, ped.worldZ, ped.headingRad, 0.25f, 0.26f, 0.25f, 0.76f-complexion, 0.56f-complexion, 0.42f-complexion)
        val (hatR, hatG, hatB) = when (ped.style) {
            PedestrianStyle.ABAYA_CLASSIC -> Triple(0.10f, 0.11f, 0.14f)
            PedestrianStyle.SHAWL_ELDER -> Triple(0.92f, 0.26f, 0.24f)
            else -> Triple(0.95f, 0.93f, 0.88f)
        }
        drawHumanPart(ped.worldX, ped.worldY + 1.57f, ped.worldZ, ped.headingRad, 0.30f, 0.12f, 0.30f, hatR, hatG, hatB)
    }

    private fun drawHumanPart(
        x: Float, y: Float, z: Float, heading: Float,
        sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float
    ) {
        drawOrientedMesh(humanMesh, x, y, z, heading, 0f, 0f, sx, sy, sz, r, g, b,
            metallic = 0f, roughness = 0.92f)
    }

    private fun drawAiTrafficAndRival(
        centerDistM: Float,
        snap: RenderFrameSnapshot,
        atmo: AtmosphereSnapshot
    ) {
        for (car in snap.livingWorld.trafficVehicles) {
            if (abs(car.distanceM - centerDistM) > (if (frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW) 95f else 210f)) continue
            // Moving pickups and minibuses use the image-to-3D scans too, like the parked ones.
            if (car.type == TrafficVehicleType.PICKUP && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("hilux_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 4.06f, 4.92f, 5.26f)
                continue
            }
            if (car.type == TrafficVehicleType.MINIBUS && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("minibus_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad + PI.toFloat(), 3.72f, 4.96f, 4.70f)
                continue
            }
            if (car.type == TrafficVehicleType.TAXI_YEMEN && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("taxi_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 3.48f, 3.29f, 4.40f)
                continue
            }
            if (car.type == TrafficVehicleType.SEDAN && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("sedan_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 3.41f, 4.02f, 4.30f)
                continue
            }
            if (car.type == TrafficVehicleType.TRUCK && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("truck_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 4.89f, 5.48f, 6.35f)
                continue
            }
            if (car.type == TrafficVehicleType.POLICE && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("suv_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 4.12f, 4.30f, 4.95f)
                continue
            }
            if (car.type == TrafficVehicleType.AMBULANCE && frameQuality != com.masalik.yemen.game.GraphicsQuality.LOW) {
                drawProp("ambulance_trellis", car.worldX, car.worldY, car.worldZ, car.headingRad, 3.84f, 4.11f, 4.84f)
                continue
            }
            drawTrafficVehicleBody(
                x = car.worldX,
                y = car.worldY,
                z = car.worldZ,
                heading = car.headingRad,
                type = car.type,
                r = car.colorR,
                g = car.colorG,
                b = car.colorB,
                braking = car.braking,
                headlightsOn = car.headlightsOn,
                wheelSpin = car.wheelSpinRad,
                turnSignalDir = if (snap.blinkerOn) car.turnSignalDir else 0,
                steerAngleRad = car.steerAngleRad,
                pitchDeg = car.bodyPitchDeg,
                rollDeg = car.bodyRollDeg
            )
        }

        val rivalDist = snap.telemetry.aiRivalDistanceM
        if (rivalDist != null && abs(rivalDist - centerDistM) < 230f) {
            val rs = RoadSplineNetwork.sampleAt(rivalDist)
            val rx = rs.x - rs.rightX * 2.2f
            val rz = rs.z - rs.rightZ * 2.2f
            drawTrafficVehicleBody(
                x = rx, y = rs.y, z = rz, heading = rs.headingRad,
                type = TrafficVehicleType.SPORTS_COUPE,
                r = 0.96f, g = 0.68f, b = 0.08f,
                braking = false, headlightsOn = atmo.nightFactor > 0.25f,
                wheelSpin = weatherAnimTime * 22f,
                turnSignalDir = 0,
                steerAngleRad = (rs.curvatureRadPerM * 25f).coerceIn(-0.4f, 0.4f)
            )
        }
    }

    private fun drawTrafficVehicleBody(
        x: Float, y: Float, z: Float, heading: Float,
        type: TrafficVehicleType,
        r: Float, g: Float, b: Float,
        braking: Boolean,
        headlightsOn: Boolean,
        wheelSpin: Float,
        turnSignalDir: Int = 0,
        steerAngleRad: Float = 0f,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f
    ) {
        val (len, wid, bodyH, cabH) = when (type) {
            TrafficVehicleType.SEDAN -> Quad4(4.55f, 1.84f, 0.64f, 0.54f)
            TrafficVehicleType.SPORTS_COUPE -> Quad4(4.48f, 1.96f, 0.54f, 0.44f)
            TrafficVehicleType.SUV_LUXURY -> Quad4(4.98f, 2.02f, 0.88f, 0.72f)
            TrafficVehicleType.TAXI_YEMEN -> Quad4(4.50f, 1.82f, 0.64f, 0.55f)
            TrafficVehicleType.HATCHBACK -> Quad4(3.92f, 1.78f, 0.66f, 0.56f)
            TrafficVehicleType.PICKUP -> Quad4(5.08f, 1.92f, 0.78f, 0.68f)
            TrafficVehicleType.MINIBUS -> Quad4(5.40f, 2.00f, 1.12f, 0.84f)
            TrafficVehicleType.TRUCK -> Quad4(6.35f, 2.24f, 1.45f, 1.12f)
            TrafficVehicleType.POLICE -> Quad4(4.68f, 1.88f, 0.66f, 0.56f)
            TrafficVehicleType.AMBULANCE -> Quad4(5.55f, 2.04f, 1.16f, 0.86f)
        }
        val wheelRad = when (type) {
            TrafficVehicleType.SUV_LUXURY, TrafficVehicleType.PICKUP, TrafficVehicleType.TRUCK -> 0.43f
            TrafficVehicleType.SPORTS_COUPE -> 0.36f
            else -> 0.38f
        }
        val fwdX = sin(heading); val fwdZ = cos(heading)
        val rightX = cos(heading); val rightZ = -sin(heading)

        // Soft Ambient Occlusion Contact Shadow grounding the car onto the street
        drawContactShadow(x, y + 0.055f, z, heading, wid * 1.20f, len * 1.10f)

        val paintMet = when (type) {
            TrafficVehicleType.SPORTS_COUPE, TrafficVehicleType.SUV_LUXURY -> 0.76f
            TrafficVehicleType.TRUCK -> 0.32f
            else -> 0.64f
        }
        val paintRough = when (type) {
            TrafficVehicleType.SPORTS_COUPE, TrafficVehicleType.SUV_LUXURY -> 0.14f
            TrafficVehicleType.TRUCK -> 0.42f
            else -> 0.18f
        }

        val modelId=when(type) {
            TrafficVehicleType.SEDAN -> VehicleId.SAFEER
            TrafficVehicleType.SPORTS_COUPE -> VehicleId.BARQ
            TrafficVehicleType.SUV_LUXURY -> VehicleId.TARHAL_300
            TrafficVehicleType.TAXI_YEMEN -> VehicleId.SAHIL
            TrafficVehicleType.HATCHBACK -> VehicleId.NASIM_HATCH
            TrafficVehicleType.PICKUP -> VehicleId.LC79_2024
            TrafficVehicleType.MINIBUS -> VehicleId.QAFILA
            TrafficVehicleType.TRUCK -> VehicleId.QAFILA_TRUCK
            TrafficVehicleType.POLICE -> VehicleId.MADINA_COMPACT
            TrafficVehicleType.AMBULANCE -> VehicleId.HIACE_2025
        }

        // Sculpted metallic lower chassis with real dynamic suspension pitch & cornering body roll!
        val lowerY = y + wheelRad * 0.92f + bodyH * 0.5f
        drawOrientedMesh(
            fleetShell(modelId,true),
            x, lowerY, z, heading, pitchDeg, rollDeg,
            wid, bodyH, len, r, g, b, metallic = paintMet, roughness = paintRough
        )
        // Lower dark bumper / side-skirt trim + front grille
        drawOrientedMesh(
            cubeMesh,
            x, y + wheelRad * 0.92f + 0.10f, z, heading, pitchDeg, rollDeg,
            wid * 1.015f, 0.18f, len * 0.97f, 0.11f, 0.12f, 0.15f, metallic = 0.42f, roughness = 0.44f
        )
        drawOrientedMesh(
            cubeMesh,
            x + fwdX * (len * 0.498f), lowerY, z + fwdZ * (len * 0.498f), heading, pitchDeg, rollDeg,
            wid * 0.54f, bodyH * 0.44f, 0.08f, 0.08f, 0.09f, 0.12f, metallic = 0.72f, roughness = 0.22f
        )

        val cabZOff = when (type) {
            TrafficVehicleType.PICKUP -> 0.56f
            TrafficVehicleType.TRUCK -> 1.70f
            TrafficVehicleType.HATCHBACK -> -0.26f
            TrafficVehicleType.SPORTS_COUPE -> -0.22f
            TrafficVehicleType.SUV_LUXURY -> -0.28f
            else -> -0.14f
        }
        val cabLen = when (type) {
            TrafficVehicleType.PICKUP -> 1.88f
            TrafficVehicleType.MINIBUS, TrafficVehicleType.AMBULANCE -> len * 0.88f
            TrafficVehicleType.SUV_LUXURY -> len * 0.68f
            TrafficVehicleType.HATCHBACK -> len * 0.66f
            TrafficVehicleType.SPORTS_COUPE -> len * 0.48f
            TrafficVehicleType.TRUCK -> 1.82f
            else -> len * 0.56f
        }
        // Material-separated, rounded greenhouse using class-specific authored profiles.
        val profile=when(type) {
            TrafficVehicleType.SPORTS_COUPE -> Coachwork.Profile.COUPE
            TrafficVehicleType.SUV_LUXURY -> Coachwork.Profile.WAGON
            TrafficVehicleType.PICKUP -> Coachwork.Profile.LC79
            TrafficVehicleType.HATCHBACK -> Coachwork.Profile.HATCH
            TrafficVehicleType.AMBULANCE,TrafficVehicleType.MINIBUS -> Coachwork.Profile.VAN
            TrafficVehicleType.TRUCK -> Coachwork.Profile.COMMERCIAL
            else -> Coachwork.Profile.SALOON
        }
        val glasshouse=trafficCanopies.getOrPut(profile) { Coachwork.build(profile,24).mapValues { GpuMesh(it.value) } }
        val roofY = y + wheelRad * 0.92f + bodyH + cabH * 1.02f
        val darkRoof = type == TrafficVehicleType.SPORTS_COUPE || type == TrafficVehicleType.HATCHBACK
        val whiteRoof = type == TrafficVehicleType.MINIBUS || type == TrafficVehicleType.AMBULANCE
        for((material,mesh) in glasshouse) {
            val (cr,cg,cb)=when(material) {
                Coachwork.Material.PAINT -> if(whiteRoof) Triple(.96f,.96f,.98f) else if(darkRoof) Triple(.09f,.10f,.13f) else Triple(r,g,b)
                Coachwork.Material.GLAZING -> Triple(.32f,.43f,.53f)
                Coachwork.Material.RUBBER -> Triple(.075f,.08f,.09f)
                Coachwork.Material.BRIGHTWORK -> Triple(.67f,.70f,.72f)
            }
            val glass=material==Coachwork.Material.GLAZING
            drawOrientedMesh(mesh,x+fwdX*cabZOff,y+wheelRad*.92f+bodyH+cabH*.44f,z+fwdZ*cabZOff,
                heading,pitchDeg,rollDeg,wid*.95f,cabH,cabLen,cr,cg,cb,
                texId=if(glass)textures.autoGlassTex else textures.whiteTex,
                metallic=if(glass).55f else paintMet,roughness=if(glass).16f else paintRough)
        }

        // Body-colored pillars divide the glasshouse; handles and mirror housings provide scale.
        for (side in intArrayOf(-1, 1)) {
            val sx = x + rightX * (side * wid * 0.46f)
            val sz = z + rightZ * (side * wid * 0.46f)
            drawOrientedMesh(roundedMesh, sx - fwdX * 0.26f, lowerY + bodyH * 0.33f, sz - fwdZ * 0.26f,
                heading, pitchDeg, rollDeg, 0.065f, 0.055f, 0.25f, 0.64f, 0.66f, 0.68f, metallic = 0.8f)
            drawOrientedMesh(roundedMesh, x + rightX * (side * wid * 0.57f) + fwdX * (cabZOff + cabLen * 0.36f),
                roofY - cabH * 0.58f, z + rightZ * (side * wid * 0.57f) + fwdZ * (cabZOff + cabLen * 0.36f),
                heading, pitchDeg, rollDeg, 0.25f, 0.17f, 0.31f, r, g, b, metallic = 0.45f, roughness = 0.27f)
        }

        // Distinct Vehicle-Class Signature Details!
        when (type) {
            TrafficVehicleType.SPORTS_COUPE -> {
                // Carbon-Fiber GT Rear Wing & Twin Chrome Exhaust Tips
                drawOrientedMesh(
                    cubeMesh,
                    x - fwdX * (len * 0.44f), y + wheelRad * 0.92f + bodyH + 0.26f, z - fwdZ * (len * 0.44f),
                    heading, pitchDeg, rollDeg, wid * 0.94f, 0.07f, 0.26f,
                    0.10f, 0.11f, 0.14f, metallic = 0.72f, roughness = 0.18f
                )
                for (sx in intArrayOf(-1, 1)) {
                    drawOrientedMesh(
                        cubeMesh,
                        x - fwdX * (len * 0.44f) + rightX * (sx * wid * 0.30f), y + wheelRad * 0.92f + bodyH + 0.12f, z - fwdZ * (len * 0.44f) + rightZ * (sx * wid * 0.30f),
                        heading, pitchDeg, rollDeg, 0.07f, 0.24f, 0.16f, 0.12f, 0.13f, 0.16f
                    )
                }
            }
            TrafficVehicleType.SUV_LUXURY -> {
                // Chrome Roof Rails + Rear Door Mounted Spare Wheel
                for (sx in intArrayOf(-1, 1)) {
                    drawOrientedMesh(
                        cubeMesh,
                        x + fwdX * (cabZOff - 0.08f) + rightX * (sx * wid * 0.33f), roofY + 0.09f, z + fwdZ * (cabZOff - 0.08f) + rightZ * (sx * wid * 0.33f),
                        heading, pitchDeg, rollDeg, 0.07f, 0.07f, cabLen * 0.62f,
                        0.84f, 0.87f, 0.92f, metallic = 0.90f, roughness = 0.14f
                    )
                }
                drawOrientedMesh(
                    cubeMesh,
                    x - fwdX * (len * 0.52f), lowerY + 0.22f, z - fwdZ * (len * 0.52f),
                    heading, pitchDeg, rollDeg, 0.68f, 0.68f, 0.26f,
                    0.14f, 0.16f, 0.20f, metallic = 0.35f, roughness = 0.55f
                )
            }
            TrafficVehicleType.TAXI_YEMEN -> {
                // Authentic Yemeni Taxi Dark Side Checkered Trim + Illuminated Glowing Amber Roof Taxi Sign
                drawOrientedMesh(
                    cubeMesh,
                    x, lowerY + 0.04f, z, heading, pitchDeg, rollDeg,
                    wid * 1.016f, 0.12f, len * 0.86f, 0.12f, 0.13f, 0.16f
                )
                drawOrientedMesh(
                    cubeMesh,
                    x + fwdX * (cabZOff + 0.08f), roofY + 0.13f, z + fwdZ * (cabZOff + 0.08f),
                    heading, pitchDeg, rollDeg, 0.58f, 0.18f, 0.24f,
                    1.0f, 0.88f, 0.22f, emR = 1.45f, emG = 1.10f, emB = 0.18f
                )
            }
            TrafficVehicleType.PICKUP -> {
                // Steel Bed Roll-Bar & Timber Mountain Cargo Crate
                drawOrientedMesh(
                    cubeMesh,
                    x - fwdX * (len * 0.10f), y + wheelRad * 0.92f + bodyH + 0.42f, z - fwdZ * (len * 0.10f),
                    heading, pitchDeg, rollDeg, wid * 0.88f, 0.10f, 0.12f, 0.14f, 0.15f, 0.18f, metallic = 0.7f
                )
                drawOrientedMesh(
                    cubeMesh,
                    x - fwdX * (len * 0.26f), y + wheelRad * 0.92f + bodyH + 0.22f, z - fwdZ * (len * 0.26f),
                    heading, pitchDeg, rollDeg, wid * 0.78f, 0.44f, len * 0.32f, 0.62f, 0.44f, 0.26f, roughness = 0.75f
                )
            }
            TrafficVehicleType.MINIBUS -> {
                // Classic Yemeni Passenger Dabab Teal/Emerald Side Stripe
                drawOrientedMesh(
                    cubeMesh,
                    x, lowerY + 0.10f, z, heading, pitchDeg, rollDeg,
                    wid * 1.018f, 0.22f, len * 0.90f, 0.08f, 0.58f, 0.48f, metallic = 0.45f, roughness = 0.28f
                )
            }
            TrafficVehicleType.TRUCK -> {
                drawOrientedMesh(
                    cubeMesh,
                    x - fwdX * 1.1f, y + wheelRad * 0.92f + bodyH + 0.85f, z - fwdZ * 1.1f,
                    heading, pitchDeg, rollDeg, wid * 0.96f, 1.85f, 3.65f, 0.92f, 0.90f, 0.86f
                )
                // Glowing amber truck cab roof marker lights
                for (sx in intArrayOf(-1, 0, 1)) {
                    drawOrientedBox(
                        x + fwdX * (cabZOff + 0.85f) + rightX * (sx * 0.55f), roofY + 0.10f, z + fwdZ * (cabZOff + 0.85f) + rightZ * (sx * 0.55f),
                        heading, 0.14f, 0.10f, 0.10f, 1f, 0.72f, 0.10f, emR = 1.4f, emG = 0.85f, emB = 0.08f
                    )
                }
            }
            TrafficVehicleType.POLICE, TrafficVehicleType.AMBULANCE -> {
                val isPolice = type == TrafficVehicleType.POLICE
                val stripeR = if (isPolice) 0.06f else 0.92f
                val stripeG = if (isPolice) 0.18f else 0.10f
                val stripeB = if (isPolice) 0.52f else 0.12f
                drawOrientedMesh(
                    cubeMesh,
                    x, lowerY + 0.06f, z,
                    heading, pitchDeg, rollDeg, wid * 1.018f, 0.18f, len * 0.86f,
                    stripeR, stripeG, stripeB, metallic = 0.35f, roughness = 0.30f
                )
                val strobeLeftRed = ((weatherAnimTime * 7.2f).toInt() % 2) == 0
                val barY = roofY + 0.14f
                val barZ = cabZOff + (if (isPolice) 0.02f else cabLen * 0.26f)
                drawOrientedBox(
                    x + fwdX * barZ, barY - 0.03f, z + fwdZ * barZ,
                    heading, wid * 0.66f, 0.06f, 0.24f,
                    0.14f, 0.16f, 0.20f, metallic = 0.7f, roughness = 0.25f
                )
                val redEm = if (strobeLeftRed) 2.6f else 0.22f
                drawOrientedBox(
                    x + fwdX * barZ - rightX * (wid * 0.22f), barY + 0.05f, z + fwdZ * barZ - rightZ * (wid * 0.22f),
                    heading, wid * 0.26f, 0.12f, 0.20f,
                    1.0f, 0.08f, 0.10f, emR = redEm, emG = 0.04f, emB = 0.06f
                )
                val blueEm = if (!strobeLeftRed) 2.6f else 0.22f
                drawOrientedBox(
                    x + fwdX * barZ + rightX * (wid * 0.22f), barY + 0.05f, z + fwdZ * barZ + rightZ * (wid * 0.22f),
                    heading, wid * 0.26f, 0.12f, 0.20f,
                    0.08f, 0.42f, 1.0f, emR = 0.06f, emG = blueEm * 0.35f, emB = blueEm
                )
            }
            else -> Unit
        }

        if (type == TrafficVehicleType.PICKUP) {
            val bedX = x - fwdX * len * 0.27f; val bedZ = z - fwdZ * len * 0.27f
            drawOrientedBox(bedX, lowerY + bodyH * 0.51f, bedZ, heading,
                wid * 0.82f, 0.06f, len * 0.35f, 0.16f, 0.17f, 0.16f)
            for (side in intArrayOf(-1, 1)) {
                drawOrientedMesh(roundedMesh, bedX + rightX * side * wid * 0.43f,
                    lowerY + bodyH * 0.70f, bedZ + rightZ * side * wid * 0.43f,
                    heading, pitchDeg, rollDeg, 0.13f, 0.28f, len * 0.38f, r, g, b)
            }
        }
        if (type == TrafficVehicleType.MINIBUS) {
            for (side in intArrayOf(-1, 1)) for (panel in -2..2) {
                drawOrientedBox(x + rightX * side * wid * 0.46f + fwdX * panel * cabLen * 0.15f,
                    roofY - cabH * 0.5f, z + rightZ * side * wid * 0.46f + fwdZ * panel * cabLen * 0.15f,
                    heading, 0.06f, cabH, 0.07f, r, g, b)
            }
        }

        // 4 High-Res Alloy Wheels — Front wheels visibly steer into curves & lane changes!
        val wb = len * 0.32f
        val tr = wid * 0.48f
        for (sx in intArrayOf(-1, 1)) {
            drawWheel(
                x + rightX * (sx * tr) + fwdX * wb,
                y + wheelRad,
                z + rightZ * (sx * tr) + fwdZ * wb,
                heading, steerAngleRad, wheelSpin, wheelRad, 0.27f
            )
            drawWheel(
                x + rightX * (sx * tr) - fwdX * wb,
                y + wheelRad,
                z + rightZ * (sx * tr) - fwdZ * wb,
                heading, 0f, wheelSpin, wheelRad, 0.28f
            )
        }

        // Crisp LED Headlights, Tail/Brake Lights & AI Blinking Amber Turn Signals
        val hlEm = if (headlightsOn) 1.75f else 0.18f
        val blEm = if (braking) 2.0f else 0.32f
        val lightY = y + wheelRad * 0.92f + bodyH * 0.44f
        for (sx in intArrayOf(-1, 1)) {
            drawOrientedBox(
                x + fwdX * (len * 0.50f) + rightX * (sx * wid * 0.35f), lightY, z + fwdZ * (len * 0.50f) + rightZ * (sx * wid * 0.35f),
                heading, 0.38f, 0.15f, 0.08f, 1f, 0.97f, 0.90f, emR = hlEm, emG = hlEm * 0.95f, emB = hlEm * 0.82f
            )
            drawOrientedBox(
                x - fwdX * (len * 0.50f) + rightX * (sx * wid * 0.35f), lightY + 0.02f, z - fwdZ * (len * 0.50f) + rightZ * (sx * wid * 0.35f),
                heading, 0.42f, 0.15f, 0.08f, 0.98f, 0.10f, 0.08f, emR = blEm, emG = 0.02f, emB = 0.02f
            )
            if (turnSignalDir != 0 && sx == turnSignalDir) {
                drawOrientedBox(
                    x + fwdX * (len * 0.495f) + rightX * (sx * wid * 0.46f), lightY, z + fwdZ * (len * 0.495f) + rightZ * (sx * wid * 0.46f),
                    heading, 0.16f, 0.15f, 0.12f, 1f, 0.66f, 0.04f, emR = 2.0f, emG = 1.25f, emB = 0.05f
                )
                drawOrientedBox(
                    x - fwdX * (len * 0.495f) + rightX * (sx * wid * 0.46f), lightY + 0.02f, z - fwdZ * (len * 0.495f) + rightZ * (sx * wid * 0.46f),
                    heading, 0.16f, 0.15f, 0.12f, 1f, 0.66f, 0.04f, emR = 2.0f, emG = 1.25f, emB = 0.05f
                )
            }
        }
        // Full-width sports LED tail light bar on Sports Coupe & Luxury SUV
        if (type == TrafficVehicleType.SPORTS_COUPE || type == TrafficVehicleType.SUV_LUXURY) {
            drawOrientedBox(
                x - fwdX * (len * 0.502f), lightY + 0.02f, z - fwdZ * (len * 0.502f),
                heading, wid * 0.82f, 0.06f, 0.06f, 0.98f, 0.08f, 0.08f, emR = blEm * 0.85f, emG = 0.02f, emB = 0.02f
            )
        }
    }

    /** Procedural Player Vehicle with Metallic Clearcoat, Sloped Windshield, Side Mirrors, DRLs, Exhausts & Full 3D Suspension Pitch/Roll. */
    private fun drawDetailedPlayerVehicle(
        t: VehicleTelemetry,
        vehicleId: VehicleId,
        custom: VehicleCustomization,
        blinkerOn: Boolean,
        atmo: AtmosphereSnapshot
    ) {
        val spec = VehicleFleetCatalog.specOf(vehicleId)
        val parsed = runCatching { Color.parseColor(custom.paintColorHex) }.getOrDefault(Color.rgb(200, 114, 54))
        val mud = t.damage.dirtMudLevel * 0.45f
        val pr = (Color.red(parsed) / 255f) * (1f - mud) + 0.36f * mud
        val pg = (Color.green(parsed) / 255f) * (1f - mud) + 0.28f * mud
        val pb = (Color.blue(parsed) / 255f) * (1f - mud) + 0.18f * mud

        val (paintMet, paintRough) = when (custom.paintFinish) {
            PaintFinishType.METALLIC -> 0.72f to 0.16f
            PaintFinishType.PEARL -> 0.52f to 0.10f
            PaintFinishType.MATTE -> 0.12f to 0.70f
        }

        val len = spec.bodyLengthM
        val wid = spec.bodyWidthM
        val hgt = spec.bodyHeightM
        // Include subtle drift slip yaw so cornering looks authentically dynamic!
        val visualHeading = t.headingRad + (t.driftSlipAngleDeg * PI.toFloat() / 180f) * 0.35f
        val pitchDeg = t.pitchDeg
        val rollDeg = t.rollDeg
        val fwdX = sin(visualHeading); val fwdZ = cos(visualHeading)
        val rightX = cos(visualHeading); val rightZ = -sin(visualHeading)
        val baseY = t.posY + spec.wheelRadiusM * 0.90f + t.suspensionBounceM

        // 1. Soft Ground Contact Shadow
        drawContactShadow(t.posX, t.posY + 0.06f, t.posZ, visualHeading, wid * 1.24f, len * 1.12f)

        // 2. Sculpted Aerodynamic Lower Body + Dark Metallic Lower Valance/Skirt
        val lowerH = hgt * 0.43f
        val newBody = LivingFleet.bodyOf(vehicleId)
        val prado = vehicleId == VehicleId.PRADO_2024 || vehicleId == VehicleId.LC76_2025
        val lc79 = vehicleId == VehicleId.LC79_2024 || vehicleId == VehicleId.SHAAS_2025
        val isPickup = vehicleId in listOf(VehicleId.SAQR, VehicleId.BADIYA, VehicleId.MUNQIDH, VehicleId.NIMR, VehicleId.LC79_2024,
            VehicleId.SHAAS_2025, VehicleId.HILUX_2025) || newBody==LivingFleet.Body.PICKUP || newBody==LivingFleet.Body.DOUBLE_CAB
        val isTruck = vehicleId == VehicleId.JABAL || newBody==LivingFleet.Body.TRUCK
        val isBus = vehicleId in listOf(VehicleId.HAFILAT, VehicleId.QAFILA, VehicleId.HIACE_2025) || newBody in listOf(LivingFleet.Body.BUS,LivingFleet.Body.VAN)
        val lowDetail = frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW
        val bodyMesh = fleetShell(vehicleId,lowDetail)

        drawOrientedMesh(
            bodyMesh,
            t.posX, baseY + lowerH * 0.52f, t.posZ,
            visualHeading, pitchDeg, rollDeg,
            wid, lowerH, len, pr, pg, pb,
            metallic = paintMet, roughness = paintRough
        )
        // Lower dark carbon/steel rock-slider & rear diffuser skirt
        drawOrientedMesh(
            roundedMesh,
            t.posX, baseY + 0.12f, t.posZ,
            visualHeading, pitchDeg, rollDeg,
            wid * .88f, 0.15f, len * 0.91f, 0.10f, 0.11f, 0.13f,
            metallic = 0.38f, roughness = 0.45f
        )

        // 3. Sculpted Front Chrome/Dark Grille & Hood Crease
        drawOrientedMesh(
            roundedMesh,
            t.posX + fwdX * (len * 0.495f), baseY + lowerH * 0.46f, t.posZ + fwdZ * (len * 0.495f),
            visualHeading, pitchDeg, rollDeg,
            wid * 0.64f, lowerH * 0.50f, 0.12f, 0.08f, 0.09f, 0.11f,
            metallic = 0.65f, roughness = 0.24f
        )
        // Chrome Grille Horizontal Slats + Emblem Badge
        drawOrientedMesh(
            roundedMesh,
            t.posX + fwdX * (len * 0.505f), baseY + lowerH * 0.50f, t.posZ + fwdZ * (len * 0.505f),
            visualHeading, pitchDeg, rollDeg,
            wid * 0.58f, 0.06f, 0.06f, 0.85f, 0.88f, 0.92f,
            metallic = 0.92f, roughness = 0.10f
        )
        drawOrientedMesh(
            roundedMesh,
            t.posX + fwdX * (len * 0.512f), baseY + lowerH * 0.50f, t.posZ + fwdZ * (len * 0.512f),
            visualHeading, pitchDeg, rollDeg,
            0.22f, 0.16f, 0.06f, if(prado || lc79) .65f else .96f, if(prado || lc79) .67f else .72f, if(prado || lc79) .68f else .16f,
            metallic = 0.90f, roughness = 0.12f
        )
        if (prado || lc79) {
            fun fascia(x:Float,y:Float,d:Float,w:Float,h:Float,depth:Float,r:Float,g:Float,b:Float) {
                drawOrientedMesh(roundedMesh,t.posX+rightX*x+fwdX*d,baseY+y,
                    t.posZ+rightZ*x+fwdZ*d,visualHeading,pitchDeg,rollDeg,w,h,depth,r,g,b,
                    metallic=.22f,roughness=.64f)
            }
            fascia(0f,lowerH*.45f,len*.519f,wid*.53f,lowerH*.36f,.07f,.06f,.07f,.08f)
            for (slat in -2..2)
                fascia(0f,lowerH*(.45f+slat*.067f),len*.528f,wid*.47f,.025f,.035f,.25f,.27f,.28f)
            fascia(0f,lowerH*.15f,len*.503f,wid*.97f,.19f,.26f,.13f,.14f,.15f)
            if(prado) fascia(0f,lowerH*.09f,len*.537f,wid*.54f,.08f,.10f,.55f,.56f,.57f)
            if(vehicleId == VehicleId.SHAAS_2025) {
                // 2025 face: full-width grille bar, slim lamp strips and a bright skid plate.
                fascia(0f,lowerH*.62f,len*.531f,wid*.84f,.045f,.03f,.62f,.64f,.66f)
                fascia(-wid*.36f,lowerH*.66f,len*.532f,wid*.17f,.05f,.03f,.95f,.96f,.88f)
                fascia(wid*.36f,lowerH*.66f,len*.532f,wid*.17f,.05f,.03f,.95f,.96f,.88f)
                fascia(0f,lowerH*.07f,len*.536f,wid*.50f,.07f,.09f,.50f,.52f,.54f)
            }
            for(side in intArrayOf(-1,1)) {
                // Contrasting sill covers and wheel-arch flares on both utility vehicles.
                fascia(side*wid*.49f,lowerH*.17f,0f,.16f,.13f,len*.43f,.12f,.13f,.14f)
                fascia(side*wid*.48f,lowerH*.80f,spec.wheelbaseM*.5f,.15f,.17f,.88f,.12f,.13f,.14f)
                fascia(side*wid*.48f,lowerH*.80f,-spec.wheelbaseM*.5f,.15f,.17f,.88f,.12f,.13f,.14f)
            }
        }

        // 4. Sculpted Sloped Panoramic Cabin Greenhouse + Roof Cap + Side Wing Mirrors
        val cabH = hgt * 0.43f
        val cabLen = when {
            isBus -> len * 0.90f
            lc79 -> len * 0.34f
            newBody==LivingFleet.Body.PICKUP -> len*.34f
            newBody==LivingFleet.Body.DOUBLE_CAB -> len*.48f
            isPickup -> len * 0.42f
            prado -> len * 0.64f
            newBody==LivingFleet.Body.WAGON -> len*.68f
            newBody in listOf(LivingFleet.Body.HATCH,LivingFleet.Body.CROSSOVER,LivingFleet.Body.MPV) -> len*.72f
            isTruck -> len * 0.34f
            else -> len * 0.58f
        }
        val cabOffset = when {
            lc79 -> len * 0.18f
            isPickup -> len * 0.12f
            isTruck -> len * 0.26f
            else -> -len * 0.07f
        }
        val profile = when {
            prado -> Coachwork.Profile.PRADO
            lc79 -> Coachwork.Profile.LC79
            newBody==LivingFleet.Body.HATCH -> Coachwork.Profile.HATCH
            newBody==LivingFleet.Body.LUXURY -> Coachwork.Profile.LUXURY
            newBody in listOf(LivingFleet.Body.CROSSOVER,LivingFleet.Body.MPV) -> Coachwork.Profile.CROSSOVER
            newBody==LivingFleet.Body.WAGON -> Coachwork.Profile.WAGON
            newBody==LivingFleet.Body.DOUBLE_CAB -> Coachwork.Profile.DOUBLE_CAB
            newBody==LivingFleet.Body.VAN -> Coachwork.Profile.VAN
            newBody==LivingFleet.Body.BUS -> Coachwork.Profile.BUS
            isBus || isTruck -> Coachwork.Profile.COMMERCIAL
            isPickup -> Coachwork.Profile.PICKUP
            vehicleId == VehicleId.BARQ -> Coachwork.Profile.COUPE
            vehicleId == VehicleId.SHAHIQ || vehicleId == VehicleId.RAHHAL -> Coachwork.Profile.WAGON
            else -> Coachwork.Profile.SALOON
        }
        val canopy = canopies.getOrPut(profile) { Coachwork.build(profile).mapValues { GpuMesh(it.value) } }
        for ((material, mesh) in canopy) {
            val paint = material == Coachwork.Material.PAINT
            val glass = material == Coachwork.Material.GLAZING
            val chrome = material == Coachwork.Material.BRIGHTWORK
            val r = when { paint -> pr; chrome -> .68f; glass -> .62f; else -> .045f }
            val g = when { paint -> pg; chrome -> .73f; glass -> .76f; else -> .05f }
            val b = when { paint -> pb; chrome -> .76f; glass -> .85f; else -> .055f }
            drawOrientedMesh(mesh,t.posX+fwdX*cabOffset,baseY+lowerH+cabH*.44f,t.posZ+fwdZ*cabOffset,
                visualHeading,pitchDeg,rollDeg,wid*.94f,cabH,cabLen,r,g,b,
                texId=if (glass) textures.autoGlassTex else textures.whiteTex,
                metallic=when { paint -> paintMet; chrome -> .86f; glass -> .58f; else -> .02f },
                roughness=when { paint -> paintRough; glass -> .10f; chrome -> .21f; else -> .81f })
        }
        // Left & Right Aerodynamic Side Mirrors
        for (sx in intArrayOf(-1, 1)) {
            drawOrientedMesh(
                roundedMesh,
                t.posX + fwdX * (cabOffset + cabLen * 0.28f) + rightX * (sx * (wid * 0.53f)),
                baseY + lowerH + 0.16f,
                t.posZ + fwdZ * (cabOffset + cabLen * 0.28f) + rightZ * (sx * (wid * 0.53f)),
                visualHeading, pitchDeg, rollDeg,
                0.24f, 0.14f, 0.18f, pr, pg, pb, metallic = paintMet, roughness = paintRough
            )
        }

        if (isPickup && custom.pickupAccessory == PickupAccessoryType.NONE) {
            val bedX = t.posX - fwdX * len * 0.26f; val bedZ = t.posZ - fwdZ * len * 0.26f
            if (t.payloadKg>0f) {
                val bags=kotlin.math.ceil(t.payloadKg/46f).toInt().coerceIn(1,8)
                for (bag in 0 until bags) {
                    val across=(bag%2-.5f)*.54f
                    val along=(bag/2%2-.5f)*.64f
                    val x=bedX+rightX*across+fwdX*along
                    val z=bedZ+rightZ*across+fwdZ*along
                    val y=baseY+lowerH+.23f+bag/4*.285f
                    drawOrientedMesh(roundedMesh,x,y,z,visualHeading+(bag%3-1)*.09f,
                        pitchDeg,rollDeg,.50f,.34f,.67f,.54f,.38f,.19f,roughness=.96f)
                    drawOrientedBox(x,y+.163f,z,visualHeading,.035f,.016f,.53f,.28f,.19f,.095f)
                }
            }
            drawOrientedBox(bedX, baseY + lowerH + 0.04f, bedZ, visualHeading,
                wid * 0.82f, 0.06f, len * 0.35f, 0.15f, 0.17f, 0.16f)
            for (side in intArrayOf(-1, 1)) drawOrientedMesh(roundedMesh,
                bedX + rightX * side * wid * 0.43f, baseY + lowerH + 0.17f,
                bedZ + rightZ * side * wid * 0.43f, visualHeading, pitchDeg, rollDeg,
                0.14f, 0.30f, len * 0.38f, pr, pg, pb, metallic = paintMet, roughness = paintRough)
        }
        // Door pulls follow the belt line, including the rear door on longer cabs.
        for (side in intArrayOf(-1, 1)) {
            val doors = if (isTruck || lc79 || vehicleId == VehicleId.BARQ) 1 else 2
            for (i in 0 until doors) {
                val along = cabOffset + cabLen*(.12f-.37f*i)
                drawOrientedMesh(roundedMesh,t.posX+rightX*side*wid*.492f+fwdX*along,
                    baseY+lowerH*.85f,t.posZ+rightZ*side*wid*.492f+fwdZ*along,visualHeading,
                    pitchDeg,rollDeg,.045f,.052f,.17f,.42f,.44f,.45f,metallic=.67f,roughness=.28f)
            }
        }

        // 5. Dual Chrome Rear Exhaust Tips
        for (sx in intArrayOf(-1, 1)) {
            drawOrientedMesh(
                cubeMesh,
                t.posX - fwdX * (len * 0.505f) + rightX * (sx * wid * 0.30f),
                baseY + 0.14f,
                t.posZ - fwdZ * (len * 0.505f) + rightZ * (sx * wid * 0.30f),
                visualHeading, pitchDeg, rollDeg,
                0.15f, 0.11f, 0.18f, 0.80f, 0.84f, 0.88f, metallic = 0.92f, roughness = 0.12f
            )
        }

        // 6. Truck Cargo / Pickup Accessories / Bullbar / Roof Rack / Rescue Lightbar
        if (isTruck) {
            drawOrientedMesh(cubeMesh, t.posX - fwdX * (len * 0.18f), baseY + lowerH + 0.95f, t.posZ - fwdZ * (len * 0.18f), visualHeading, pitchDeg, rollDeg, wid * 0.95f, 1.95f, len * 0.56f, 0.90f, 0.88f, 0.82f)
        } else if (isPickup && custom.pickupAccessory != PickupAccessoryType.NONE) {
            val accH = if (custom.pickupAccessory == PickupAccessoryType.CANOPY_TENT) cabH else 0.65f
            drawOrientedMesh(
                cubeMesh,
                t.posX - fwdX * (len * 0.24f), baseY + lowerH + accH * 0.5f, t.posZ - fwdZ * (len * 0.24f),
                visualHeading, pitchDeg, rollDeg, wid * 0.86f, accH, len * 0.38f,
                if (custom.pickupAccessory == PickupAccessoryType.CANOPY_TENT) 0.78f else 0.18f,
                if (custom.pickupAccessory == PickupAccessoryType.CANOPY_TENT) 0.70f else 0.19f,
                if (custom.pickupAccessory == PickupAccessoryType.CANOPY_TENT) 0.54f else 0.22f
            )
        }
        if (custom.bullbarStyle != BullbarStyle.NONE) {
            drawOrientedMesh(cubeMesh, t.posX + fwdX * (len * 0.53f), baseY + 0.32f, t.posZ + fwdZ * (len * 0.53f), visualHeading, pitchDeg, rollDeg, wid * 0.94f, 0.34f, 0.24f, 0.14f, 0.15f, 0.18f, metallic = 0.72f, roughness = 0.25f)
        }
        if (custom.roofRackInstalled) {
            val roofY = baseY + lowerH + cabH + 0.04f
            drawOrientedMesh(cubeMesh, t.posX + fwdX * cabOffset, roofY, t.posZ + fwdZ * cabOffset, visualHeading, pitchDeg, rollDeg, wid * 0.70f, 0.10f, cabLen * 0.62f, 0.15f, 0.16f, 0.20f, metallic = 0.6f, roughness = 0.3f)
            if (custom.roofCargoBoxInstalled) {
                drawOrientedMesh(cabinMesh, t.posX + fwdX * cabOffset, roofY + 0.22f, t.posZ + fwdZ * cabOffset, visualHeading, pitchDeg, rollDeg, wid * 0.50f, 0.32f, cabLen * 0.54f, 0.14f, 0.16f, 0.20f, metallic = 0.7f, roughness = 0.18f)
            }
        }
        if (vehicleId == VehicleId.BARQ) {
            // Signature Carbon-Fiber GT Rear Wing & Twin Aerodynamic Struts for the Sports Car!
            drawOrientedMesh(
                cubeMesh,
                t.posX - fwdX * (len * 0.44f), baseY + lowerH + 0.30f, t.posZ - fwdZ * (len * 0.44f),
                visualHeading, pitchDeg, rollDeg, wid * 0.96f, 0.07f, 0.30f,
                0.09f, 0.10f, 0.13f, metallic = 0.78f, roughness = 0.16f
            )
            for (sx in intArrayOf(-1, 1)) {
                drawOrientedMesh(
                    cubeMesh,
                    t.posX - fwdX * (len * 0.44f) + rightX * (sx * wid * 0.31f), baseY + lowerH + 0.15f, t.posZ - fwdZ * (len * 0.44f) + rightZ * (sx * wid * 0.31f),
                    visualHeading, pitchDeg, rollDeg, 0.07f, 0.28f, 0.16f, 0.11f, 0.12f, 0.15f
                )
            }
        } else if (vehicleId in listOf(VehicleId.SHAHIQ, VehicleId.RAHHAL)) {
            val spareDiameter = spec.wheelRadiusM * 1.86f
            drawOrientedMesh(wheelMesh,t.posX-fwdX*len*.518f,baseY+lowerH*.73f,
                t.posZ-fwdZ*len*.518f,visualHeading+PI.toFloat()*.5f,pitchDeg,rollDeg,
                .26f,spareDiameter,spareDiameter,.86f,.86f,.85f,
                texId=textures.alloyRimTex,metallic=.21f,roughness=.63f)
        } else if (vehicleId in listOf(VehicleId.MADINA, VehicleId.ASIL, VehicleId.SAHIL)) {
            // Sleek Brushed-Chrome Beltline Accent Molding
            drawOrientedMesh(
                cubeMesh,
                t.posX, baseY + lowerH * 0.92f, t.posZ,
                visualHeading, pitchDeg, rollDeg, wid * 1.015f, 0.05f, len * 0.84f,
                0.86f, 0.89f, 0.94f, metallic = 0.94f, roughness = 0.10f
            )
        }
        if (vehicleId == VehicleId.MUNQIDH) {
            val roofY = baseY + lowerH + cabH + 0.16f
            val flashA = ((weatherAnimTime * 7f).toInt() % 2 == 0)
            drawOrientedBox(t.posX + fwdX * cabOffset - rightX * 0.38f, roofY, t.posZ + fwdZ * cabOffset - rightZ * 0.38f, visualHeading, 0.45f, 0.20f, 0.26f, 1f, 0.55f, 0.05f, emR = if (flashA) 1.9f else 0.1f, emG = if (flashA) 0.8f else 0.05f)
            drawOrientedBox(t.posX + fwdX * cabOffset + rightX * 0.38f, roofY, t.posZ + fwdZ * cabOffset + rightZ * 0.38f, visualHeading, 0.45f, 0.20f, 0.26f, 0.12f, 0.55f, 1f, emB = if (!flashA) 1.9f else 0.1f, emG = if (!flashA) 0.7f else 0.05f)
        }

        if (t.jobPayloadKg in 275f..300f && (isPickup || isTruck)) {
            for (side in listOf(-1,1)) {
                val x = t.posX - fwdX * len*.30f + rightX * side * wid*.20f
                val z = t.posZ - fwdZ * len*.30f + rightZ * side * wid*.20f
                drawOrientedMesh(roundedMesh,x,baseY+lowerH+.20f,z,visualHeading,pitchDeg,rollDeg,
                    wid*.36f,.46f,len*.26f,.57f,.42f,.25f)
                drawOrientedBox(x,baseY+lowerH+.44f,z,visualHeading,wid*.38f,.035f,.09f,.24f,.21f,.15f)
            }
        }
        // 7. 4 High-Detail 24-Segment Alloy Wheels with Red Brake Calipers & Steering Angle
        val wb = spec.wheelbaseM * 0.5f
        val tr = spec.trackWidthM * 0.5f
        for (sx in intArrayOf(-1, 1)) {
            drawWheel(
                t.posX + rightX * (sx * tr) + fwdX * wb,
                t.posY + spec.wheelRadiusM + (if (sx < 0) t.wheelHeights.frontLeft else t.wheelHeights.frontRight),
                t.posZ + rightZ * (sx * tr) + fwdZ * wb,
                visualHeading, t.frontSteerRad, t.wheelRotationRad, spec.wheelRadiusM, 0.33f
            )
            drawWheel(
                t.posX + rightX * (sx * tr) - fwdX * wb,
                t.posY + spec.wheelRadiusM + (if (sx < 0) t.wheelHeights.rearLeft else t.wheelHeights.rearRight),
                t.posZ + rightZ * (sx * tr) - fwdZ * wb,
                visualHeading, 0f, t.wheelRotationRad, spec.wheelRadiusM, 0.35f
            )
        }

        // 8. Signature LED DRLs, High/Low Beam Headlights, Full-Width Rear LED Taillight Bar & Blinkers
        val hlOn = t.headlightsOn || atmo.nightFactor > 0.32f || t.inTunnel
        val hlEm = when {
            t.headlightBeamMode == HeadlightBeamMode.HIGH_BEAM -> 2.4f
            hlOn -> 1.65f
            else -> 0.55f // Modern crisp white DRL signature always visible!
        }
        val blEm = if (t.brake > 0.08f || t.handbrake) 2.2f else 0.45f

        fun rear(mesh: GpuMesh, x: Float, height: Float, d: Float, w: Float, h: Float, depth: Float,
                 r: Float, g: Float, b: Float, tex: Int = textures.whiteTex, glow: Float = 0f) {
            drawOrientedMesh(mesh,t.posX+rightX*x-fwdX*d,baseY+height,t.posZ+rightZ*x-fwdZ*d,
                visualHeading,pitchDeg,rollDeg,w,h,depth,r,g,b,texId=tex,emR=glow,roughness=.36f)
        }
        val pickupTail = isPickup && custom.pickupAccessory == PickupAccessoryType.NONE
        if (pickupTail) {
            rear(roundedMesh,0f,lowerH+.085f,len*.466f,wid*.83f,.26f,.105f,pr,pg,pb)
            rear(roundedMesh,0f,lowerH+.15f,len*.483f,.24f,.047f,.045f,.09f,.10f,.11f)
        }
        rear(roundedMesh,0f,lowerH*.22f,len*.494f,wid*.91f,.145f,.19f,.14f,.15f,.16f)
        val plateX = if (profile==Coachwork.Profile.WAGON) -wid*.31f else 0f
        val plateY = if (profile==Coachwork.Profile.WAGON) lowerH*.30f else lowerH*.43f
        rear(roundedMesh,plateX,plateY,len*.507f,.47f,.148f,.052f,.10f,.105f,.11f)
        rear(cubeMesh,plateX,plateY,len*.515f,.422f,.115f,.023f,1f,1f,1f,textures.rearPlateTex)
        if (profile==Coachwork.Profile.COUPE) {
            rear(roundedMesh,0f,lowerH*.66f,len*.503f,wid*.81f,.032f,.042f,.58f,.025f,.02f,glow=blEm*.42f)
        }

        for (sx in intArrayOf(-1, 1)) {
            drawOrientedMesh(
                if(lc79) humanMesh else cubeMesh,
                t.posX + fwdX * (len * 0.505f) + rightX * (sx * wid * 0.36f),
                baseY + lowerH * 0.54f,
                t.posZ + fwdZ * (len * 0.505f) + rightZ * (sx * wid * 0.36f),
                visualHeading, pitchDeg, rollDeg,
                if(lc79) .31f else .42f, if(lc79) .31f else if(prado) .115f else .16f,
                if(lc79) .14f else .09f, 0.96f, 0.98f, 1.0f,
                emR = hlEm, emG = hlEm * 0.96f, emB = hlEm * 0.88f
            )
            val isBlinkerLit = blinkerOn && ((sx < 0 && t.leftIndicatorOn) || (sx > 0 && t.rightIndicatorOn))
            val vertical = isPickup || isTruck || isBus || prado
            val lampX = sx*wid*(if (vertical) .398f else .355f)
            val lampWidth = wid*(if (vertical) .105f else .205f)
            val lampHeight = if (vertical) .27f else .12f
            val lampY = lowerH*.56f
            rear(roundedMesh,lampX,lampY,len*.491f,lampWidth+.035f,lampHeight+.035f,.14f,.16f,.04f,.045f)
            rear(roundedMesh,lampX,lampY,len*.504f,lampWidth,lampHeight,.055f,.42f,.028f,.025f)
            rear(roundedMesh,lampX,lampY+lampHeight*.20f,len*.51f,lampWidth*.87f,.034f,.033f,
                .75f,.04f,.028f,glow=blEm*.68f)
            rear(roundedMesh,lampX+sx*lampWidth*.30f,lampY-lampHeight*.18f,len*.51f,
                lampWidth*.24f,lampHeight*.27f,.034f,if(isBlinkerLit) 1f else .62f,
                if(isBlinkerLit) .62f else .33f,.12f,glow=if(isBlinkerLit) 1.6f else .02f)

        }
    }

    private fun drawCockpitInterior(
        t: VehicleTelemetry,
        custom: VehicleCustomization,
        wheelStyle: SteeringWheelStyle,
        seatSide: DriverSeatSide,
        atmo: AtmosphereSnapshot,
        weather: WeatherPreset,
        blinker: Boolean,
        liveMirror: Boolean,
        viewMode: CameraMode,
        boardingProgress: Float = 1f
    ) {
        val cabin = CabinLayout.of(t.vehicleId)
        val driverSign = if (seatSide == DriverSeatSide.LEFT_HAND) -1 else 1
        val seatX = cabin.driverX * driverSign
        val fwdX = sin(t.headingRad); val fwdZ = cos(t.headingRad)
        val rightX = cos(t.headingRad); val rightZ = -sin(t.headingRad)
        val y = t.posY + t.suspensionBounceM * .65f
        val yaw = t.headingRad * 180f / PI.toFloat()
        fun mount(localX: Float, localY: Float, localZ: Float) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.posX + rightX * localX + fwdX * localZ,
                y + localY, t.posZ + rightZ * localX + fwdZ * localZ)
            Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
        }
        val parts = cabinShells.getOrPut(cabin to driverSign) {
            CabinGeometry.bake(cabin, driverSign).mapValues { GpuMesh(it.value) }
        }
        mount(0f, 0f, 0f)
        val lamp = .038f + atmo.nightFactor * .046f
        for ((material, mesh) in parts) {
            drawMeshWithCurrentMatrix(mesh, material.r, material.g, material.b,
                textures.whiteTex, 0f, 1f, 1f, lamp, lamp * .86f, lamp * .72f,
                material.metal, material.roughness)
        }

        if (cabin != CabinLayout.COMMERCIAL) {
            val color = runCatching { Color.parseColor(custom.paintColorHex) }.getOrDefault(Color.rgb(200, 114, 54))
            mount(0f, cabin.cowl - .235f, cabin.glassBaseZ + .38f)
            Matrix.scaleM(modelMatrix, 0, cabin.width * .94f, .24f, 1.44f)
            drawMeshWithCurrentMatrix(slopedBodyMesh, Color.red(color) / 255f, Color.green(color) / 255f,
                Color.blue(color) / 255f, textures.whiteTex, 0f, 1f, 1f, 0f, 0f, 0f, .64f, .23f)
        }

        val cluster = instrumentPanels.getOrPut(cabin) {
            GpuMesh(CabinGeometry.panel(cabin.clusterWidth, .192f))
        }
        mount(seatX, cabin.clusterY, cabin.clusterZ - .057f)
        drawCabinTexture(cluster, cabinDisplays.cluster(cabin, t, blinker, weatherAnimTime), opaque = true)

        val wheel = if (wheelStyle == SteeringWheelStyle.EUROPEAN_LUXURY) steerRingFlat else steerRingRound
        val timber = wheelStyle == SteeringWheelStyle.GULF_YEMENI || wheelStyle == SteeringWheelStyle.CLASSIC_HERITAGE
        fun mountWheel() {
            mount(seatX, cabin.wheelY, cabin.wheelZ)
            Matrix.rotateM(modelMatrix, 0, 16f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, -t.steeringWheelAngleDeg, 0f, 0f, 1f)
        }
        mountWheel()
        Matrix.scaleM(modelMatrix, 0, cabin.wheelSize, cabin.wheelSize, cabin.wheelSize)
        drawMeshWithCurrentMatrix(wheel, if (timber) .44f else .145f, if (timber) .24f else .16f,
            if (timber) .116f else .18f, textures.whiteTex, 0f, 1f, 1f, .035f, .030f, .025f, .04f, .65f)
        mountWheel()
        Matrix.scaleM(modelMatrix, 0, cabin.wheelSize * .90f, .053f, .034f)
        drawMeshWithCurrentMatrix(roundedMesh, .32f, .34f, .36f, textures.whiteTex, 0f, 1f, 1f,
            .042f, .037f, .03f, .46f, .38f)
        mountWheel()
        Matrix.translateM(modelMatrix,0,0f,-cabin.wheelSize*.235f,.006f)
        Matrix.scaleM(modelMatrix,0,.059f,cabin.wheelSize*.31f,.039f)
        drawMeshWithCurrentMatrix(roundedMesh,.31f,.34f,.37f,textures.whiteTex,0f,1f,1f,.024f,.025f,.026f,.55f,.35f)
        for(side in intArrayOf(-1,1)) {
            mountWheel()
            Matrix.translateM(modelMatrix,0,side*cabin.wheelSize*.29f,.010f,-.024f)
            Matrix.scaleM(modelMatrix,0,.066f,.046f,.019f)
            drawMeshWithCurrentMatrix(roundedMesh,.088f,.097f,.105f,textures.whiteTex,0f,1f,1f,.02f,.022f,.024f,.10f,.55f)
        }
        mountWheel()
        Matrix.translateM(modelMatrix, 0, 0f, -.032f, -.022f)
        Matrix.scaleM(modelMatrix, 0, .133f, .115f, .045f)
        drawMeshWithCurrentMatrix(roundedMesh, .102f, .107f, .111f, textures.whiteTex, 0f, 1f, 1f,
            .04f, .034f, .028f, .10f, .64f)
        drawCabinControlsAndDriver(t,cabin,driverSign,y,viewMode,boardingProgress)
        drawCabinPassengers(t,cabin,driverSign,y)

        val glass = windshields.getOrPut(cabin) {
            GpuMesh(CabinGeometry.panel(cabin.width * .954f, cabin.roof - cabin.cowl - .055f,
                cabin.glassBaseZ - .015f, cabin.glassTopZ + .020f))
        }
        val rainAmount = when (weather) {
            WeatherPreset.HEAVY_RAIN -> if (frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW) .57f else 1f
            WeatherPreset.LIGHT_RAIN -> .38f
            else -> 0f
        }
        mount(0f, (cabin.cowl + cabin.roof) * .5f, 0f)
        drawCabinTexture(glass, cabinDisplays.windshield(rainAmount, t.speedKmh, t.wiperPhaseRad,
            weatherAnimTime), opaque = false)

        if (liveMirror && fxEngine.mirrorFboReady) {
            val mirrorY = cabin.roof - .255f
            val mirrorZ = cabin.glassTopZ + (cabin.glassBaseZ - cabin.glassTopZ) * .30f - .085f
            mount(0f, mirrorY, mirrorZ)
            Matrix.scaleM(modelMatrix, 0, .324f, .108f, .055f)
            drawMeshWithCurrentMatrix(roundedMesh, .102f, .12f, .13f, textures.whiteTex, 0f, 1f, 1f,
                .05f, .044f, .04f, .21f, .42f)
            mount(0f, mirrorY, mirrorZ - .031f)
            drawCabinTexture(mirrorGlass, fxEngine.mirrorColorTex, opaque = true)
        }
    }

    private fun drawCabinTexture(mesh: GpuMesh, texture: Int, opaque: Boolean) {
        GLES30.glUniform1f(shaders.uUnlit, 1f)
        if (!opaque) {
            GLES30.glDepthMask(false)
            GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        drawMeshWithCurrentMatrix(mesh, 1f, 1f, 1f, texture, 1f, 1f, 1f, 0f, 0f, 0f, 0f, 1f)
        if (!opaque) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(true)
        }
        GLES30.glUniform1f(shaders.uUnlit, 0f)
    }

    private fun loadDriverMesh(path:String):GpuMesh {
        val bytes=assets.open(path).use { it.readBytes() }
        require(bytes.isNotEmpty() && bytes.size%96==0) { "Invalid driver mesh: $path" }
        val data=FloatArray(bytes.size/4)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(data)
        return GpuMesh(data)
    }

    /** Driver anatomy and all mechanical controls share the same cabin coordinate system.
     * The head is omitted only in a true eye-level first-person or pedal camera. */
    private fun drawCabinControlsAndDriver(t:VehicleTelemetry,cabin:CabinLayout,driverSign:Int,
                                          bodyY:Float,viewMode:CameraMode,boardingProgress:Float=1f) {
        val driverX=cabin.driverX*driverSign
        val fwdX=sin(t.headingRad);val fwdZ=cos(t.headingRad)
        val rightX=cos(t.headingRad);val rightZ=-sin(t.headingRad)
        fun world(p:CabinPoint)=CabinPoint(t.posX+rightX*p.x+fwdX*p.z,bodyY+p.y,t.posZ+rightZ*p.x+fwdZ*p.z)
        fun part(p:CabinPoint,w:Float,h:Float,d:Float,r:Float,g:Float,b:Float,
                 human:Boolean=false,pitch:Float=0f,metal:Float=.03f,rough:Float=.82f) {
            val wld=world(p)
            drawOrientedMesh(if(human) driverDetailMesh else roundedMesh,wld.x,wld.y,wld.z,
                t.headingRad,pitch,0f,w,h,d,r,g,b,emR=.018f,emG=.015f,emB=.012f,metallic=metal,roughness=rough)
        }
        fun limb(a:CabinPoint,b:CabinPoint,width:Float,r:Float,g:Float,bl:Float) {
            val aw=world(a);val bw=world(b)
            drawLimbSegment(aw.x,aw.y,aw.z,bw.x,bw.y,bw.z,width,r,g,bl)
        }
        fun pedal(offset:Float,pressure:Float,width:Float,height:Float):CabinPoint {
            val center=cabinMotion.pedal(cabin,driverX,offset,pressure)
            val pivot=CabinPoint(center.x,cabin.floorY+.43f,cabin.dashDepth-.045f)
            limb(pivot,center,.032f,.40f,.43f,.46f)
            val pitch = -19f - pressure * 27f
            val angle = pitch * PI.toFloat() / 180f
            val cosine = cos(angle)
            val sine = sin(angle)
            part(center,width,height,.039f,.40f,.43f,.45f,pitch=pitch,metal=.65f,rough=.37f)
            // Raised rubber tread ribs remain visible as the pedal rotates.
            val ribs=if(frameQuality==com.masalik.yemen.game.GraphicsQuality.LOW) -1..1 else -2..2
            for(i in ribs) {
                val rise = i * height * .145f
                val face = -.021f
                val rib = CabinPoint(center.x, center.y + rise * cosine - face * sine,
                    center.z + rise * sine + face * cosine)
                part(rib,width*.80f,.012f,.017f,.075f,.083f,.09f,pitch=pitch)
            }
            return center
        }
        val gas=pedal(.125f,cabinMotion.gas,.062f,.145f)
        val brake=pedal(-.005f,cabinMotion.brake,.104f,.102f)
        val clutch=if(t.transmissionMode=="manual") pedal(-.139f,cabinMotion.clutch,.086f,.108f)
            else CabinPoint(driverX-.145f,cabin.floorY+.12f,cabin.dashDepth-.29f)

        // Mechanical selector and parking lever: the driver's hand reaches the actual knob.
        val gearBase=CabinPoint(0f,cabin.consoleY+.12f,cabin.gearZ)
        val knob=cabinMotion.gearKnob(cabin)
        limb(gearBase,knob,.043f,.52f,.55f,.56f)
        part(knob,.085f,.086f,.074f,.105f,.114f,.12f,metal=.14f,rough=.43f)
        part(CabinPoint(knob.x,knob.y+.037f,knob.z),.060f,.015f,.060f,.61f,.62f,.60f,metal=.70f,rough=.28f)
        val parkingBase=CabinPoint(-driverSign*.055f,cabin.consoleY+.035f,cabin.handbrakeZ)
        val parkingGrip=cabinMotion.parkingGrip(cabin,driverSign)
        limb(parkingBase,parkingGrip,.035f,.28f,.31f,.33f)
        val leverMid=parkingBase.mix(parkingGrip,.77f)
        limb(leverMid,parkingGrip,.058f,.075f,.080f,.085f)
        part(parkingGrip,.049f,.045f,.040f,.55f,.58f,.60f,metal=.65f,rough=.34f)

        val lean=t.steeringInputNorm.coerceIn(-1f,1f)*.023f
        val pitchLean=(cabinMotion.brake-cabinMotion.gas)*.023f
        val hip=CabinPoint(driverX,cabin.seatBaseY+.105f,cabin.seatZ+.045f)
        val shoulders=CabinPoint(driverX+lean,cabin.seatY-.255f,cabin.seatZ+.09f+pitchLean)
        val skinR=.70f;val skinG=.53f;val skinB=.41f
        val shirtR=.79f;val shirtG=.76f;val shirtB=.67f
        val jeansR=.17f;val jeansG=.22f;val jeansB=.28f

        if(viewMode!=CameraMode.CABIN_PEDALS && boardingProgress>=.55f) {
            part(hip,.34f,.20f,.28f,jeansR,jeansG,jeansB,true)
            val torso=world(hip.mix(shoulders,.58f))
            drawOrientedMesh(driverShirtMesh,torso.x,torso.y,torso.z,t.headingRad,7f,lean*45f,
                .405f,.49f,.255f,shirtR,shirtG,shirtB,metallic=0f,roughness=.93f,
                emR=.018f,emG=.016f,emB=.012f)
            // Fabric seams, collar and diagonal seat belt.
            part(CabinPoint(shoulders.x,cabin.seatY-.195f,shoulders.z+.082f),.17f,.07f,.080f,.92f,.90f,.84f)
            limb(CabinPoint(shoulders.x+driverSign*.175f,shoulders.y+.04f,shoulders.z+.13f),
                CabinPoint(hip.x-driverSign*.13f,hip.y-.01f,hip.z+.132f),.038f,.095f,.10f,.115f)
        }

        // Seated legs: the right foot changes between gas and brake. The left foot
        // depresses the clutch only in manual mode and rests otherwise.
        val footRight=gas.mix(brake,(cabinMotion.brake*3.5f).coerceIn(0f,1f))
        for(side in intArrayOf(-1,1)) if (boardingProgress>=.55f) {
            val foot=if(side>0) footRight else clutch
            val h=CabinPoint(hip.x+side*.115f,hip.y,hip.z+.075f)
            val ankle=CabinPoint(foot.x,foot.y-.05f,foot.z-.13f)
            val knee=CabinMotion.joint(h,ankle,CabinPoint(side*.10f,1f,.45f),.445f,.43f)
            limb(h,knee,.162f,jeansR,jeansG,jeansB)
            limb(knee,ankle,.125f,jeansR,jeansG,jeansB)
            part(CabinPoint(foot.x,foot.y-.055f,foot.z-.11f),.105f,.083f,.25f,.088f,.080f,.072f,true,pitch=-8f)
            part(CabinPoint(foot.x,foot.y-.091f,foot.z-.108f),.105f,.025f,.24f,.045f,.047f,.048f)
        }

        if(viewMode!=CameraMode.CABIN_PEDALS && boardingProgress>=.55f) {
            val gearReach=sin(cabinMotion.gearReach*PI.toFloat()).coerceIn(0f,1f)
            val parkingReach=sin(cabinMotion.parkingReach*PI.toFloat()).coerceIn(0f,1f)
            for(side in intArrayOf(-1,1)) {
                var hand=cabinMotion.wheelGrip(cabin,driverX,side,t.steeringWheelAngleDeg)
                if(side==-driverSign) {
                    hand=if(parkingReach>gearReach) hand.mix(parkingGrip,parkingReach) else hand.mix(knob,gearReach)
                }
                val shoulder=CabinPoint(shoulders.x+side*.195f,shoulders.y-.04f,shoulders.z)
                val elbow=CabinMotion.joint(shoulder,hand,CabinPoint(side*.45f,-1f,-.15f),.34f,.34f)
                limb(shoulder,elbow,.112f,shirtR,shirtG,shirtB)
                val wrist=elbow.mix(hand,.88f)
                limb(elbow,wrist,.081f,skinR,skinG,skinB)
                limb(wrist,hand,.055f,skinR,skinG,skinB)
                part(hand,.090f,.076f,.104f,skinR,skinG,skinB,true)
                for(finger in -1..2) {
                    part(CabinPoint(hand.x+finger*.018f,hand.y-.026f,hand.z+.027f),
                        .023f,.054f,.042f,skinR*.97f,skinG*.97f,skinB*.97f,true)
                }
                part(CabinPoint(hand.x-side*.039f,hand.y+.011f,hand.z),.039f,.052f,.048f,skinR,skinG,skinB,true)
            }
        }
        if(viewMode==CameraMode.CABIN_PASSENGER && boardingProgress>=.55f) {
            // Anatomical CC0 MakeHuman head and neck topology, with an original
            // procedural complexion and close-cropped hair texture. No real person's likeness.
            val head=CabinPoint(driverX+lean,cabin.seatY-.012f,cabin.seatZ+.065f+pitchLean)
            val hp=world(head)
            drawOrientedMesh(driverHeadMesh,hp.x,hp.y,hp.z,t.headingRad,
                -pitchLean*120f,lean*45f,1f,1f,1f,1f,1f,1f,
                texId=textures.driverSkinTex,metallic=0f,roughness=.84f,
                emR=.021f,emG=.017f,emB=.014f)
            part(CabinPoint(head.x,head.y-.158f,head.z-.012f),.085f,.068f,.086f,
                skinR,skinG,skinB,true)
            // Eye geometry uses the anatomical eye-joint coordinates of the source mesh.
            for(side in intArrayOf(-1,1)) {
                val eye=CabinPoint(head.x+side*.0323f,head.y-.0017f,head.z+.0636f)
                part(eye,.0288f,.0288f,.0288f,.83f,.81f,.75f,true)
                part(CabinPoint(eye.x,eye.y,eye.z+.0134f),.012f,.012f,.003f,.19f,.12f,.072f,true)
                part(CabinPoint(eye.x,eye.y,eye.z+.015f),.0058f,.0058f,.0018f,.023f,.021f,.018f,true)
            }
        }
    }

    private fun drawLimbSegment(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
        width: Float, r: Float, g: Float, b: Float) {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
        val horizontal = kotlin.math.sqrt(dx * dx + dz * dz)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, (ax + bx) * 0.5f, (ay + by) * 0.5f, (az + bz) * 0.5f)
        Matrix.rotateM(modelMatrix, 0, kotlin.math.atan2(dx, dz) * 180f / PI.toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, kotlin.math.atan2(horizontal, dy) * 180f / PI.toFloat(), 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, width, len + width * 0.5f, width)
        drawMeshWithCurrentMatrix(humanMesh, r, g, b, textures.whiteTex, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0.9f)
    }

    private fun drawWeatherParticles(weather: WeatherPreset) {
        val isSand = weather == WeatherPreset.SANDSTORM
        val count = if (frameQuality == com.masalik.yemen.game.GraphicsQuality.LOW) 12 else if (weather == WeatherPreset.HEAVY_RAIN) 68 else 36
        val r = if (isSand) 0.88f else 0.80f
        val g = if (isSand) 0.70f else 0.88f
        val b = if (isSand) 0.44f else 0.98f

        for (i in 0 until count) {
            val seed = i * 19.37f
            val px = currentCamX + sin(seed + weatherAnimTime * (if (isSand) 3.6f else 0.3f)) * 16f
            val pz = currentCamZ + cos(seed * 1.3f + weatherAnimTime * 0.4f) * 16f
            val fall = ((weatherAnimTime * (if (isSand) 4.2f else 20f) + i * 0.7f) % 10f)
            val py = currentCamY + 5f - fall
            drawOrientedBox(
                px, py, pz, 0f,
                if (isSand) 0.16f else 0.025f,
                if (isSand) 0.14f else 0.78f,
                if (isSand) 0.16f else 0.025f,
                r, g, b
            )
        }
    }

    private fun drawContactShadow(x: Float, y: Float, z: Float, headingRad: Float, sx: Float, sz: Float) {
        GLES30.glDepthMask(false)
        Matrix.setIdentityM(modelMatrix, 0)
        // The shadow slides away from the sun, so cars read as lit from the actual sun direction.
        Matrix.translateM(modelMatrix, 0, x + sunShadowShiftX, y, z + sunShadowShiftZ)
        Matrix.rotateM(modelMatrix, 0, headingRad * 180f / PI.toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, 1f, sz)
        drawMeshWithCurrentMatrix(quadMesh, 1f, 1f, 1f, textures.contactShadowTex, 1f, 1f, 1f, 0f, 0f, 0f, 0f, 1f, alpha = 0.85f)
        GLES30.glDepthMask(true)
    }

    private fun drawWheel(
        x: Float, y: Float, z: Float,
        headingRad: Float, steerRad: Float, spinRad: Float,
        radius: Float, width: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, (headingRad + steerRad) * 180f / PI.toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, spinRad * 180f / PI.toFloat(), 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, width, radius * 2f, radius * 2f)
        drawMeshWithCurrentMatrix(wheelMesh, 1f, 1f, 1f, textures.alloyRimTex, 1f, 1f, 1f, 0f, 0f, 0f, 0.52f, 0.28f)
    }

    private fun drawOrientedMesh(
        mesh: GpuMesh,
        x: Float, y: Float, z: Float,
        headingRad: Float,
        pitchDeg: Float,
        rollDeg: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        texId: Int = textures.whiteTex,
        uvScaleX: Float = 1f,
        uvScaleY: Float = 1f,
        emR: Float = 0f,
        emG: Float = 0f,
        emB: Float = 0f,
        metallic: Float = 0.05f,
        roughness: Float = 0.72f
    ) {
        val xEye=x-currentCamX; val yEye=y-currentCamY; val zEye=z-currentCamZ
        val depth=-(viewMatrix[2]*xEye+viewMatrix[6]*yEye+viewMatrix[10]*zEye)
        val radius=mesh.radius*maxOf(abs(sx),abs(sy),abs(sz))
        if (depth < -radius || depth-radius > 445f) return
        val vx=viewMatrix[0]*xEye+viewMatrix[4]*yEye+viewMatrix[8]*zEye
        val vy=viewMatrix[1]*xEye+viewMatrix[5]*yEye+viewMatrix[9]*zEye
        // Expand by the sphere's lateral and longitudinal extent in camera coordinates.
        if (abs(vx)>maxOf(0f,depth+radius)/projMatrix[0]+radius ||
            abs(vy)>maxOf(0f,depth+radius)/projMatrix[5]+radius) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, headingRad * 180f / PI.toFloat(), 0f, 1f, 0f)
        if (abs(pitchDeg) > 0.01f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        if (abs(rollDeg) > 0.01f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        if (collectUrban && mesh === cubeMesh) {
            urbanBatch.add(UrbanMaterial(texId, r, g, b, uvScaleX, uvScaleY, emR, emG, emB, metallic, roughness), modelMatrix)
            return
        }
        val useTex = if (texId != textures.whiteTex) 1f else 0f
        drawMeshWithCurrentMatrix(mesh, r, g, b, texId, useTex, uvScaleX, uvScaleY, emR, emG, emB, metallic, roughness)
    }

    private fun drawOrientedBox(
        x: Float, y: Float, z: Float,
        headingRad: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        texId: Int = textures.whiteTex,
        uvScaleX: Float = 1f,
        uvScaleY: Float = 1f,
        emR: Float = 0f,
        emG: Float = 0f,
        emB: Float = 0f,
        metallic: Float = 0.05f,
        roughness: Float = 0.74f
    ) {
        drawOrientedMesh(cubeMesh, x, y, z, headingRad, 0f, 0f, sx, sy, sz, r, g, b, texId, uvScaleX, uvScaleY, emR, emG, emB, metallic, roughness)
    }

    private fun drawOrientedQuad(x: Float, y: Float, z: Float, headingRad: Float, sx: Float, sz: Float, texId: Int) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, headingRad * 180f / PI.toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, 1f, sz)
        drawMeshWithCurrentMatrix(quadMesh, 1f, 1f, 1f, texId, 1f, 1f, 1f, 0f, 0f, 0f, 0.04f, 0.65f)
    }

    private fun drawCone(x: Float, y: Float, z: Float, width: Float, height: Float, r: Float, g: Float, b: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, width, height, width)
        drawMeshWithCurrentMatrix(coneMesh, r, g, b, textures.whiteTex, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0.85f)
    }

    private fun drawMeshWithCurrentMatrix(
        mesh: GpuMesh,
        r: Float, g: Float, b: Float,
        texId: Int,
        useTex: Float,
        uvScaleX: Float,
        uvScaleY: Float,
        emR: Float, emG: Float, emB: Float,
        metallic: Float,
        roughness: Float,
        alpha: Float = 1f
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(shaders.uModelMatrix, 1, false, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(shaders.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES30.glUniform4f(shaders.uBaseColor, r, g, b, alpha)
        GLES30.glUniform3f(shaders.uEmissive, emR, emG, emB)
        GLES30.glUniform1f(shaders.uMetallic, metallic)
        GLES30.glUniform1f(shaders.uRoughness, roughness)
        GLES30.glUniform1f(shaders.uWetness, 0f)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glUniform1f(shaders.uUseTexture, useTex)
        GLES30.glUniform2f(shaders.uUvScale, uvScaleX, uvScaleY)
        mesh.draw()
    }

    private data class Quad4(val a: Float, val b: Float, val c: Float, val d: Float)
}

/** Where the middle of a ~1.5 m tall body's shadow lands relative to the body, in metres (x, z). Low sun gives a longer shift. */
internal fun sunShadowShift(sunX: Float, sunY: Float, sunZ: Float): Pair<Float, Float> {
    if (!sunX.isFinite() || !sunY.isFinite() || !sunZ.isFinite()) return 0f to 0f
    val up = sunY.coerceAtLeast(.18f)
    val k = .75f / up
    return (-sunX * k).coerceIn(-1.6f, 1.6f) to (-sunZ * k).coerceIn(-1.6f, 1.6f)
}

/** Vignette opacity: a light baseline, deeper with speed (focus narrows) and at night. Zero when effects are off. */
internal fun vignetteStrength(speedKmh: Float, nightFactor: Float, enabled: Boolean): Float {
    if (!enabled || !speedKmh.isFinite() || !nightFactor.isFinite()) return 0f
    val speed = (speedKmh / 160f).coerceIn(0f, 1f)
    return (.16f + .24f * speed + .08f * nightFactor.coerceIn(0f, 1f)).coerceIn(0f, .5f)
}
