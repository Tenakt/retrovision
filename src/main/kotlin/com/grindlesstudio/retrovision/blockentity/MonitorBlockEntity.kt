package com.grindlesstudio.retrovision.blockentity

import com.grindlesstudio.retrovision.camera.CameraLink
import com.grindlesstudio.retrovision.camera.CameraRegistry
import com.grindlesstudio.retrovision.registry.ModBlockEntities
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import java.util.UUID

class MonitorBlockEntity(
    pos: BlockPos,
    state: BlockState
) : BlockEntity(ModBlockEntities.MONITOR.get(), pos, state) {

    // LinkedHashMap retains the order in which cameras were connected.
    private val linkedCameras = linkedMapOf<UUID, String>()

    fun addCamera(cameraId: UUID, displayName: String = ""): AddCameraResult {
        if (linkedCameras.containsKey(cameraId)) return AddCameraResult.ALREADY_LINKED
        if (linkedCameras.size >= MAX_CAMERAS) return AddCameraResult.FULL

        linkedCameras[cameraId] = displayName.take(MAX_CAMERA_NAME_LENGTH)
        markAndSync()
        return AddCameraResult.ADDED
    }

    fun updateCameraName(cameraId: UUID, displayName: String) {
        if (!linkedCameras.containsKey(cameraId)) return
        val safeName = displayName.take(MAX_CAMERA_NAME_LENGTH)
        if (linkedCameras[cameraId] != safeName) {
            linkedCameras[cameraId] = safeName
            markAndSync()
        }
    }

    fun removeCamera(cameraId: UUID): Boolean {
        val removed = linkedCameras.remove(cameraId) != null
        if (removed) markAndSync()
        return removed
    }

    fun hasCamera(cameraId: UUID): Boolean = linkedCameras.containsKey(cameraId)

    fun getCameraIds(): List<UUID> = linkedCameras.keys.toList()

    /**
     * Enriches saved monitor links with positions from the runtime registry.
     * A missing location means the server is not currently tracking that camera chunk.
     */
    fun getCameraEntries(): List<CameraLink> = linkedCameras.map { (id, name) ->
        val location = CameraRegistry.get(id)
        CameraLink(
            cameraId = id,
            displayName = name,
            cameraPos = location?.pos,
            cameraFacing = location?.facing,
            cameraDimension = location?.dimension,
            viewYawSteps = location?.viewYawSteps ?: 0,
            viewPitchSteps = location?.viewPitchSteps ?: 0
        )
    }

    fun getCameraCount(): Int = linkedCameras.size
    fun isFull(): Boolean = linkedCameras.size >= MAX_CAMERAS

    private fun markAndSync() {
        setChanged()
        val currentLevel = level ?: return
        currentLevel.sendBlockUpdated(blockPos, blockState, blockState, 3)
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.loadAdditional(tag, registries)
        linkedCameras.clear()

        val list = tag.getList(KEY_CAMERA_IDS, Tag.TAG_COMPOUND.toInt())
        for (index in 0 until list.size.coerceAtMost(MAX_CAMERAS)) {
            val entry = list.getCompound(index)
            if (entry.hasUUID(KEY_CAMERA_ID)) {
                linkedCameras[entry.getUUID(KEY_CAMERA_ID)] =
                    entry.getString(KEY_CAMERA_NAME).take(MAX_CAMERA_NAME_LENGTH)
            }
        }
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.saveAdditional(tag, registries)

        val list = ListTag()
        linkedCameras.forEach { (cameraId, displayName) ->
            val entry = CompoundTag()
            entry.putUUID(KEY_CAMERA_ID, cameraId)
            if (displayName.isNotBlank()) entry.putString(KEY_CAMERA_NAME, displayName)
            list.add(entry)
        }
        tag.put(KEY_CAMERA_IDS, list)
    }

    enum class AddCameraResult { ADDED, ALREADY_LINKED, FULL }

    companion object {
        const val MAX_CAMERAS = 10
        private const val MAX_CAMERA_NAME_LENGTH = 64
        private const val KEY_CAMERA_IDS = "retrovision_camera_ids"
        private const val KEY_CAMERA_ID = "camera_id"
        private const val KEY_CAMERA_NAME = "camera_name"
    }
}
