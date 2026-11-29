package com.masalik.yemen

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import com.masalik.yemen.game.TouchControlMode
import com.masalik.yemen.game.HudElementId
import com.masalik.yemen.game.CameraMode
import com.masalik.yemen.game.HudVisibilityPreset
import com.masalik.yemen.game.VehicleId
import com.masalik.yemen.game.TimeOfDayPreset
import com.masalik.yemen.ui.MasalikGameViewModel
import com.masalik.yemen.ui.ActiveModal
import com.masalik.yemen.game.RoadSplineNetwork
import kotlin.math.abs

/** Inject two touchscreen pointers into the actual driving view on Android. */
class TouchDriveProbe : Instrumentation() {
    private var backupMode = false
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        backupMode = arguments?.getString("mode") == "backup"
        start()
    }

    override fun onStart() {
        val result = Bundle()
        if (backupMode) { backupProbe(result); return }
        var stage="start"
        try {
            val launch=Intent(targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("masalik_test_cockpit",true).putExtra("masalik_test_vehicle","MADINA")
                .putExtra("masalik_test_graphics","LOW").putExtra("masalik_test_city","city_taiz_sabir")
            val activity=startActivitySync(launch) as MainActivity
            lateinit var vm: MasalikGameViewModel
            runOnMainSync { vm=ViewModelProvider(activity)[MasalikGameViewModel::class.java] }
            await { vm.uiState.value.profileReady }
            runOnMainSync { vm.updateHudSettings(vm.uiState.value.saveState.hudSettings.copy(controlMode=TouchControlMode.BUTTONS).withVisibilityPreset(HudVisibilityPreset.ALL)) }
            await { activity.hasWindowFocus() }
            SystemClock.sleep(850)
            val gas=widget("gas_pedal")
            val steer=widget("steer_right_button")
            val origin=IntArray(2)
            runOnMainSync { activity.window.decorView.getLocationOnScreen(origin) }
            var start=SystemClock.uptimeMillis()
            fun touch(action:Int,points:List<Rect>) {
                val props=Array(points.size){ i->MotionEvent.PointerProperties().apply { id=i; toolType=MotionEvent.TOOL_TYPE_FINGER } }
                val coords=Array(points.size){ i->MotionEvent.PointerCoords().apply {
                    x=points[i].exactCenterX()-origin[0]; y=points[i].exactCenterY()-origin[1]; pressure=1f; size=.2f
                } }
                val e=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,points.size,props,coords,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
                try { runOnMainSync { activity.dispatchTouchEvent(e) } } finally { e.recycle() }
            }
            stage="press gas $gas, steering $steer"
            touch(MotionEvent.ACTION_DOWN,listOf(gas))
            await { vm.inputThrottle>.06f }
            println("Gas pressed at "+gas+" steer="+steer)
            val dispatchMs=SystemClock.uptimeMillis()-start
            stage="overlap two pointers"
            touch(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),listOf(gas,steer))
            await { abs(vm.inputSteerNorm)>.12f && vm.inputThrottle>.06f && vm.uiState.value.telemetry.speedKmh>1f }
            val peak=vm.uiState.value.telemetry.speedKmh
            stage="lift only the steering finger"
            touch(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),listOf(gas,steer))
            await { abs(vm.inputSteerNorm)<.01f && vm.inputThrottle>.06f }
            touch(MotionEvent.ACTION_UP,listOf(gas))
            await { vm.inputThrottle==0f }
            stage="spring-centered steering slider"
            runOnMainSync { vm.updateHudSettings(vm.uiState.value.saveState.hudSettings.copy(controlMode=TouchControlMode.SLIDER)) }
            val slider=widget("steer_slider")
            val edgeX=slider.left+(slider.width()*0.82f).toInt()
            val edge=Rect(edgeX-1,slider.centerY()-1,edgeX+1,slider.centerY()+1)
            start=SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN,listOf(edge))
            await { vm.inputSteerNorm>.25f }
            touch(MotionEvent.ACTION_UP,listOf(edge))
            await { abs(vm.inputSteerNorm)<.01f }
            runOnMainSync { vm.updateHudSettings(vm.uiState.value.saveState.hudSettings.copy(controlMode=TouchControlMode.BUTTONS)) }
            await { widgetRect("steer_right_button")!=null }
            stage="HUD selective visibility"
            runOnMainSync {
                vm.updateHudSettings(vm.uiState.value.saveState.hudSettings
                    .withElement(HudElementId.BRAKE,false).withElement(HudElementId.HORN,false)
                    .withElement(HudElementId.WORLD_MAP,false))
            }
            await { widgetRect("brake_pedal")==null && widgetRect("horn_button")==null &&
                widgetRect("hud_map_button")==null && widgetRect("gas_pedal")!=null &&
                widgetRect("steer_right_button")!=null && widgetRect("hud_visibility_button")!=null }
            runOnMainSync {
                vm.updateHudSettings(vm.uiState.value.saveState.hudSettings
                    .withVisibilityPreset(HudVisibilityPreset.ESSENTIAL))
            }
            await { widgetRect("brake_pedal")!=null && widgetRect("gas_pedal")!=null }
            stage="interior camera and physical controls"
            for ((mode,name) in listOf(CameraMode.CABIN_PASSENGER to "cabin-passenger",
                CameraMode.CABIN_PEDALS to "cabin-pedals")) {
                val previousFrame=vm.lastPresentedFrame.serial
                runOnMainSync { vm.setCameraMode(mode); vm.toggleCleanHud() }
                await { vm.lastPresentedFrame.serial>previousFrame && vm.lastPresentedFrame.camera==mode && widgetRect("restore_hud_button")!=null }
                SystemClock.sleep(650)
                val bitmap=captureDisplay()
                check(bitmap.width>0 && bitmap.height>0)
                // Adaptive rendering must still cover the display, not leave a black rectangular strip.
                val right=(1..18).map { bitmap.getPixel(bitmap.width-9,bitmap.height*it/20) }
                val bottom=(1..18).map { bitmap.getPixel(bitmap.width*it/20,bitmap.height-9) }
                check(right.count { it==android.graphics.Color.BLACK }<16 &&
                    bottom.count { it==android.graphics.Color.BLACK }<16) { "Incomplete full-screen viewport in $name" }
                java.io.File(targetContext.filesDir,"$name.png").outputStream().use {
                    check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
                }
                bitmap.recycle()
                runOnMainSync { vm.toggleCleanHud() }
                await { widgetRect("gas_pedal")!=null }
            }
            stage="night street lighting and new fleet"
            for ((id,name) in listOf(VehicleId.PRADO_2024 to "prado-night",
                VehicleId.LC79_2024 to "lc79-night")) {
                val previousFrame=vm.lastPresentedFrame.serial
                runOnMainSync {
                    vm.unlockVehicle(id)
                    vm.confirmSelectVehicle(id)
                    vm.setTimeOfDay(TimeOfDayPreset.NIGHT)
                    vm.setCameraMode(CameraMode.CINEMATIC_FRONT)
                    vm.toggleCleanHud()
                }
                await { vm.lastPresentedFrame.serial>previousFrame && vm.lastPresentedFrame.vehicle==id &&
                    vm.lastPresentedFrame.camera==CameraMode.CINEMATIC_FRONT && widgetRect("restore_hud_button")!=null }
                SystemClock.sleep(1200)
                val bitmap=captureDisplay()
                java.io.File(targetContext.filesDir,"$name.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
                }
                bitmap.recycle()
                runOnMainSync { vm.toggleCleanHud() }
                await { widgetRect("gas_pedal")!=null }
            }
            stage="Living Yemen garage and coastal viewpoints"
            val garageFrame=vm.lastPresentedFrame.serial
            runOnMainSync {
                vm.setModal(ActiveModal.GARAGE)
                vm.selectPreviewVehicle(VehicleId.TARHAL_300)
                vm.zoomGarage(-.25f)
                vm.toggleGarageInterior()
            }
            await { vm.lastPresentedFrame.serial>garageFrame && vm.lastPresentedFrame.garageInterior && vm.lastPresentedFrame.vehicle==VehicleId.TARHAL_300 }
            SystemClock.sleep(950)
            captureDisplay().also { bitmap ->
                java.io.File(targetContext.filesDir,"garage-interior.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                bitmap.recycle()
            }
            runOnMainSync {
                vm.toggleGarageInterior()
                vm.setModal(ActiveModal.DRIVING)
                vm.fastTravelToCity(RoadSplineNetwork.YEMEN_CITY_HUBS.first { it.id=="city_mukalla" })
                vm.setTimeOfDay(TimeOfDayPreset.AFTERNOON)
                vm.confirmSelectVehicle(VehicleId.LC79_2024)
            }
            await { vm.uiState.value.telemetry.distanceAlongRoadM>25000f && vm.uiState.value.telemetry.vehicleId==VehicleId.LC79_2024 }
            for((mode,name) in listOf(CameraMode.WHEEL to "mukalla-wheel",CameraMode.SIDE to "mukalla-side",CameraMode.BUMPER to "mukalla-bumper")) {
                val previousFrame=vm.lastPresentedFrame.serial
                runOnMainSync { vm.setCameraMode(mode) }
                await { vm.lastPresentedFrame.serial>previousFrame && vm.lastPresentedFrame.camera==mode &&
                    vm.lastPresentedFrame.vehicle==VehicleId.LC79_2024 && vm.lastPresentedFrame.distanceM>25000f && !vm.lastPresentedFrame.garageInterior }
                SystemClock.sleep(700)
                captureDisplay().also { bitmap ->
                    java.io.File(targetContext.filesDir,"$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                    bitmap.recycle()
                }
            }
            runOnMainSync {
                vm.confirmSelectVehicle(VehicleId.MADINA)
                vm.setCameraMode(CameraMode.COCKPIT)
            }
            stage="brake"
            start=SystemClock.uptimeMillis()
            val brake=widget("brake_pedal")
            touch(MotionEvent.ACTION_DOWN,listOf(brake))
            await { vm.inputBrake>.06f }
            stage="clear held brake on background"
            runOnMainSync { activity.moveTaskToBack(true) }
            await { vm.inputBrake==0f && vm.inputThrottle==0f && vm.inputSteerNorm==0f }
            result.putString("stream","PASS two pointers, independent release, selective HUD visibility, interior camera captures, Living Yemen garage and coastal views, focus loss. Emulator dispatch observation=${dispatchMs}ms, speed=${peak}km/h")
            finish(Activity.RESULT_OK,result)
        } catch (error:Throwable) {
            result.putString("stream","FAIL during $stage: "+android.util.Log.getStackTraceString(error))
            finish(Activity.RESULT_CANCELED,result)
        }
    }

    private fun captureDisplay(): Bitmap {
        uiAutomation.takeScreenshot()?.let { return it }
        // Some Oreo images return null when taking a rotated display snapshot.
        // Capture the same composed display, including its OpenGL surface.
        val descriptor = uiAutomation.executeShellCommand("screencap -p")
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
            checkNotNull(BitmapFactory.decodeStream(input)) { "Could not decode Android's display capture" }
        }
    }

    private fun backupProbe(result: Bundle) {
        try {
            val context = targetContext
            val directory = java.io.File(context.filesDir, "migration-test")
            val original = java.io.File(directory, "legacy.json")
            val expected = org.json.JSONObject(original.readText())
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context, context.packageName + ".migration-test", original)
            val launch = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .setAction(Intent.ACTION_SEND).setType("application/json")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val activity = startActivitySync(launch) as MainActivity
            lateinit var vm: MasalikGameViewModel
            runOnMainSync { vm = ViewModelProvider(activity)[MasalikGameViewModel::class.java] }
            await { vm.uiState.value.profileReady }
            await { uiAutomation.rootInActiveWindow != null }
            // Touch the real share-import confirmation dialog through accessibility.
            await {
                fun choose(node: AccessibilityNodeInfo?): Boolean {
                    if (node == null) return false
                    if (node.text?.toString()=="استيراد الحفظ") {
                        var clickable: AccessibilityNodeInfo? = node
                        while (clickable != null && !clickable.isClickable) clickable = clickable.parent
                        return clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                    }
                    for (i in 0 until node.childCount) if (choose(node.getChild(i))) return true
                    return false
                }
                choose(uiAutomation.rootInActiveWindow)
            }
            await { !vm.uiState.value.backupBusy && vm.uiState.value.saveState.missionRun?.id == expected.getJSONObject("missionRun").getString("id") }
            val db = com.masalik.yemen.data.MasalikDatabase.getInstance(context)
            val repo = com.masalik.yemen.data.MasalikRepository(context,db)
            kotlinx.coroutines.runBlocking {
                val restored = repo.loadSaveGame()
                check(restored.masalikCoins == expected.getInt("masalikCoins"))
                check(restored.driverXp == expected.getInt("driverXp"))
                check(restored.selectedVehicleId.name == expected.getString("selectedVehicleId"))
                check(restored.missionRun?.id == expected.getJSONObject("missionRun").getString("id"))
                val exported = repo.exportSaveJson(restored)
                java.io.File(directory,"restored.json").writeText(exported)
                val document = org.json.JSONObject(exported)
                check(document.getInt("schemaVersion") == 4 && document.has("tripHistory"))
            }
            result.putString("stream","PASS legacy document shared through Android, ContentResolver, validation, committed Room profile and export")
            finish(Activity.RESULT_OK,result)
        } catch (error: Throwable) {
            result.putString("stream","FAIL backup handoff: "+android.util.Log.getStackTraceString(error))
            finish(Activity.RESULT_CANCELED,result)
        }
    }

    private fun await(condition:()->Boolean) {
        val end=SystemClock.uptimeMillis()+18000
        while (!condition()) { check(SystemClock.uptimeMillis()<end) { "Timed out waiting for driving state" }; SystemClock.sleep(30) }
    }

    private fun widgetRect(id:String): Rect? {
        fun visit(n:AccessibilityNodeInfo?): Rect? {
            if (n==null) return null
            if(n.isVisibleToUser && n.viewIdResourceName?.substringAfterLast('/')==id) {
                val bounds=Rect().also { n.getBoundsInScreen(it) }
                if (!bounds.isEmpty) return bounds
            }
            for (i in 0 until n.childCount) visit(n.getChild(i))?.let { return it }
            return null
        }
        return visit(uiAutomation.rootInActiveWindow)
    }

    private fun widget(id:String): Rect {
        var rect: Rect?=null
        await { rect=widgetRect(id); rect!=null }
        return requireNotNull(rect)
    }
}
