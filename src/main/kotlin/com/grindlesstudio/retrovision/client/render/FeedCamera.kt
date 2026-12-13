package com.grindlesstudio.retrovision.client.render

import net.minecraft.client.Camera
import net.minecraft.world.phys.Vec3

/** A secondary Camera whose pose can be set without changing Minecraft's main camera entity. */
internal class FeedCamera : Camera() {
    fun setFeedPose(position: Vec3, yaw: Float, pitch: Float) {
        setPosition(position)
        setRotation(yaw, pitch, 0.0f)
    }
}
