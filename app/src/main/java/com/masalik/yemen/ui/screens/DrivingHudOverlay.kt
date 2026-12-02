package com.masalik.yemen.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.math.pow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masalik.yemen.game.AutomaticShifterState
import com.masalik.yemen.game.CameraMode
import com.masalik.yemen.game.HeadlightBeamMode
import com.masalik.yemen.game.HudWidgetId
import com.masalik.yemen.game.HudElementId
import com.masalik.yemen.game.PhotoColorFilter
import com.masalik.yemen.game.SabirRoad
import com.masalik.yemen.game.StreetNavigation
import com.masalik.yemen.game.MapPoint
import com.masalik.yemen.game.RoadSplineNetwork
import com.masalik.yemen.game.TimeOfDayPreset
import com.masalik.yemen.game.TrafficSignalPhase
import com.masalik.yemen.game.VehicleTelemetry
import com.masalik.yemen.game.WeatherPreset
import com.masalik.yemen.ui.ActiveModal
import com.masalik.yemen.ui.MasalikGameViewModel
import com.masalik.yemen.ui.MasalikUiState
import com.masalik.yemen.ui.components.RealisticDashboardCluster
import com.masalik.yemen.ui.components.SteeringControlWidget
import com.masalik.yemen.ui.theme.ChakraPetchFontFamily
import com.masalik.yemen.ui.theme.JetBrainsMonoFontFamily
import com.masalik.yemen.ui.theme.MasalikAmber
import com.masalik.yemen.ui.theme.MasalikAmberSoft
import com.masalik.yemen.ui.theme.MasalikBorder
import com.masalik.yemen.ui.theme.MasalikCrimson
import com.masalik.yemen.ui.theme.MasalikEmerald
import com.masalik.yemen.ui.theme.MasalikIvory
import com.masalik.yemen.ui.theme.MasalikMuted
import com.masalik.yemen.ui.theme.MasalikObsidian
import com.masalik.yemen.ui.theme.MasalikSky
import com.masalik.yemen.ui.theme.MasalikSlate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun DrivingHudOverlay(
    state: MasalikUiState,
    vm: MasalikGameViewModel,
    onCaptureScreenshot: () -> Unit = {}
) {
    val t = state.telemetry
    val hud = state.saveState.hudSettings
    val gpsTarget = if (state.activeMission != null) MapPoint(state.objectiveM, state.objectiveLane)
        else state.destination?.point
    val route = remember((t.distanceAlongRoadM / 4f).toInt(), (t.lateralOffsetM / 2f).toInt(),
        gpsTarget, state.deliveryActive) {
        gpsTarget?.let { StreetNavigation.route(MapPoint(t.distanceAlongRoadM, t.lateralOffsetM), it,
            state.deliveryActive) }.orEmpty()
    }
    fun show(id: HudElementId) = hud.shows(id)
    val haptics = LocalHapticFeedback.current
    var visibilityEditorOpen by remember { mutableStateOf(false) }
    var fullDashboard by remember { mutableStateOf(false) }
    var toolsDrawerOpen by remember { mutableStateOf(false) }
    var cameraPickerOpen by remember { mutableStateOf(false) }
    var minimapExpanded by remember { mutableStateOf(false) }
    var gasLevel by remember { mutableFloatStateOf(0f) }
    var clutchLevel by remember { mutableFloatStateOf(0f) }
    var brakeLevel by remember { mutableFloatStateOf(0f) }
    var handbrakeOn by remember { mutableStateOf(false) }

    LaunchedEffect(hud.hiddenHudElements,state.cleanCinematicHud,visibilityEditorOpen) {
        if (visibilityEditorOpen || state.cleanCinematicHud || !show(HudElementId.GAS)) gasLevel=0f
        if (visibilityEditorOpen || state.cleanCinematicHud || !show(HudElementId.BRAKE)) brakeLevel=0f
        if (visibilityEditorOpen || state.cleanCinematicHud || !show(HudElementId.CLUTCH)) clutchLevel=0f
        if (!show(HudElementId.CAMERA)) cameraPickerOpen=false
        if (!show(HudElementId.TOOLS)) toolsDrawerOpen=false
        if (!show(HudElementId.DASHBOARD)) fullDashboard=false
    }
    LaunchedEffect(t.handbrake) { handbrakeOn=t.handbrake }
    if(visibilityEditorOpen) {
        HudVisibilityDialog(hud= hud,onUpdate={ vm.updateHudSettings(it) },
            onClose={ visibilityEditorOpen=false },
            onHideAllTemporarily={ visibilityEditorOpen=false; vm.toggleCleanHud() })
    }

    val filterOverlayColor = when (state.photoFilter) {
        PhotoColorFilter.NATURAL -> Color.Transparent
        PhotoColorFilter.GOLDEN_HOUR -> Color(0x28F59E0B)
        PhotoColorFilter.WARM_COPPER -> Color(0x28C87236)
        PhotoColorFilter.HIGHLAND_MIST -> Color(0x2694A3B8)
        PhotoColorFilter.MONOCHROME -> Color(0x42111827)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Live 360° Touch-Drag Orbit Surface for Cinematic Third-Person Orbit View (sits behind HUD buttons & pedals)
        if ((state.cameraMode == CameraMode.CINEMATIC_ORBIT || state.cameraMode == CameraMode.FREE_PHOTO) &&
            state.activeModal == ActiveModal.DRIVING
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(state.cameraMode) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var lastX = down.position.x
                            var lastY = down.position.y
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id }
                                if (c == null || !c.pressed) break
                                if (!c.isConsumed) {
                                    val dx = c.position.x - lastX
                                    val dy = c.position.y - lastY
                                    lastX = c.position.x
                                    lastY = c.position.y
                                    if (state.cameraMode == CameraMode.CINEMATIC_ORBIT) {
                                        vm.orbitDrivingCamera(dx * 0.0085f, dy * 0.0055f)
                                    } else {
                                        vm.orbitShowroom(dx * 0.009f)
                                    }
                                    c.consume()
                                }
                            }
                        }
                    }
            )
        }

        // Speed Radar (ساهر) Strobe White Camera Flash Overlay
        if (!state.cleanCinematicHud && show(HudElementId.SPEED_RADAR) && state.radarFlashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = (state.radarFlashAlpha * 0.85f).coerceIn(0f, 0.85f)))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(filterOverlayColor)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Photo mode minimal UI
            if (state.activeModal == ActiveModal.PHOTO) {
                PhotoModeOverlay(
                    state = state,
                    onOrbit = { vm.orbitShowroom(it) },
                    onFilter = { vm.setPhotoFilter(it) },
                    onFov = { vm.setPhotoFov(it) },
                    onCaptureScreenshot = onCaptureScreenshot,
                    onClose = { vm.setModal(ActiveModal.DRIVING) }
                )
                return@Box
            }

        // Clean Cinematic Mode Toggle Button
        if (state.cleanCinematicHud) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MasalikObsidian.copy(alpha = 0.76f))
                    .border(1.2.dp, MasalikAmber, CircleShape)
                    .clickable { vm.toggleCleanHud() }
                    .testTag("restore_hud_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Visibility, contentDescription = "إظهار لوحة القيادة", tint = MasalikAmber)
            }
            return@Box
        }

        // ==================== TOP BAR ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Top Right (RTL Start): Pause, Camera, Quick Day/Night, Headlights, Wheel Style, Map, Tools
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudIconPill(Icons.Default.Pause, "إيقاف مؤقت", "hud_pause_button") { vm.setModal(ActiveModal.PAUSE) }
                    if (show(HudElementId.CAMERA)) HudTextPill(state.cameraMode.labelAr, Icons.Default.CameraAlt, "hud_camera_button") { cameraPickerOpen = !cameraPickerOpen }

                    // Optional shortcuts live in the drawer so the road stays visible.
                    val timeIcon = when (state.activeTimePhase) {
                        TimeOfDayPreset.NIGHT -> Icons.Default.NightsStay
                        TimeOfDayPreset.SUNSET, TimeOfDayPreset.DAWN, TimeOfDayPreset.SUNRISE -> Icons.Default.WbTwilight
                        else -> Icons.Default.WbSunny
                    }
                    if (toolsDrawerOpen && show(HudElementId.CLOCK)) HudTextPill(
                        label = state.activeTimePhase.labelAr,
                        icon = timeIcon,
                        tag = "hud_day_night_button",
                        accentTint = if (state.activeTimePhase == TimeOfDayPreset.NIGHT) MasalikSky else MasalikAmber
                    ) { vm.cycleQuickDayNight() }

                    // 1-Tap 3-Stage Headlights Pill (OFF -> LOW -> HIGH LED)
                    val beamTint = when (t.headlightBeamMode) {
                        HeadlightBeamMode.HIGH_BEAM -> MasalikSky
                        HeadlightBeamMode.LOW_BEAM -> MasalikAmber
                        HeadlightBeamMode.OFF -> MasalikMuted
                    }
                    if (show(HudElementId.HEADLIGHTS)) HudIconPill(
                        icon = Icons.Default.Highlight,
                        desc = "المصابيح الأمامية: ${t.headlightBeamMode.labelAr}",
                        tag = "hud_headlights_button",
                        active = t.headlightBeamMode != HeadlightBeamMode.OFF,
                        activeColor = beamTint
                    ) { vm.toggleHeadlights() }

                    // 1-Tap Steering Style Switcher Pill (Gulf / European / JDM / Classic)
                    if (toolsDrawerOpen) HudTextPill(
                        label = hud.smartWheel.wheelStyle.shortLabelAr,
                        icon = Icons.Default.DirectionsCar,
                        tag = "hud_wheel_style_button"
                    ) { vm.cycleSteeringWheelStyle() }

                    if (show(HudElementId.AUTO_DRIVE)) HudIconPill(Icons.Default.Autorenew, if (state.autoDriveStatus != null) "إيقاف السائق الآلي" else "تشغيل السائق الآلي",
                        "hud_autodrive_button", active = state.autoDriveStatus != null, activeColor = MasalikEmerald) {
                        vm.toggleAutoDrive()
                    }
                    if (show(HudElementId.WORLD_MAP)) HudIconPill(Icons.Default.Map, "خريطة اليمن", "hud_map_button") { vm.setModal(ActiveModal.WORLD_MAP) }
                    if (show(HudElementId.TOOLS)) HudIconPill(Icons.Default.Tune, "أدوات المركبة", "hud_tools_button", active = toolsDrawerOpen) { toolsDrawerOpen = !toolsDrawerOpen }
                    HudIconPill(Icons.Default.Visibility, "تخصيص شاشة القيادة", "hud_visibility_button") {
                        vm.clearHudMomentaryInputs()
                        visibilityEditorOpen=true
                    }
                }

                // Active Mission Progress Card
                if (show(HudElementId.MISSION_INFO)) state.activeMission?.let { mission ->
                    val progress = state.missionFraction
                    val remainingM = remember(route) { StreetNavigation.distanceMetres(route).roundToInt() }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MasalikObsidian.copy(alpha = 0.85f))
                            .border(1.dp, MasalikAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .width(240.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(mission.titleAr, color = MasalikAmberSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(if (mission.hasAiRival) "${state.missionTimeRemainingSec}ث" else "${(state.missionFraction * 100).toInt()}%", color = MasalikSky, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (show(HudElementId.MISSION_ACTION)) state.missionAction?.let { ToolChip(it, true) { vm.operateMissionEquipment() } }
                        Text(state.objectiveAr, color = MasalikIvory, fontSize = 11.sp)
                        state.routeViaTerraces?.let { terraces ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ToolChip(if (state.objectiveM < SabirRoad.start) "شارع السوق" else "المدرجات", terraces) { vm.chooseSabirRoute(true) }
                                ToolChip("الرئيسي", !terraces) { vm.chooseSabirRoute(false) }
                            }
                        }
                        if (mission.cargoRequiredPct > 0 && t.jobPayloadKg > 0f) {
                            Text("${t.jobPayloadKg.roundToInt()} كجم على متن المركبة", color = MasalikIvory, fontSize = 10.sp)
                        }
                        if (state.showCargoWarning) {
                            Text("خفّف السرعة قبل المنعطفات وافرمل تدريجيًا", color = MasalikAmberSoft, fontSize = 10.sp)
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).height(4.dp).clip(RoundedCornerShape(4.dp)),
                            color = MasalikAmber,
                            trackColor = MasalikBorder
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (route.isEmpty()) "المسار مغلق" else "عبر الطريق · ${remainingM} م", color = MasalikIvory, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
                            if (mission.hasAiRival) {
                                Text("المركز: #${t.playerRaceRank}", color = MasalikEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            } else if (mission.cargoRequiredPct > 0) {
                                val cargoColor = if (state.missionCondition < mission.cargoRequiredPct + 10) {
                                    MasalikAmber
                                } else MasalikEmerald
                                Text("سلامة الحمولة: ${state.missionCondition.roundToInt()}%", color = cargoColor, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (!show(HudElementId.MISSION_INFO) && show(HudElementId.MISSION_ACTION)) {
                    state.missionAction?.let { ToolChip(it,true) { vm.operateMissionEquipment() } }
                }
            }

            // Top Center: Region, Live 24h Clock, Altitude, Traffic Signal & Service Prompts
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (listOf(HudElementId.REGION,HudElementId.CLOCK,HudElementId.ALTITUDE,HudElementId.FPS).any { show(it) }) Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MasalikObsidian.copy(alpha = 0.84f))
                        .border(1.dp, MasalikBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (show(HudElementId.REGION)) Text(t.regionNameAr, color = MasalikIvory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (show(HudElementId.CLOCK)) Text(state.displayClockStr, color = MasalikAmberSoft, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (show(HudElementId.ALTITUDE)) Text("${t.altitudeM.roundToInt()}م", color = MasalikSky, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
                    if (show(HudElementId.FPS)) Text("${state.fps} FPS", color = MasalikEmerald, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
                }

                if (show(HudElementId.AUTO_STATUS)) state.autoDriveStatus?.let { driver ->
                    ToolChip("السائق الآلي · ${driver.labelAr}", true) { vm.toggleAutoDrive() }
                }
                if (show(HudElementId.TERRAIN) && !com.masalik.yemen.game.TerrainDriving.isOnRoad(t.distanceAlongRoadM,t.lateralOffsetM)) {
                    Text("قيادة حرة خارج الطريق · ${t.surface.labelAr}", color=MasalikAmberSoft,
                        fontSize=11.sp, fontWeight=FontWeight.Bold)
                }

                // Live Traffic Signal & Pedestrian Crosswalk Alert
                if (show(HudElementId.TRAFFIC_SIGNAL)) state.nearbySignal?.let { sig ->
                    val sigColor = when (sig.phase) {
                        TrafficSignalPhase.RED -> MasalikCrimson
                        TrafficSignalPhase.YELLOW -> MasalikAmber
                        TrafficSignalPhase.GREEN -> MasalikEmerald
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MasalikObsidian.copy(alpha = 0.90f))
                            .border(1.5.dp, sigColor, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(Modifier.size(11.dp).clip(CircleShape).background(sigColor))
                        Text(
                            "${sig.nameAr} (${sig.distanceAheadM.roundToInt()}م) · ${sig.phase.labelAr} (${sig.secondsRemaining}ث)",
                            color = MasalikIvory,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (sig.pedestriansCrossing) {
                            Text("عبور مشاة!", color = MasalikAmber, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                // Speed Radar (رادار ساهر) Upcoming Speed Limit Sign Alert
                if (show(HudElementId.SPEED_RADAR)) state.nearbyRadar?.let { rad ->
                    val overspeed = t.speedKmh > rad.speedLimitKmh + 4f
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MasalikObsidian.copy(alpha = 0.92f))
                            .border(1.5.dp, if (overspeed) MasalikCrimson else MasalikAmber, RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(3.dp, MasalikCrimson, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${rad.speedLimitKmh}",
                                color = Color.Black,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            "${rad.nameAr} (${rad.distanceAheadM.roundToInt()}م) ${if (overspeed) "· خفف السرعة!" else "· رصد آلي"}",
                            color = if (overspeed) MasalikCrimson else MasalikAmberSoft,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                // Red-light traffic violation warning
                if (show(HudElementId.WARNINGS)) t.trafficViolationWarningAr?.let { warn ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MasalikCrimson.copy(alpha = 0.92f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(warn, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Service Station Nearby Action Prompt
                if (show(HudElementId.SERVICE) && t.nearServiceStation != null) {
                    val actionLabel = when (t.nearServiceStation) {
                        "fuel" -> "تعبئة وقود مجانية — ${t.nearServiceStationNameAr}"
                        "workshop" -> "إصلاح وصيانة فورية — ${t.nearServiceStationNameAr}"
                        else -> "غسيل وتلميع المركبة — ${t.nearServiceStationNameAr}"
                    }
                    Button(
                        onClick = { vm.serviceAction(t.nearServiceStation) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MasalikEmerald, contentColor = MasalikObsidian),
                        modifier = Modifier.height(34.dp).testTag("service_station_action")
                    ) {
                        Icon(
                            if (t.nearServiceStation == "fuel") Icons.Default.LocalGasStation else Icons.Default.Build,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(actionLabel, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            // Top Left (RTL End): Expandable GPS Minimap
            if (show(HudElementId.MINIMAP)) {
                GpsMinimapCard(
                    distanceM = t.distanceAlongRoadM, lateral = t.lateralOffsetM, heading = t.headingRad,
                    loading = state.deliveryActive,
                    target = gpsTarget, route = route,
                    expanded = minimapExpanded,
                    onToggleExpand = { minimapExpanded = !minimapExpanded }
                )
            }
        }

        // ==================== EXPANDABLE VEHICLE & COCKPIT TOOLS DRAWER ====================
        if (toolsDrawerOpen && show(HudElementId.TOOLS)) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MasalikObsidian.copy(alpha = 0.94f))
                    .border(1.dp, MasalikAmber.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("أنظمة المركبة والمقصورة", color = MasalikAmberSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("السائق الآلي", state.autoDriveStatus != null) { vm.toggleAutoDrive() }
                    ToolChip(state.autoDriveStyle.labelAr, false) { vm.cycleAutoDriveStyle() }
                    if (state.activeMission == null) {
                        var choosing by remember { mutableStateOf(false) }
                        Box {
                            ToolChip(state.destination?.label ?: "الوجهة", false) { choosing=true }
                            androidx.compose.material3.DropdownMenu(expanded=choosing,onDismissRequest={ choosing=false }) {
                                for (destination in com.masalik.yemen.game.DriveDestinations.all)
                                    androidx.compose.material3.DropdownMenuItem(text={Text(destination.label)}, onClick={
                                        vm.selectDestination(destination); choosing=false
                                    })
                                androidx.compose.material3.DropdownMenuItem(text={Text("دون وجهة")},onClick={vm.selectDestination(null); choosing=false})
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudIconPill(Icons.Default.Radio, "الراديو اليمني", "hud_radio_button", active = state.saveState.radioSettings.isPlaying) { vm.toggleRadioOpen() }
                    HudIconPill(Icons.Default.SlowMotionVideo, "إعادة سينمائية 20ث", "hud_replay_button") { vm.enterReplayMode() }
                    HudIconPill(Icons.Default.PhotoCamera, "وضع التصوير", "hud_photo_button") { vm.setModal(ActiveModal.PHOTO) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("مصابيح: ${t.headlightBeamMode.labelAr}", t.headlightsOn) { vm.toggleHeadlights() }
                    ToolChip("المسّاحات · ${t.wiperMode.labelAr}", t.wipersOn) { vm.toggleWipers() }
                    ToolChip("إشارة يمين", t.rightIndicatorOn) { vm.toggleRightIndicator() }
                    ToolChip("إشارة يسار", t.leftIndicatorOn) { vm.toggleLeftIndicator() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("فلشر الانتظار", t.leftIndicatorOn && t.rightIndicatorOn) { vm.toggleHazards() }
                    val mixer = state.saveState.audioMixer
                    ToolChip(if (mixer.cabinWindowOpen) "إغلاق النافذة" else "فتح النافذة", mixer.cabinWindowOpen) {
                        vm.updateAudioMixer(mixer.copy(cabinWindowOpen = !mixer.cabinWindowOpen))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("مقود: ${hud.smartWheel.seatSide.shortLabelAr}", true) { vm.toggleDriverSeatSide() }
                    ToolChip("طراز: ${hud.smartWheel.wheelStyle.shortLabelAr}", true) { vm.cycleSteeringWheelStyle() }
                    ToolChip("مرآة خلفية", hud.rearMirrorEnabled) { vm.toggleRearMirror() }
                    ToolChip("الوقت: ${state.activeTimePhase.labelAr}", false) { vm.cycleQuickDayNight() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("دفع ${t.drivetrainMode.label}", true) { vm.cycleDrivetrain() }
                    ToolChip("قفل دفرنس", t.diffLockActive) { vm.toggleDiffLock() }
                    ToolChip("مثبّت سرعة", t.cruiseControlEnabled) { vm.toggleCruiseControl() }
                    ToolChip("المحرك", t.engineRunning) { vm.toggleEngine() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (t.cruiseControlEnabled) {
                        ToolChip("−٥", false) { vm.adjustCruiseSpeed(-5) }
                        Text("${t.cruiseTargetKmh.toInt()} كم/س", color = MasalikAmberSoft,
                            modifier = Modifier.align(Alignment.CenterVertically), fontSize = 12.sp)
                        ToolChip("+٥", false) { vm.adjustCruiseSpeed(5) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("ABS", t.assists.absEnabled) { vm.toggleAssist("abs") }
                    ToolChip("TCS", t.assists.tcsEnabled) { vm.toggleAssist("tcs") }
                    ToolChip("ESC", t.assists.escEnabled) { vm.toggleAssist("esc") }
                    ToolChip("HDC", t.assists.hdcEnabled) { vm.toggleAssist("hdc") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolChip("إعادة للطريق", false) { vm.recoverVehicleOnRoad() }
                    ToolChip("قير ${if (t.transmissionMode == "auto") "تلقائي" else "يدوي"}", t.transmissionMode == "manual") { vm.toggleTransmissionMode() }
                    ToolChip("الطقس: ${state.saveState.weather.labelAr}", false) {
                        val all = WeatherPreset.entries
                        vm.setWeather(all[(all.indexOf(state.saveState.weather) + 1) % all.size])
                    }
                }
            }
        }

        // ==================== DEDICATED CAMERA TOGGLE & VIEW SWITCHER ====================
        if (cameraPickerOpen && show(HudElementId.CAMERA)) CameraViewSwitcherPanel(
            currentMode = state.cameraMode,
            expanded = cameraPickerOpen,
            onQuickToggle = {
                if (hud.smartWheel.hapticFeedback) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                vm.toggleImmersiveCameraView()
            },
            onToggleExpand = { cameraPickerOpen = !cameraPickerOpen },
            onSelectMode = { mode ->
                if (hud.smartWheel.hapticFeedback) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                vm.setCameraMode(mode)
                cameraPickerOpen = false
            },
            onResetOrbit = { vm.resetDrivingOrbitCamera() },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(bottom = 44.dp)
        )

        // ==================== BOTTOM DRIVING CONTROLS ====================
        val steerWidget = hud.widgets[HudWidgetId.STEERING]
        val pedalWidget = hud.widgets[HudWidgetId.PEDALS]
        val steerAlignment = if (hud.mirrorControls) Alignment.BottomStart else Alignment.BottomEnd
        val pedalAlignment = if (hud.mirrorControls) Alignment.BottomEnd else Alignment.BottomStart

        // Steering Group (Physically Left by default; swaps when mirrored)
        Row(
            modifier = Modifier.align(steerAlignment),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Tactile Horn Button
            if (show(HudElementId.HORN)) Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MasalikObsidian.copy(alpha = 0.85f))
                    .border(1.5.dp, MasalikAmber.copy(alpha = 0.72f), CircleShape)
                    .testTag("horn_button")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            vm.setHornActive(true)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id }
                                if (c == null || !c.pressed) { vm.setHornActive(false); break }
                                c.consume()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Campaign, contentDescription = "البوق", tint = MasalikAmber, modifier = Modifier.size(22.dp))
            }

            if (show(HudElementId.STEERING)) SteeringControlWidget(
                controlMode = hud.controlMode,
                settings = hud.smartWheel,
                currentWheelDeg = t.steeringWheelAngleDeg,
                speedKmh = t.speedKmh,
                scale = (steerWidget?.scale ?: hud.buttonScale) * if (state.cameraMode.isCabinView) 0.78f else 1f,
                opacity = steerWidget?.opacity ?: hud.hudOpacity,
                onSteerChanged = { vm.inputSteerNorm = it },
                onCalibrateGyro = { vm.gyroController.calibrateCenter() },
                onShiftUp = { vm.manualGearUp() },
                onShiftDown = { vm.manualGearDown() },
                showPaddles = show(HudElementId.SHIFTER)
            )
        }

        // Compact by default so the road remains visible on short landscape screens.
        if (show(HudElementId.DASHBOARD)) {
        if (fullDashboard && !state.cameraMode.isCabinView) {
            RealisticDashboardCluster(telemetry = t,
                modifier = Modifier.align(Alignment.BottomCenter).clickable { fullDashboard = false })
        } else {
            Column(modifier = Modifier.align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(12.dp)).background(MasalikObsidian.copy(alpha = 0.82f))
                .clickable { if (!state.cameraMode.isCabinView) fullDashboard = true }
                .padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${kotlin.math.abs(t.speedKmh).toInt()} كم/س", color = MasalikIvory,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${t.rpm.toInt()} RPM · ${t.fuelLiters.toInt()} L", color = MasalikMuted, fontSize = 10.sp)
                if (t.coolantTempC > 106f || t.brakeEffectiveness < .95f) {
                    Text(if (t.coolantTempC > 106f) "حرارة المحرك ${t.coolantTempC.toInt()}°"
                        else "حرارة الفرامل ${t.brakeTempC.toInt()}°", color = MasalikAmber, fontSize = 10.sp)
                }
                if (!state.cameraMode.isCabinView) Text("اضغط للعدادات", color = MasalikAmber, fontSize = 9.sp)
            }
        }
        }

        // Pedals & Shifter Group (Physically Right by default; swaps when mirrored)
        Row(
            modifier = Modifier
                .align(pedalAlignment)
                .alpha(pedalWidget?.opacity ?: hud.hudOpacity),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val pedalScale = (pedalWidget?.scale ?: hud.buttonScale).coerceIn(0.85f, 1.3f)

            // Progressive Analog Gas Pedal
            if (show(HudElementId.GAS)) AnalogAluminumPedal(
                titleAr = "بنزين",
                codeEn = "GAS",
                level = gasLevel,
                accentColor = MasalikEmerald,
                width = (62f * pedalScale).dp,
                height = (118f * pedalScale).dp,
                tag = "gas_pedal",
                hapticEnabled = hud.smartWheel.hapticFeedback,
                exponent = hud.pedalExponent,
                onLevelChanged = { lv ->
                    if (lv > 0f && gasLevel == 0f && hud.smartWheel.hapticFeedback) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    gasLevel = lv
                    vm.inputThrottle = lv
                }
            )

            if (show(HudElementId.CLUTCH) && t.transmissionMode == "manual") {
                AnalogAluminumPedal("كلتش", "CLUTCH", clutchLevel, MasalikSky,
                    (46f * pedalScale).dp, (88f * pedalScale).dp, "clutch_pedal", hud.smartWheel.hapticFeedback) {
                    clutchLevel = it
                    vm.inputClutch = it
                }
            }

            // Progressive Analog Brake Pedal
            if (show(HudElementId.BRAKE)) AnalogAluminumPedal(
                titleAr = "فرامل",
                codeEn = "BRAKE",
                level = brakeLevel,
                accentColor = MasalikCrimson,
                width = (58f * pedalScale).dp,
                height = (88f * pedalScale).dp,
                tag = "brake_pedal",
                hapticEnabled = hud.smartWheel.hapticFeedback,
                exponent = hud.pedalExponent,
                onLevelChanged = { lv ->
                    if (lv > 0f && brakeLevel == 0f && hud.smartWheel.hapticFeedback) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    brakeLevel = lv
                    vm.inputBrake = lv
                }
            )

            // P/R/N/D Shifter + Handbrake column
            if (show(HudElementId.SHIFTER) || show(HudElementId.HANDBRAKE)) Column(verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (show(HudElementId.SHIFTER)) {
                if (t.transmissionMode == "auto") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        AutomaticShifterState.entries.forEach { st ->
                            val selected = t.autoShifter == st
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) MasalikAmber else MasalikObsidian.copy(alpha = 0.86f))
                                    .border(1.dp, if (selected) MasalikAmberSoft else MasalikBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (hud.smartWheel.hapticFeedback) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.setShifter(st)
                                    }
                                    .testTag("shifter_${st.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(st.label, color = if (selected) MasalikObsidian else MasalikIvory, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ToolChip("غيار +", false) { vm.manualGearUp() }
                        ToolChip("غيار −", false) { vm.manualGearDown() }
                    }
                }
                }

                if (show(HudElementId.HANDBRAKE)) Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (handbrakeOn) MasalikCrimson else MasalikObsidian.copy(alpha = 0.86f))
                        .border(1.5.dp, if (handbrakeOn) Color.White else MasalikCrimson.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                        .clickable {
                            handbrakeOn = !handbrakeOn
                            vm.inputHandbrake = handbrakeOn
                            if (hud.smartWheel.hapticFeedback) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("handbrake_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (handbrakeOn) "جلنط (مفعّل)" else "جلنط اليد (P)", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Mission Completion / Dialogue Banner
        if (show(HudElementId.MISSION_BANNER)) state.missionBannerAr?.let { msg ->
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MasalikObsidian.copy(alpha = 0.94f))
                    .border(1.5.dp, MasalikAmber, RoundedCornerShape(14.dp))
                    .clickable { vm.dismissMissionBanner() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = MasalikAmber)
                Text(msg, color = MasalikIvory, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Pause Overlay
        if (state.activeModal == ActiveModal.PAUSE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MasalikObsidian.copy(alpha = 0.84f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(340.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MasalikSlate)
                        .border(1.dp, MasalikAmber.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.activeMission != null) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        ToolChip("إعادة من آخر محطة", false) { vm.restartSegment() }
                        ToolChip("إلغاء المهمة", false) { vm.cancelMission() }
                    }
                    Text("إيقاف مؤقت — سيارتي", color = MasalikAmberSoft, fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Button(
                        onClick = { vm.setModal(ActiveModal.DRIVING) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("resume_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MasalikAmber, contentColor = MasalikObsidian),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("استئناف القيادة", fontWeight = FontWeight.Black)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PauseActionChip("خريطة اليمن", Icons.Default.Map, Modifier.weight(1f)) { vm.setModal(ActiveModal.WORLD_MAP) }
                        PauseActionChip("الكراج 3D", Icons.Default.DirectionsCar, Modifier.weight(1f)) { vm.setModal(ActiveModal.GARAGE) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PauseActionChip("المهمات", Icons.Default.Flag, Modifier.weight(1f)) { vm.setModal(ActiveModal.MISSIONS) }
                        PauseActionChip("التحكم", Icons.Default.Tune, Modifier.weight(1f)) { vm.setModal(ActiveModal.CONTROL_STUDIO) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PauseActionChip("إعادة 20ث", Icons.Default.SlowMotionVideo, Modifier.weight(1f)) { vm.enterReplayMode() }
                        PauseActionChip("الإعدادات", Icons.Default.Settings, Modifier.weight(1f)) { vm.setModal(ActiveModal.SETTINGS) }
                        PauseActionChip("الرئيسية", Icons.Default.Home, Modifier.weight(1f)) { vm.setModal(ActiveModal.MENU) }
                    }
                }
            }
        }
        }
    }
}

/**
 * Progressive CNC-Aluminum Gas/Brake Pedal:
 * Touching and sliding upward modulates pedal pressure smoothly from 30% to 100%,
 * giving realistic city-cruising modulation as well as full-throttle highway launches.
 */
@Composable
private fun AnalogAluminumPedal(
    titleAr: String,
    codeEn: String,
    level: Float,
    accentColor: Color,
    width: Dp,
    height: Dp,
    tag: String,
    hapticEnabled: Boolean,
    exponent: Float = 1f,
    onLevelChanged: (Float) -> Unit
) {
    val active = level > 0.01f
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xE81C2434), Color(0xF00B101A))
                )
            )
            .border(
                width = if (active) 2.2.dp else 1.5.dp,
                color = if (active) accentColor else accentColor.copy(alpha = 0.65f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag(tag)
            .pointerInput(hapticEnabled, exponent) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun calcLevel(yPx: Float): Float {
                        val fracFromBottom = (1f - (yPx / size.height.coerceAtLeast(1))).coerceIn(0f, 1f)
                        return .035f + .965f * fracFromBottom.pow(exponent.coerceIn(.65f, 2f))
                    }
                    try {
                    onLevelChanged(calcLevel(down.position.y))
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) {
                            onLevelChanged(0f)
                            break
                        }
                        onLevelChanged(calcLevel(c.position.y))
                        c.consume()
                    }
                    } finally { onLevelChanged(0f) }
                }
            }
    ) {
        // Live upward pressure glow fill bar
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(level.coerceIn(0.15f, 1f))
                    .background(
                        Brush.verticalGradient(
                            listOf(accentColor.copy(alpha = 0.78f), accentColor.copy(alpha = 0.36f))
                        )
                    )
            )
        }

        // Machined aluminum anti-slip traction grooves
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grooves = 5
            for (i in 1..grooves) {
                val y = size.height * (0.16f + i * 0.13f)
                drawLine(
                    color = if (active) Color(0x55FFFFFF) else Color(0x30CBD5E1),
                    start = Offset(size.width * 0.22f, y),
                    end = Offset(size.width * 0.78f, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = titleAr,
                color = if (active) Color.White else accentColor,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp
            )
            Text(
                text = if (active) "${(level * 100).roundToInt()}%" else codeEn,
                color = if (active) Color.White else MasalikMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}



@Composable
private fun PhotoModeOverlay(
    state: MasalikUiState,
    onOrbit: (Float) -> Unit,
    onFilter: (PhotoColorFilter) -> Unit,
    onFov: (Float) -> Unit,
    onCaptureScreenshot: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var lastX = down.position.x
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        val dx = c.position.x - lastX
                        lastX = c.position.x
                        onOrbit(dx * 0.01f)
                        c.consume()
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(18.dp))
                .background(MasalikObsidian.copy(alpha = 0.88f))
                .border(1.dp, MasalikAmber.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("وضع التصوير 360°", color = MasalikAmberSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            PhotoColorFilter.entries.forEach { f ->
                ToolChip(f.labelAr, state.photoFilter == f) { onFilter(f) }
            }
            Text("عدسة ${state.photoFovDeg.roundToInt()}°", color = MasalikSky, fontSize = 11.sp)
            Slider(
                value = state.photoFovDeg,
                onValueChange = onFov,
                valueRange = 34f..78f,
                modifier = Modifier.width(100.dp),
                colors = SliderDefaults.colors(thumbColor = MasalikAmber, activeTrackColor = MasalikAmber)
            )
            ToolChip("حفظ HD", true, onCaptureScreenshot)
            ToolChip("عودة", false, onClose)
        }
    }
}

@Composable
private fun GpsMinimapCard(distanceM: Float, lateral: Float, heading: Float, target: MapPoint?, route: List<MapPoint>, loading: Boolean, expanded: Boolean, onToggleExpand: () -> Unit) {
    val sizeDp = if (expanded) 160.dp else 98.dp
    Column(
        modifier = Modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(16.dp))
            .background(MasalikObsidian.copy(alpha = 0.85f))
            .border(1.5.dp, MasalikAmber.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable(onClick = onToggleExpand)
            .padding(6.dp)
            .testTag("gps_minimap")
    ) {
        Text(
            "GPS · ${"%.1f".format(distanceM / 1000f)} كم",
            color = MasalikAmberSoft,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
        // Fill only the space under the GPS label (weight), so the route no longer draws over the text.
        Canvas(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val w = size.width
            val h = size.height
            val centerSample = RoadSplineNetwork.sampleAt(distanceM)
            val scale = if (expanded) 0.22f else 0.34f
            val path = Path()
            var first = true
            var d = (distanceM - 160f).coerceAtLeast(0f)
            val maxD = (distanceM + 260f).coerceAtMost(RoadSplineNetwork.TOTAL_ROAD_LENGTH_M)
            while (d <= maxD) {
                val s = RoadSplineNetwork.sampleAt(d)
                val px = w * 0.5f + (s.x - centerSample.x) * scale
                val py = h * 0.65f - (s.z - centerSample.z) * scale
                if (first) { path.moveTo(px, py); first = false } else path.lineTo(px, py)
                d += 5f
            }
            drawPath(path, color = MasalikAmber, style = Stroke(width = 4f))
            fun point(d: Float, l: Float): Offset {
                val s = RoadSplineNetwork.sampleAt(d)
                return Offset(w*.5f + (s.x+s.rightX*l-centerSample.x)*scale,
                    h*.65f - (s.z+s.rightZ*l-centerSample.z)*scale)
            }
            fun segment(a: MapPoint, b: MapPoint, color: Color, width: Float) {
                val lo = distanceM-270f
                val hi = distanceM+270f
                if (minOf(a.d,b.d)>hi || maxOf(a.d,b.d)<lo) return
                if (a.d == b.d) { drawLine(color,point(a.d,a.l),point(b.d,b.l),width); return }
                val begin = a.d.coerceIn(lo,hi)
                val end = b.d.coerceIn(lo,hi)
                val count = (kotlin.math.abs(end-begin)/5).toInt()+1
                fun sample(d: Float) = point(d, a.l+(b.l-a.l)*(d-a.d)/(b.d-a.d))
                var last = sample(begin)
                for (i in 1..count) {
                    val next = sample(begin+(end-begin)*i/count)
                    drawLine(color,last,next,width)
                    last = next
                }
            }
            for (street in StreetNavigation.streets) if (street.a.l != 0f || street.b.l != 0f)
                segment(street.a,street.b,MasalikMuted,2f)
            if (loading && kotlin.math.abs(distanceM-com.masalik.yemen.game.MarketDelivery.distance)<270f)
                drawCircle(MasalikCrimson,4f,point(com.masalik.yemen.game.MarketDelivery.distance,com.masalik.yemen.game.MarketDelivery.lane))
            route.zipWithNext { a,b -> segment(a,b,MasalikEmerald,3f) }
            target?.let { drawCircle(MasalikAmber,4f,point(it.d,it.l)) }
            val here = point(distanceM,lateral)
            drawCircle(MasalikSky,4f,here)
            drawLine(MasalikIvory,here,here+Offset(kotlin.math.sin(heading)*10f,-kotlin.math.cos(heading)*10f),2.5f)
        }
    }
}

@Composable
private fun HudIconPill(
    icon: ImageVector,
    desc: String,
    tag: String,
    active: Boolean = false,
    activeColor: Color = MasalikAmber,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (active) activeColor else MasalikObsidian.copy(alpha = 0.84f))
            .border(1.dp, if (active) Color.White.copy(alpha = 0.7f) else MasalikBorder, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = if (active) MasalikObsidian else MasalikIvory, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun HudTextPill(
    label: String,
    icon: ImageVector,
    tag: String,
    accentTint: Color = MasalikAmber,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MasalikObsidian.copy(alpha = 0.84f))
            .border(1.dp, MasalikBorder, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = accentTint, modifier = Modifier.size(15.dp))
        Text(label, color = MasalikIvory, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ToolChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) MasalikAmber else MasalikSlate)
            .border(1.dp, if (active) MasalikAmberSoft else MasalikBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (active) MasalikObsidian else MasalikIvory, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CameraViewSwitcherPanel(
    currentMode: CameraMode,
    expanded: Boolean,
    onQuickToggle: () -> Unit,
    onToggleExpand: () -> Unit,
    onSelectMode: (CameraMode) -> Unit,
    onResetOrbit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeIcon = when (currentMode) {
        CameraMode.CINEMATIC_ORBIT, CameraMode.FREE_PHOTO -> Icons.Default.Autorenew
        CameraMode.COCKPIT, CameraMode.CABIN_PASSENGER, CameraMode.CABIN_PEDALS -> Icons.Default.DirectionsCar
        else -> Icons.Default.Videocam
    }
    val selectableModes = remember {
        listOf(
            CameraMode.COCKPIT,
            CameraMode.CABIN_PASSENGER,
            CameraMode.CABIN_PEDALS,
            CameraMode.HOOD,
            CameraMode.BUMPER,
            CameraMode.WHEEL,
            CameraMode.SIDE,
            CameraMode.CINEMATIC_ORBIT,
            CameraMode.CHASE_NEAR,
            CameraMode.CHASE_FAR,
            CameraMode.REVERSE,
            CameraMode.CINEMATIC_FRONT
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Expandable Direct View Selector Drawer
            if (expanded) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MasalikObsidian.copy(alpha = 0.92f))
                        .border(1.2.dp, MasalikAmber.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .widthIn(max=450.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    selectableModes.forEach { mode ->
                        val selected = currentMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) MasalikAmber else MasalikSlate)
                                .border(
                                    1.dp,
                                    if (selected) MasalikAmberSoft else MasalikBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectMode(mode) }
                                .padding(horizontal = 9.dp, vertical = 8.dp)
                                .testTag("camera_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.labelAr,
                                color = if (selected) MasalikObsidian else MasalikIvory,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            // Secondary Expand/Collapse All-Views Button (48dp touch target)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (expanded) MasalikAmber else MasalikObsidian.copy(alpha = 0.86f))
                    .border(
                        1.2.dp,
                        if (expanded) Color.White.copy(alpha = 0.7f) else MasalikBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(onClick = onToggleExpand)
                    .testTag("camera_picker_toggle_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "قائمة زوايا الكاميرا",
                    tint = if (expanded) MasalikObsidian else MasalikAmberSoft,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Primary Camera Toggle Button: 1-tap switches between Cockpit, Hood, and Cinematic 360° Orbit!
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(MasalikObsidian.copy(alpha = 0.92f), MasalikSlate.copy(alpha = 0.94f))
                        )
                    )
                    .border(1.5.dp, MasalikAmber, RoundedCornerShape(14.dp))
                    .clickable(onClick = onQuickToggle)
                    .padding(horizontal = 12.dp)
                    .testTag("camera_toggle_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = activeIcon,
                    contentDescription = "تبديل منظور الكاميرا",
                    tint = MasalikAmber,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = currentMode.labelAr,
                        color = MasalikIvory,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 12.sp
                    )
                    Text(
                        text = "تبديل الكاميرا",
                        color = MasalikAmberSoft,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 10.sp
                    )
                }
            }
        }

        // Live 360° Orbit Controls Pill when Cinematic Orbit view is active
        if (currentMode == CameraMode.CINEMATIC_ORBIT) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MasalikObsidian.copy(alpha = 0.86f))
                    .border(1.dp, MasalikSky.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onResetOrbit)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("reset_orbit_camera_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "إعادة زاوية المدار",
                    tint = MasalikSky,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "اسحب للدوران 360° · إعادة الزاوية",
                    color = MasalikSky,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PauseActionChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MasalikObsidian)
            .border(1.dp, MasalikBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = MasalikAmber, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = MasalikIvory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
