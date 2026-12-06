package com.grindlesstudio.retrovision.blockentity

import com.grindlesstudio.retrovision.camera.CameraItemData
import com.grindlesstudio.retrovision.registry.ModBlockEntities
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import java.util.UUID

class CameraBlockEntity(
    pos: BlockPos,
    state: BlockState
) : BlockEntity(ModBlockEntities.CAMERA.get(), pos, state) {

    var cameraId: UUID? = null
        private set

    var linkedMonitorPos: BlockPos? = null
        private set

    var linkedMonitorDimension: String? = null
        private set

    var cameraName: String? = null
        private set

    fun applyItemBinding(binding: CameraItemData.Binding, customName: String?) {
        cameraId = binding.cameraId
        linkedMonitorPos = binding.monitorPos.immutable()
        linkedMonitorDimension = binding.monitorDimension
        cameraName = customName?.takeIf { it.isNotBlank() }
        setChanged()
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.loadAdditional(tag, registries)

        cameraId = if (tag.hasUUID(KEY_CAMERA_ID)) tag.getUUID(KEY_CAMERA_ID) else null
        linkedMonitorPos = if (tag.contains(KEY_MONITOR_POS)) {
            BlockPos.of(tag.getLong(KEY_MONITOR_POS))
        } else {
            null
        }
        linkedMonitorDimension = tag.getString(KEY_MONITOR_DIMENSION)
            .takeIf { it.isNotBlank() }
        cameraName = tag.getString(KEY_CAMERA_NAME).takeIf { it.isNotBlank() }
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.saveAdditional(tag, registries)

        cameraId?.let { tag.putUUID(KEY_CAMERA_ID, it) }
        linkedMonitorPos?.let { tag.putLong(KEY_MONITOR_POS, it.asLong()) }
        linkedMonitorDimension?.let { tag.putString(KEY_MONITOR_DIMENSION, it) }
        cameraName?.let { tag.putString(KEY_CAMERA_NAME, it) }
    }

    companion object {
        private const val KEY_CAMERA_ID = "retrovision_camera_id"
        private const val KEY_MONITOR_POS = "retrovision_monitor_pos"
        private const val KEY_MONITOR_DIMENSION = "retrovision_monitor_dimension"
        private const val KEY_CAMERA_NAME = "retrovision_camera_name"
    }
}
