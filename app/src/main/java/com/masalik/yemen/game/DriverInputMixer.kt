package com.masalik.yemen.game

import kotlin.math.abs

/** Device-independent input values. Touch and external controller axes never overwrite each other. */
internal data class ControllerAxes(val steer: Float=0f,val gas: Float=0f,val brake: Float=0f) {
    companion object {
        fun sanitize(steer: Float,gas: Float,brake: Float) = ControllerAxes(
            finite(steer,-1f,1f),finite(gas,0f,1f),finite(brake,0f,1f))
        private fun finite(value: Float,low: Float,high: Float) = if(value.isFinite()) value.coerceIn(low,high) else 0f
    }
}

internal object DriverInputMixer {
    fun mix(touch: ControlInputs, controller: ControllerAxes, controllerParking: Boolean, hud: HudCustomizationSettings): ControlInputs {
        val steer = if(abs(controller.steer)>.025f) controller.steer else touch.steer
        val gas = maxOf(touch.throttle,controller.gas)*hud.acceleratorSensitivity.coerceIn(.5f,1.5f)
        val brake = maxOf(touch.brake,controller.brake)*hud.brakeSensitivity.coerceIn(.5f,1.5f)
        return touch.copy(steer=steer.coerceIn(-1f,1f), throttle=gas.coerceIn(0f,1f),brake=brake.coerceIn(0f,1f),
            handbrake=touch.handbrake||controllerParking)
    }
}
