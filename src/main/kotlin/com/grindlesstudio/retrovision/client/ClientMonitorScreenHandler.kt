package com.grindlesstudio.retrovision.client

import com.grindlesstudio.retrovision.network.payload.OpenMonitorScreenPayload
import com.grindlesstudio.retrovision.network.payload.UpdateMonitorCamerasPayload
import net.minecraft.client.Minecraft

/** Client-only entry point invoked by the play-to-client monitor payload handler. */
object ClientMonitorScreenHandler {
    @JvmStatic
    fun open(payload: OpenMonitorScreenPayload) {
        val minecraft = Minecraft.getInstance()
        val currentScreen = minecraft.screen

        if (currentScreen is MonitorScreen && currentScreen.monitorPos == payload.monitorPos) {
            currentScreen.updateCameras(payload.cameras)
        } else {
            minecraft.setScreen(MonitorScreen(payload.monitorPos, payload.cameras))
        }
    }

    @JvmStatic
    fun update(payload: UpdateMonitorCamerasPayload) {
        val currentScreen = Minecraft.getInstance().screen
        if (currentScreen is MonitorScreen && currentScreen.monitorPos == payload.monitorPos) {
            currentScreen.updateCameras(payload.cameras)
        }
    }
}
