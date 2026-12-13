package com.grindlesstudio.retrovision.camera

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import java.util.UUID

/** A monitor entry. Location and aim are present only while the server has that camera chunk loaded. */
data class CameraLink(
    val cameraId: UUID,
    val displayName: String,
    val cameraPos: BlockPos? = null,
    /** Wall face the camera is mounted to; this does not change when the lens is rotated. */
    val cameraFacing: Direction? = null,
    val cameraDimension: String? = null,
    /** Horizontal view rotation relative to the mounting direction, in 10-degree steps (-3..3). */
    val viewYawSteps: Int = 0,
    /** Vertical tilt in 10-degree steps. Positive values look down, negative values look up. */
    val viewPitchSteps: Int = 0
)
