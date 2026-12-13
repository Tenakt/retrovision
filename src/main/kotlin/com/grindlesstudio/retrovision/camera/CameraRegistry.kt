package com.grindlesstudio.retrovision.camera

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import java.util.UUID

/**
 * Runtime index of camera block entities whose server chunks are currently loaded.
 * This map never loads chunks; cameras disappear from the index when their chunks unload.
 */
object CameraRegistry {

    data class CameraLocation(
        val pos: BlockPos,
        val facing: Direction,
        val dimension: String,
        val viewYawSteps: Int,
        val viewPitchSteps: Int
    )

    private val loadedCameras = mutableMapOf<UUID, CameraLocation>()

    fun register(
        cameraId: UUID,
        pos: BlockPos,
        facing: Direction,
        dimension: String,
        viewYawSteps: Int = 0,
        viewPitchSteps: Int = 0
    ) {
        if (!facing.axis.isHorizontal) return
        loadedCameras[cameraId] = CameraLocation(
            pos.immutable(),
            facing,
            dimension,
            viewYawSteps.coerceIn(-3, 3),
            viewPitchSteps.coerceIn(-3, 3)
        )
    }

    fun unregister(cameraId: UUID, expectedPos: BlockPos) {
        val current = loadedCameras[cameraId] ?: return
        if (current.pos == expectedPos) {
            loadedCameras.remove(cameraId)
        }
    }

    fun get(cameraId: UUID): CameraLocation? = loadedCameras[cameraId]
}
