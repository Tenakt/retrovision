package com.grindlesstudio.retrovision.blockentity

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

    private val linkedCameraIds = linkedSetOf<UUID>()

    fun addCamera(cameraId: UUID): AddCameraResult {
        if (linkedCameraIds.contains(cameraId)) {
            return AddCameraResult.ALREADY_LINKED
        }

        if (linkedCameraIds.size >= MAX_CAMERAS) {
            return AddCameraResult.FULL
        }

        linkedCameraIds.add(cameraId)
        setChanged()
        syncToClients()
        return AddCameraResult.ADDED
    }

    fun removeCamera(cameraId: UUID): Boolean {
        val removed = linkedCameraIds.remove(cameraId)
        if (removed) {
            setChanged()
            syncToClients()
        }
        return removed
    }

    fun hasCamera(cameraId: UUID): Boolean = linkedCameraIds.contains(cameraId)

    fun getCameraIds(): List<UUID> = linkedCameraIds.toList()

    fun getCameraCount(): Int = linkedCameraIds.size

    fun isFull(): Boolean = linkedCameraIds.size >= MAX_CAMERAS

    private fun syncToClients() {
        val currentLevel = level ?: return
        currentLevel.sendBlockUpdated(blockPos, blockState, blockState, 3)
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.loadAdditional(tag, registries)
        linkedCameraIds.clear()

        val list = tag.getList(KEY_CAMERA_IDS, Tag.TAG_COMPOUND.toInt())
        for (index in 0 until list.size) {
            val entry = list.getCompound(index)
            if (entry.hasUUID(KEY_CAMERA_ID)) {
                linkedCameraIds.add(entry.getUUID(KEY_CAMERA_ID))
            }
        }
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.saveAdditional(tag, registries)

        val list = ListTag()
        linkedCameraIds.forEach { cameraId ->
            val entry = CompoundTag()
            entry.putUUID(KEY_CAMERA_ID, cameraId)
            list.add(entry)
        }
        tag.put(KEY_CAMERA_IDS, list)
    }

    enum class AddCameraResult {
        ADDED,
        ALREADY_LINKED,
        FULL
    }

    companion object {
        const val MAX_CAMERAS = 10
        private const val KEY_CAMERA_IDS = "retrovision_camera_ids"
        private const val KEY_CAMERA_ID = "camera_id"
    }
}
